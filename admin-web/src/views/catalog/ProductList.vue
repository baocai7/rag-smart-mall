<script setup lang="ts">
import '@/styles/functional-pages.scss'
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter, RouterLink } from 'vue-router'
import { ElMessage } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { Icon } from '@iconify/vue'
import AdminPagination from '@/components/common/AdminPagination.vue'
import AuthedImage from '@/components/AuthedImage/index.vue'
import { adminBrandApi } from '@/api/admin-brand'
import type { AdminBrandResponse } from '@/api/admin-brand'
import { adminCategoryApi } from '@/api/admin-category'
import type { AdminCategoryResponse } from '@/api/admin-category'
import {
  adminProductApi,
  PRODUCT_STATUSES,
  PRODUCT_STATUS_ACTION_LABELS,
  PRODUCT_STATUS_TRANSITIONS,
  productStatusLabel,
} from '@/api/admin-product'
import type { AdminProductItem, CreateProductPayload } from '@/api/admin-product'
import { resolveApiErrorMessage } from '@/api/error-messages'
import { buildCategoryOptions } from '@/utils/category-options'

/**
 * 商品管理（列表）。
 *
 * 对应原型 `mall-ui-prototype/admin/products.html`。
 *
 * 后端 `AdminProductController` 已开放列表 / 详情 / 新建草稿 / 编辑 / 状态流转，
 * 因此本页与原型对齐的部分是：
 * - 「＋ 新建商品」打开新建对话框（无 `status` 字段，建出来即 `DRAFT`）；
 * - 行内按后端状态机给出**唯一允许的下一步**（`PRODUCT_STATUS_TRANSITIONS`），
 *   version 取该行的 `mysqlVersion`；
 * - 「批量导入」「同步」仍**无接口**，保留 disabled + tooltip。
 *
 * 仍如实调整的展示（原因不变）：
 * - 原型的「价格区间」实为单一 `price`，列名改「价格」；
 * - 原型的「库存」列后端没给（只有 `skuCount`），改列「SKU 数」；
 * - 原型的「索引：已同步 / 待同步」没有依据，改为展示真实的 `esVersion`（`0` 记为「未索引」）。
 *
 * 查询参数不做前端校验（超出范围的值由后端统一返回 `ERR-001`），
 * 只对 `q` 的长度上限（200）在输入框上做提示。
 */

/** 初始每页条数；分页栏可调整，查询后以服务端回显的有效页码与条数同步。 */
const PAGE_SIZE = 20

/** 关键词长度上限（后端 `@Size(max = 200)`） */
const KEYWORD_MAX_LENGTH = 200

/**
 * 商品编码格式（后端 `ProductWriteService.PRODUCT_NO = [A-Z0-9][A-Z0-9_-]{0,31}`）。
 *
 * 后端会先把输入 `trim()` 并**转成大写**再校验，因此这里允许小写字母
 * （提交后以返回值为准），只把真正的格式约束拦在提交前。
 */
const PRODUCT_NO_PATTERN = /^[A-Za-z0-9][A-Za-z0-9_-]{0,31}$/

/** 卖点条数上限（后端 `ProductWriteService.MAX_SELLING_POINTS`） */
const SELLING_POINT_MAX_COUNT = 20

/** 卖点单项长度上限（后端 `@Size(max = 200)`） */
const SELLING_POINT_MAX_LENGTH = 200

/** 新建表单里的卖点草稿：用对象包一层，模板里可直接 `v-model="point.text"` */
interface SellingPointDraft {
  text: string
}

/** 新建商品表单模型（全部用字符串，空串表示未填） */
interface CreateForm {
  productNo: string
  categoryId: string
  brandId: string
  title: string
  subtitle: string
  sellingPoints: SellingPointDraft[]
  description: string
  servicePolicy: string
}

const router = useRouter()

const loading = ref(false)
const items = ref<AdminProductItem[]>([])
const total = ref(0)
const page = ref(1)
const size = ref(PAGE_SIZE)

const categories = ref<AdminCategoryResponse[]>([])
const brands = ref<AdminBrandResponse[]>([])

