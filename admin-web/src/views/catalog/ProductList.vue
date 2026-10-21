<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter, RouterLink } from 'vue-router'
import { ElMessage } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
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

/** 每页条数：与后端缺省值一致（页面不提供切换入口） */
const PAGE_SIZE = 20

/** 分页 chip 最多同时展示的页码数（避免页数多时撑爆一行） */
const MAX_PAGE_CHIPS = 5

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

const totalPage = computed<number>(() => Math.max(1, Math.ceil(total.value / size.value)))

const rangeText = computed<string>(
  () => `共 ${total.value} 个商品 · 第 ${page.value}/${totalPage.value} 页`,
)

/** 当前页附近的页码窗口（总页数不多时全量展示） */
const pageNumbers = computed<number[]>(() => {
  const last = totalPage.value
  if (last <= MAX_PAGE_CHIPS) {
    return Array.from({ length: last }, (_, index) => index + 1)
  }

  let start = Math.max(1, page.value - Math.floor(MAX_PAGE_CHIPS / 2))
  const end = Math.min(last, start + MAX_PAGE_CHIPS - 1)
  start = Math.max(1, end - MAX_PAGE_CHIPS + 1)
  return Array.from({ length: end - start + 1 }, (_, index) => start + index)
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

async function goToPage(target: number): Promise<void> {
  if (loading.value) return
  if (target < 1 || target > totalPage.value || target === page.value) return
  page.value = target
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
  <div class="admin-page">
    <div class="admin-top">
      <div>
        <span class="micro">商品与目录 · B03</span>
        <h1 class="h1">商品管理</h1>
        <p class="caption">维护商品（SPU）信息与上下架状态；SKU 与媒体在「商品详情」页维护。</p>
      </div>
      <div class="admin-top__actions">
        <RouterLink to="/index-sync" class="btn btn--ghost">商品索引任务</RouterLink>
        <!-- 后端无批量导入接口，按钮置灰并说明原因（disabled 按钮不派发事件，故包一层 span 让 tooltip 生效） -->
        <el-tooltip content="后端尚未提供批量导入接口" placement="top">
          <span class="disabled-action">
            <button type="button" class="btn btn--ghost" disabled>批量导入</button>
          </span>
        </el-tooltip>
        <button type="button" class="btn btn--primary" @click="openCreate">＋ 新建商品</button>
      </div>
    </div>

    <div class="notice notice--info">
      <div class="notice__body">
        <div class="notice__title">SPU / SKU / 媒体均可维护（索引同步与批量导入仍未开放）</div>
        <div class="notice__desc">
          新建商品固定生成<strong>草稿</strong>，状态流转只允许「草稿 → 待审核 → 在售 → 已下架 → 待审核」，
          转「在售」时后端会做发布前置校验（分类启用、有生效主图、至少一个可售 SKU）；
          <strong>SKU 与媒体在「商品详情」页增删改</strong>，且只允许「草稿」或「已下架」状态的商品。
          『索引同步』与『批量导入』后端仍未开放，故按钮置灰。
          原型中的「价格区间」「库存」因接口未提供仍按单一价格与 SKU 数展示。
        </div>
      </div>
    </div>

    <!-- 筛选栏 -->
    <div class="card panel filter-bar">
      <el-input
        v-model="filters.q"
        class="filter-q"
        placeholder="搜索商品名 / SPU 编码"
        :maxlength="KEYWORD_MAX_LENGTH"
        clearable
        @keyup.enter="handleSearch"
      />
      <el-select v-model="filters.categoryId" class="filter-select" placeholder="全部分类">
        <el-option label="全部分类" value="" />
        <el-option
          v-for="option in categoryOptions"
          :key="option.category.id"
          :label="option.label"
          :value="option.category.id"
        />
      </el-select>
      <el-select v-model="filters.status" class="filter-select" placeholder="全部状态">
        <el-option label="全部状态" value="" />
        <el-option
          v-for="status in PRODUCT_STATUSES"
          :key="status.value"
          :label="status.label"
          :value="status.value"
        />
      </el-select>
      <button
        type="button"
        class="btn btn--primary btn--sm"
        :disabled="loading"
        @click="handleSearch"
      >
        查询
      </button>
      <button
        type="button"
        class="btn btn--ghost btn--sm"
        :disabled="loading"
        @click="handleReset"
      >
        重置
      </button>
    </div>

    <div class="card table-card">
      <el-table v-loading="loading" :data="items" row-key="id" style="width: 100%">
        <el-table-column label="商品" min-width="280">
          <template #default="{ row }">
            <div class="t-product">
              <span class="t-product__thumb">
                <!-- cover 是需鉴权的路径，不能直接塞进 img，交给 AuthedImage 以 blob 取回 -->
                <AuthedImage :src="row.cover" :alt="row.title" />
              </span>
              <div class="t-product__body">
                <strong>{{ row.title }}</strong>
                <p class="caption">{{ row.productNo }} · {{ row.skuCount }} 个 SKU</p>
              </div>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="分类" min-width="140" show-overflow-tooltip>
          <template #default="{ row }">
            <span>{{ row.categoryName || '—' }}</span>
          </template>
        </el-table-column>

        <el-table-column label="品牌" min-width="120" show-overflow-tooltip>
          <template #default="{ row }">
            <span>{{ row.brand || '—' }}</span>
          </template>
        </el-table-column>

        <!-- 列表接口只给单一 price，故不叫「价格区间」 -->
        <el-table-column label="价格" width="120" align="right">
          <template #default="{ row }">
            <span>{{ row.price ? `¥${row.price}` : '—' }}</span>
          </template>
        </el-table-column>

        <!-- 原型此列为「库存」，但列表接口没有库存字段，改为真实的 SKU 数 -->
        <el-table-column label="SKU 数" width="100" align="center">
          <template #default="{ row }">
            <span>{{ row.skuCount }}</span>
          </template>
        </el-table-column>

        <el-table-column label="状态" width="110" align="center">
          <template #default="{ row }">
            <span class="tag" :class="statusTagClass(row.status)">
              {{ productStatusLabel(row.status) }}
            </span>
          </template>
        </el-table-column>

        <!-- 只有 esVersion 这一个依据，展示版本并支持跳转至 B05 索引任务 -->
        <el-table-column label="索引" width="110" align="center">
          <template #default="{ row }">
            <RouterLink
              v-if="row.esVersion > 0"
              :to="{ path: '/index-sync', query: { productId: row.id } }"
              class="caption"
              style="text-decoration: underline; color: var(--primary)"
              title="查看该商品索引任务"
            >
              ES v{{ row.esVersion }}
            </RouterLink>
            <RouterLink
              v-else
              :to="{ path: '/index-sync', query: { productId: row.id } }"
              class="tag tag--gray"
              title="查看该商品索引任务"
            >
              未索引
            </RouterLink>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="320" fixed="right">
          <template #default="{ row }">
            <button
              type="button"
              class="btn btn--text btn--sm"
              @click="goDetail(asProduct(row))"
            >
              详情
            </button>

            <!--
              行内状态流转：只渲染后端允许的下一步（每个状态恰好 1 个），
              version 取该行的 mysqlVersion（列表项没有 version 字段）。
            -->
            <button
              v-for="target in nextStatusesOf(row.status)"
              :key="target"
              type="button"
              class="btn btn--text btn--sm"
              :class="{ 'btn--danger-text': target === 'OFF_SALE' }"
              :disabled="loading || statusChangingId === row.id"
              @click="handleChangeStatus(asProduct(row), target)"
            >
              {{ actionLabelOf(row.status) }}
            </button>

            <RouterLink
              :to="{ path: '/index-sync', query: { productId: row.id } }"
              class="btn btn--text btn--sm"
            >
              索引任务
            </RouterLink>

            <!-- 索引同步仍无接口，继续 disabled + tooltip -->
            <el-tooltip content="后端尚未提供索引同步接口" placement="top">
              <span class="disabled-action">
                <button type="button" class="btn btn--text btn--sm" disabled>同步</button>
              </span>
            </el-tooltip>
          </template>
        </el-table-column>

        <template #empty>
          <el-empty description="暂无商品数据" />
        </template>
      </el-table>
    </div>

    <!-- 分页：原型为「共 N 个商品 · 第 X/Y 页」+ .chips 里的 .chip 按钮 -->
    <div class="pager">
      <span class="caption">{{ rangeText }}</span>
      <div class="chips">
        <button
          type="button"
          class="chip"
          :disabled="loading || page <= 1"
          @click="goToPage(page - 1)"
        >
          上一页
        </button>
        <button
          v-for="target in pageNumbers"
          :key="target"
          type="button"
          class="chip"
          :class="{ active: target === page }"
          :disabled="loading"
          @click="goToPage(target)"
        >
          {{ target }}
        </button>
        <button
          type="button"
          class="chip"
          :disabled="loading || page >= totalPage"
          @click="goToPage(page + 1)"
        >
          下一页
        </button>
      </div>
    </div>

    <!--
      新建商品：契约里没有 status，后端固定写 DRAFT，因此标题明确写「草稿」，
      并在成功后直接跳到该商品详情页继续编辑。
    -->
    <el-dialog v-model="dialogVisible" title="新建商品（草稿）" width="720px" destroy-on-close>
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
/* 筛选栏：原型是 .card.panel 内一行 flex 的输入框 + 下拉 + 按钮 */
.filter-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 14px;
  margin-bottom: 16px;
}

.filter-q {
  width: 240px;
}

.filter-select {
  width: 180px;
}

/* disabled 按钮不派发鼠标事件，包一层 span 让 tooltip 仍可触发 */
.disabled-action {
  display: inline-flex;
}

/* 列表内「缩略图 + 名称」单元格：给 AuthedImage 一个固定尺寸容器 */
.t-product__thumb {
  flex: 0 0 auto;
  width: 46px;
  height: 46px;
  overflow: hidden;
  border-radius: var(--r-sm);
}

.t-product__body {
  min-width: 0;
}

.t-product__body strong {
  font-weight: 700;
}

/* 表格行内危险操作：文字按钮的红色态 */
.btn--danger-text {
  color: var(--danger);
}

.btn--danger-text:hover {
  color: var(--danger);
  background: var(--danger-soft);
}

/* 分页行：左侧文案 + 右侧 .chips */
.pager {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 14px;
  margin-top: 14px;
}

/* 表单字段补充说明（与 CategoryList 保持同一形态） */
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

/* 卖点可增删编辑器：一行一个输入框 + 删除按钮 */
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