/**
 * 分类下拉选项：按「父 → 子」重排并缩进（见 `utils/category-options.ts`）。
 * 后端返回的是扁平数组，直接渲染会把二级分类夹在根分类之间。
 */
const categoryOptions = computed(() => buildCategoryOptions(categories.value))

/** 正在流转状态的行 id（用于禁用该行按钮，避免重复提交） */
const statusChangingId = ref<string | null>(null)

/** 新建对话框 */
const dialogVisible = ref(false)
const submitting = ref(false)
const formRef = ref<FormInstance>()
const form = reactive<CreateForm>(createEmptyForm())

const rules: FormRules<CreateForm> = {
  productNo: [
    { required: true, message: '请输入商品编码', trigger: 'blur' },
    {
      pattern: PRODUCT_NO_PATTERN,
      message: '编码需为 1–32 位，只能包含字母、数字、- 和 _，且以字母或数字开头',
      trigger: 'blur',
    },
  ],
  categoryId: [{ required: true, message: '请选择分类', trigger: 'change' }],
  title: [{ required: true, message: '请输入标题', trigger: 'blur' }],
  sellingPoints: [{ validator: validateSellingPoints, trigger: 'change' }],
}

/** 筛选条件：空字符串 = 不传该参数（「全部分类」/「全部状态」） */
const filters = reactive({
  q: '',
  categoryId: '',
  status: '',
})

/**
 * el-table 插槽的 `row` 被 Element Plus 标注为宽泛的 `DefaultRow`，
 * 这里统一收窄回具体响应类型，避免模板里重复写类型断言。
 */
function asProduct(row: unknown): AdminProductItem {
  return row as AdminProductItem
}

/** 状态 → `.tag` 修饰类（未收录的状态回退中性灰，不臆造语义） */
function statusTagClass(status: string): string {
  switch (status) {
    case 'ON_SALE':
      return 'tag--green'
    case 'PENDING_REVIEW':
      return 'tag--amber'
    default:
      // DRAFT / OFF_SALE 以及未知取值统一走中性灰
      return 'tag--gray'
  }
}

/** 统一的错误提示：经 `error-messages` 映射后端错误码为中文，未命中回退后端原文 */
function notifyError(error: unknown, fallback: string): void {
  ElMessage.error(resolveApiErrorMessage(error, fallback))
}

/** 加载当前页；失败只提示，不抛给调用方，避免炸页面 */
async function loadProducts(): Promise<void> {
  loading.value = true
  try {
    const result = await adminProductApi.listProducts({
      q: filters.q.trim() || undefined,
      categoryId: filters.categoryId || undefined,
      status: filters.status || undefined,
      page: page.value,
      size: size.value,
    })
    items.value = result.items
    total.value = result.total
    // 后端会回显实际生效的 page / size，以响应为准，避免页码与后端不一致
    if (result.page >= 1) page.value = result.page
    if (result.size >= 1) size.value = result.size
  } catch (error) {
    console.error('[catalog] 加载商品列表失败：', error)
    notifyError(error, '加载商品列表失败')
    items.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

/** 加载分类下拉选项（失败不阻塞列表展示） */
async function loadCategories(): Promise<void> {
  try {
    categories.value = await adminCategoryApi.listCategories()
  } catch (error) {
    console.error('[catalog] 加载分类列表失败：', error)
    notifyError(error, '加载分类列表失败')
  }
}

/** 加载品牌下拉选项（失败不阻塞列表展示） */
async function loadBrands(): Promise<void> {
  try {
    brands.value = await adminBrandApi.listBrands()
  } catch (error) {
    console.error('[catalog] 加载品牌列表失败：', error)
    notifyError(error, '加载品牌列表失败')
  }
}

/** 停用项在选项里带上标注，避免「为什么找不到我的分类」这类困惑 */
function brandOptionLabel(brand: AdminBrandResponse): string {
  return brand.enabled ? brand.name : `${brand.name}（已停用）`
}

function createEmptyForm(): CreateForm {
  return {
    productNo: '',
    categoryId: '',
    brandId: '',
    title: '',
    subtitle: '',
    sellingPoints: [{ text: '' }],
    description: '',
    servicePolicy: '',
  }
}

/**
 * 卖点校验：逐项 ≤200、不可重复、最多 20 条（与后端 `ProductWriteService.encodeSellingPoints` 一致）。
 * 空行交给提交前统一过滤（新建时留一个空输入框是正常状态，不该立刻报错）。
 */
function validateSellingPoints(
  _rule: unknown,
  _value: unknown,
  callback: (error?: Error) => void,
): void {
  const filled = form.sellingPoints
    .map((point) => point.text.trim())
    .filter((text) => text.length > 0)
  if (filled.length > SELLING_POINT_MAX_COUNT) {
    callback(new Error(`卖点最多 ${SELLING_POINT_MAX_COUNT} 条`))
    return
  }
  if (new Set(filled).size !== filled.length) {
    callback(new Error('卖点不能重复'))
    return
  }
  callback()
}

function addSellingPoint(): void {
  form.sellingPoints.push({ text: '' })
}

function removeSellingPoint(index: number): void {
  form.sellingPoints.splice(index, 1)
  // 至少留一个输入框，避免删空后没有可输入的入口
  if (form.sellingPoints.length === 0) addSellingPoint()
}

function openCreate(): void {
  Object.assign(form, createEmptyForm())
  // 每次打开都重新拉一次分类 / 品牌，避免用到过期的选项
  void loadCategories()
  void loadBrands()
  dialogVisible.value = true
}

/**
 * 提交新建：POST /admin/products。
 *
 * 契约里没有 `status`，后端写死 `DRAFT`，所以建出来就是草稿；
 * 成功后直接跳到该商品详情页继续编辑（详情页已可写）。
 */
async function handleCreate(): Promise<void> {
  if (!formRef.value) return

  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  submitting.value = true
  try {
    const points = form.sellingPoints
      .map((point) => point.text.trim())
      .filter((text) => text.length > 0)

    const payload: CreateProductPayload = {
      productNo: form.productNo.trim(),
      categoryId: form.categoryId,
      title: form.title.trim(),
    }
    if (form.brandId) payload.brandId = form.brandId
    if (form.subtitle.trim()) payload.subtitle = form.subtitle.trim()
    if (points.length > 0) payload.sellingPoints = points
    if (form.description.trim()) payload.description = form.description.trim()
    if (form.servicePolicy.trim()) payload.servicePolicy = form.servicePolicy.trim()

    const created = await adminProductApi.createProduct(payload)
    ElMessage.success(`已创建商品「${created.title}」，状态为草稿`)
    dialogVisible.value = false
    void router.push({ name: 'CatalogProductDetail', params: { productId: created.id } })
  } catch (error) {
    console.error('[catalog] 新建商品失败：', error)
    notifyError(error, '新建商品失败')
  } finally {
    submitting.value = false
  }
}

/** 当前状态允许的下一步（照后端 4 条边；未知状态返回空数组 → 不渲染按钮） */
function nextStatusesOf(status: string): readonly string[] {
  return PRODUCT_STATUS_TRANSITIONS[status] ?? []
}

/** 当前状态下可执行的动作名（与 `PRODUCT_STATUS_TRANSITIONS` 一一对应） */
function actionLabelOf(status: string): string {
  return PRODUCT_STATUS_ACTION_LABELS[status] ?? ''
}

/**
 * 行内状态流转：PATCH /admin/products/{id}/status。
 *
 * ⚠️ 列表项**没有** `version`，乐观锁字段叫 `mysqlVersion` —— 别取错。
 * 失败（非法流转 / 发布前置校验不满足 / 版本过期）统一交给 `error-messages` 转中文。
 */
async function handleChangeStatus(row: AdminProductItem, target: string): Promise<void> {
  if (statusChangingId.value) return
  statusChangingId.value = row.id
  try {
    await adminProductApi.changeProductStatus(row.id, {
      status: target,
      version: row.mysqlVersion,
    })
    ElMessage.success(`「${row.title}」状态已更新为「${productStatusLabel(target)}」`)
    await loadProducts()
  } catch (error) {
    console.error('[catalog] 商品状态流转失败：', error)
    notifyError(error, '状态更新失败')
  } finally {
    statusChangingId.value = null
  }
}

/** 查询：条件变化必须回到第 1 页 */
async function handleSearch(): Promise<void> {
  page.value = 1
  await loadProducts()
}

async function handleReset(): Promise<void> {
  filters.q = ''
  filters.categoryId = ''
  filters.status = ''
  page.value = 1
  await loadProducts()
}

function goDetail(row: AdminProductItem): void {
  void router.push({ name: 'CatalogProductDetail', params: { productId: row.id } })
}

onMounted(() => {
  void loadCategories()
  void loadProducts()
})
</script>

<template>
  <div data-functional-page="ProductList" class="admin-page">
    <div class="admin-top">
      <div>
        <h1 class="h1">商品管理</h1>
        <p class="caption">维护商品（SPU）信息与上下架状态；SKU 与媒体在「商品详情」页维护。</p>
      </div>
      <div class="admin-top__actions">
        <RouterLink to="/index-sync" class="btn btn--ghost">
          <Icon icon="mdi:database-sync-outline" width="16" />
          <span>商品索引任务</span>
        </RouterLink>
        <button type="button" class="btn btn--primary" @click="openCreate">
          <Icon icon="mdi:plus" width="16" />
          <span>新建商品</span>
        </button>
      </div>
    </div>

    <!-- 筛选栏 -->
    <div class="card panel filter-bar">
      <div class="filter-inputs">
        <el-input
          v-model="filters.q"
          class="filter-q"
          placeholder="搜索商品名 / SPU 编码"
          :maxlength="KEYWORD_MAX_LENGTH"
          clearable
          @keyup.enter="handleSearch"
        >
          <template #prefix>
            <Icon icon="mdi:magnify" class="search-icon" />
          </template>
        </el-input>

        <el-select
          v-model="filters.categoryId"
          class="filter-select"
          placeholder="全部分类"
          clearable
          filterable
        >
          <el-option label="全部分类" value="" />
          <el-option
            v-for="option in categoryOptions"
            :key="option.category.id"
            :label="option.label"
            :value="option.category.id"
          />
        </el-select>

        <el-select
          v-model="filters.status"
          class="filter-select"
          placeholder="全部状态"
          clearable
        >
          <el-option label="全部状态" value="" />
          <el-option
            v-for="status in PRODUCT_STATUSES"
            :key="status.value"
            :label="status.label"
            :value="status.value"
          />
        </el-select>
      </div>

      <div class="filter-actions">
        <button
          type="button"
          class="btn btn--primary btn--sm"
          :disabled="loading"
          @click="handleSearch"
        >
          <Icon icon="mdi:magnify" width="15" />
          <span>查询</span>
        </button>
        <button
          type="button"
          class="btn btn--ghost btn--sm"
          :disabled="loading"
          @click="handleReset"
        >
          <Icon icon="mdi:refresh" width="15" />
          <span>重置</span>
        </button>
      </div>
    </div>

    <div class="card table-card">
      <el-table v-loading="loading" :data="items" row-key="id" style="width: 100%">
        <el-table-column label="商品信息" min-width="320">
          <template #default="{ row }">
            <div class="t-product">
              <span class="t-product__thumb">
                <!-- cover 是需鉴权的路径，不能直接塞进 img，交给 AuthedImage 以 blob 取回 -->
                <AuthedImage :src="row.cover" :alt="row.title" />
              </span>
              <div class="t-product__body">
                <strong class="t-product__title" :title="row.title">{{ row.title }}</strong>
                <div class="t-product__meta">
                  <span class="spu-badge" :title="`SPU: ${row.productNo}`">{{ row.productNo }}</span>
                  <span class="sku-badge">{{ row.skuCount }} 个 SKU</span>
                </div>
              </div>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="分类" min-width="140" show-overflow-tooltip>
          <template #default="{ row }">
            <span class="category-text">{{ row.categoryName || '—' }}</span>
          </template>
        </el-table-column>

        <el-table-column label="品牌" min-width="120" show-overflow-tooltip>
          <template #default="{ row }">
            <span class="brand-text">{{ row.brand || '—' }}</span>
          </template>
        </el-table-column>

        <!-- 列表接口只给单一 price，故不叫「价格区间」 -->
        <el-table-column label="价格" width="130" align="right">
          <template #default="{ row }">
            <span v-if="row.price" class="product-price">
              <span class="currency">¥</span>
              <span class="amount">{{ row.price }}</span>
            </span>
            <span v-else class="text-muted">—</span>
          </template>
        </el-table-column>

        <el-table-column label="状态" width="115" align="center">
          <template #default="{ row }">
            <span class="tag" :class="statusTagClass(row.status)">
              {{ productStatusLabel(row.status) }}
            </span>
          </template>
        </el-table-column>

        <!-- 只有 esVersion 这一个依据，展示版本并支持跳转至 B05 索引任务 -->
        <el-table-column label="ES 索引" width="115" align="center">
          <template #default="{ row }">
            <RouterLink
              v-if="row.esVersion > 0"
              :to="{ path: '/index-sync', query: { productId: row.id } }"
              class="es-badge es-badge--synced"
              title="查看该商品索引任务"
            >
              <span class="es-dot"></span>
              <span>v{{ row.esVersion }}</span>
            </RouterLink>
            <RouterLink
              v-else
              :to="{ path: '/index-sync', query: { productId: row.id } }"
              class="es-badge es-badge--pending"
              title="查看该商品索引任务"
            >
              <span class="es-dot"></span>
              <span>未索引</span>
            </RouterLink>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="260" fixed="right">
          <template #default="{ row }">
            <div class="table-actions">
              <button
                type="button"
                class="btn-action btn-action--primary"
                @click="goDetail(asProduct(row))"
              >
                <Icon icon="mdi:square-edit-outline" width="14" />
                <span>详情</span>
              </button>

              <!--
                行内状态流转：只渲染后端允许的下一步（每个状态恰好 1 个），
                version 取该行的 mysqlVersion（列表项没有 version 字段）。
              -->
              <button
                v-for="target in nextStatusesOf(row.status)"
                :key="target"
                type="button"
                class="btn-action"
                :class="{
                  'btn-action--danger': target === 'OFF_SALE',
                  'btn-action--success': target === 'ON_SALE',
                }"
                :disabled="loading || statusChangingId === row.id"
                @click="handleChangeStatus(asProduct(row), target)"
              >
                <span>{{ actionLabelOf(row.status) }}</span>
              </button>

              <RouterLink
                :to="{ path: '/index-sync', query: { productId: row.id } }"
                class="btn-action btn-action--ghost"
                title="查看该商品索引任务"
              >
                <span>索引</span>
              </RouterLink>

              <!-- 索引同步仍无接口，继续 disabled + tooltip -->
              <el-tooltip content="后端尚未提供单个商品主动同步接口" placement="top">
                <span class="disabled-action">
                  <button type="button" class="btn-action btn-action--ghost" disabled>
                    <span>同步</span>
                  </button>
                </span>
              </el-tooltip>
            </div>
          </template>
        </el-table-column>

        <template #empty>
          <div class="empty-state">
            <Icon icon="mdi:package-variant-closed" width="48" class="empty-state__icon" />
            <p class="empty-state__text">暂无商品数据</p>
            <button
              v-if="filters.q || filters.categoryId || filters.status"
              type="button"
              class="btn btn--ghost btn--sm"
              @click="handleReset"
            >
              清除筛选条件
            </button>
          </div>
        </template>
      </el-table>

      <!-- 统一标准全局分页组件 -->
      <AdminPagination
        v-model:page="page"
        v-model:page-size="size"
        :total="total"
        unit-name="件商品"
        @change="loadProducts"
      />
    </div>

    <!--
      新建商品：契约里没有 status，后端固定写 DRAFT，因此标题明确写「草稿」，
      并在成功后直接跳到该商品详情页继续编辑。
    -->
    <el-dialog data-functional-overlay="ProductList" v-model="dialogVisible" title="新建商品（草稿）" width="720px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="96px">
        <el-form-item label="商品编码" prop="productNo">
          <el-input
            v-model="form.productNo"
            :maxlength="32"
            placeholder="如 SPU-2001"
            show-word-limit
          />
          <div class="form-tip">
            必填，最多 32 位；只允许大写 / 小写字母、数字、<code>-</code> 和 <code>_</code>，
            且以字母或数字开头。提交时会自动去除首尾空格并<strong>转为大写</strong>；
            <strong>创建后不可修改</strong>（后端编辑接口不接受该字段）。
          </div>
        </el-form-item>

        <el-form-item label="分类" prop="categoryId">
          <el-select v-model="form.categoryId" placeholder="请选择分类" style="width: 100%">
            <el-option
              v-for="option in categoryOptions"
              :key="option.category.id"
              :label="option.label"
              :value="option.category.id"
              :disabled="!option.category.enabled"
            />
          </el-select>
          <div class="form-tip">
            仅「启用中」的分类可选：发布前置校验要求分类处于启用状态，
            选停用分类建出来的草稿无法上架。
          </div>
        </el-form-item>

        <el-form-item label="品牌" prop="brandId">
          <el-select
            v-model="form.brandId"
            placeholder="不选表示无品牌"
            clearable
            style="width: 100%"
          >
            <el-option
              v-for="brand in brands"
              :key="brand.id"
              :label="brandOptionLabel(brand)"
              :value="brand.id"
            />
          </el-select>
        </el-form-item>

        <el-form-item label="标题" prop="title">
          <el-input v-model="form.title" :maxlength="200" placeholder="如 智听 Pro 降噪耳机" />
        </el-form-item>

        <el-form-item label="副标题" prop="subtitle">
          <el-input v-model="form.subtitle" :maxlength="255" placeholder="可选" />
        </el-form-item>

        <el-form-item label="卖点" prop="sellingPoints">
          <div class="point-editor">
            <div
              v-for="(point, index) in form.sellingPoints"
              :key="index"
              class="point-editor__row"
            >
              <el-input
                v-model="point.text"
                :maxlength="SELLING_POINT_MAX_LENGTH"
                placeholder="如 40dB 主动降噪"
              />
              <button
                type="button"
                class="btn btn--text btn--sm btn--danger-text"
                @click="removeSellingPoint(index)"
              >
                删除
              </button>
            </div>
            <button
              type="button"
              class="btn btn--ghost btn--sm"
              :disabled="form.sellingPoints.length >= SELLING_POINT_MAX_COUNT"
              @click="addSellingPoint"
            >
              ＋ 添加卖点
            </button>
          </div>
          <div class="form-tip">
            每项最多 {{ SELLING_POINT_MAX_LENGTH }} 字，不可重复，最多
            {{ SELLING_POINT_MAX_COUNT }} 条；留空的项会忽略。
          </div>
        </el-form-item>

        <el-form-item label="商品描述">
          <el-input
            v-model="form.description"
            type="textarea"
            :rows="5"
            :maxlength="200000"
            placeholder="可选。仅支持纯文本，不能包含 < 或 >"
          />
        </el-form-item>

        <el-form-item label="服务承诺">
          <el-input
            v-model="form.servicePolicy"
            type="textarea"
            :rows="2"
            :maxlength="10000"
            placeholder="可选，如 7 天无理由退换。仅支持纯文本"
          />
        </el-form-item>
      </el-form>

      <template #footer>
        <button
          type="button"
          class="btn btn--ghost"
          :disabled="submitting"
          @click="dialogVisible = false"
        >
          取消
        </button>
        <button
          type="button"
          class="btn btn--primary"
          :disabled="submitting"
          @click="handleCreate"
        >
          {{ submitting ? '提交中…' : '创建草稿' }}
        </button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
/* 筛选栏：一体化卡片 */
.filter-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 16px;
  padding: 14px 18px;
}

.filter-inputs {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
  flex: 1;
}

.filter-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.filter-q {
  width: 250px;
}

.filter-select {
  width: 170px;
}

.search-icon {
  color: var(--muted);
  font-size: 16px;
}

/* 列表内「缩略图 + 名称」单元格 */
.t-product {
  display: flex;
  align-items: center;
  gap: 12px;
}

.t-product__thumb {
  flex: 0 0 48px;
  width: 48px;
  height: 48px;
  overflow: hidden;
  border-radius: 8px;
  background: var(--bg);
  border: 1px solid var(--line);
  display: flex;
  align-items: center;
  justify-content: center;
}

.t-product__thumb img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.t-product__body {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.t-product__title {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--ink);
  line-height: 1.4;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.t-product__meta {
  display: flex;
  align-items: center;
  gap: 8px;
}

.spu-badge {
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 11px;
  background: var(--bg);
  color: var(--ink);
  padding: 1px 6px;
  border-radius: 4px;
  font-weight: 500;
  border: 1px solid #e2e8f0;
}

.sku-badge {
  font-size: 11px;
  background: rgba(0, 113, 227, 0.08);
  color: var(--cta);
  padding: 1px 6px;
  border-radius: 4px;
  font-weight: 500;
}

.category-text,
.brand-text {
  font-size: 13px;
  color: var(--ink);
}

.product-price {
  font-variant-numeric: tabular-nums;
  font-weight: 700;
  color: var(--ink);
}

.product-price .currency {
  font-size: 11px;
  color: var(--muted);
  margin-right: 2px;
  font-weight: 500;
}

.product-price .amount {
  font-size: 14px;
}

/* ES 索引状态胶囊 */
.es-badge {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 2px 8px;
  border-radius: 6px;
  font-size: 11.5px;
  font-weight: 600;
  text-decoration: none;
  transition: opacity 0.15s ease;
}

.es-badge:hover {
  opacity: 0.85;
}

.es-badge .es-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
}

.es-badge--synced {
  background: var(--bg);
  color: #059669;
  border: 1px solid #a7f3d0;
}

.es-badge--synced .es-dot {
  background: #10b981;
}

.es-badge--pending {
  background: var(--bg);
  color: var(--ink-2);
  border: 1px solid #e2e8f0;
}

.es-badge--pending .es-dot {
  background: var(--primary-soft);
}

/* 表格操作组 */
.table-actions {
  display: flex;
  align-items: center;
  gap: 6px;
}

.btn-action {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  height: 28px;
  padding: 0 9px;
  font-size: 12px;
  font-weight: 500;
  border-radius: 6px;
  border: 1px solid transparent;
  background: transparent;
  cursor: pointer;
  text-decoration: none;
  white-space: nowrap;
  transition: all 0.15s ease;
}

.btn-action--primary {
  color: var(--cta);
  background: rgba(0, 113, 227, 0.08);
  border-color: rgba(0, 113, 227, 0.18);
}

.btn-action--primary:hover {
  background: var(--cta);
  color: var(--on-accent-ink);
}

.btn-action--danger {
  color: #dc2626;
  background: var(--bg);
  border-color: #fecaca;
}

.btn-action--danger:hover {
  background: #dc2626;
  color: var(--on-accent-ink);
}

.btn-action--success {
  color: #059669;
  background: var(--bg);
  border-color: #a7f3d0;
}

.btn-action--success:hover {
  background: #059669;
  color: var(--on-accent-ink);
}

.btn-action--ghost {
  color: var(--muted);
  border-color: var(--line);
  background: var(--surface);
}

.btn-action--ghost:hover:not(:disabled) {
  color: var(--ink);
  border-color: var(--line);
  background: var(--bg);
}

.btn-action:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

/* 空状态 */
.empty-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 48px 0;
  gap: 12px;
}

.empty-state__icon {
  color: var(--muted);
  opacity: 0.5;
}

.empty-state__text {
  font-size: 14px;
  color: var(--muted);
  margin: 0;
}

/* disabled 按钮包一层 span 让 tooltip 仍可触发 */
.disabled-action {
  display: inline-flex;
}

/* 分页包裹 */
.pagination-wrap {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 14px;
  margin-top: 16px;
  padding: 0 4px;
}

/* 表单字段补充说明 */
.form-tip {
  margin-top: 6px;
  font-size: var(--fs-small);
  line-height: 1.5;
  color: var(--muted);
}

.form-tip code {
  padding: 0 3px;
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  background: var(--primary-softer);
  border-radius: 3px;
}

/* 卖点编辑器 */
.point-editor {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 8px;
  width: 100%;
}

.point-editor__row {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
}
</style>
