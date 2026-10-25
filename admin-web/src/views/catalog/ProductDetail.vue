<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { onBeforeRouteLeave, useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import ProductMediaPanel from '@/components/catalog/ProductMediaPanel.vue'
import ProductSkuPanel from '@/components/catalog/ProductSkuPanel.vue'
import { adminBrandApi } from '@/api/admin-brand'
import type { AdminBrandResponse } from '@/api/admin-brand'
import { adminCategoryApi } from '@/api/admin-category'
import type { AdminCategoryResponse } from '@/api/admin-category'
import { adminKnowledgeApi, type KnowledgeSourceItem } from '@/api/admin-knowledge'
import {
  adminProductApi,
  PRODUCT_STATUS_ACTION_LABELS,
  PRODUCT_STATUS_TRANSITIONS,
  productStatusLabel,
} from '@/api/admin-product'
import type { AdminProductDetailResponse, UpdateProductPayload } from '@/api/admin-product'
import { resolveApiErrorMessage } from '@/api/error-messages'
import { buildCategoryOptions } from '@/utils/category-options'

/**
 * 编辑商品（SPU / SKU / 媒体均可写）。
 *
 * 布局参考原型 `mall-ui-prototype/admin/product-edit.html`（左栏信息 / 右栏媒体 + 版本，
 * 1fr / 380px 两栏）：
 * - 基本信息（SPU）由只读 `el-descriptions` 换成 `el-form`，保存走 `PATCH /admin/products/{id}`；
 * - 页头按后端状态机渲染**当前允许的下一步**，走 `PATCH …/status`；
 * - 发布前置校验做成「本地预检」面板（后端才是权威，见下方说明）。
 *
 * 两个子区块已抽成独立组件（各自带对话框与业务规则，避免本文件继续膨胀）：
 * - `ProductSkuPanel` —— 规格轴 + SKU 表格 + 新增 / 编辑 / 启停 / 删除；
 * - `ProductMediaPanel` —— 媒体网格 + 上传 / 关联 / 设为主图 / 编辑 / 删除。
 * 两者写操作成功后都会回吐**整个商品详情**，由 `handleSubResourceUpdated` 接住。
 *
 * 与契约相关的几点：
 * - 乐观锁字段在响应里叫 `mysqlVersion`（**不是** `version`），提交时作为请求体的 `version`；
 * - `usageSummary` 后端目前**恒为空字符串**，为空时该区块整体不渲染（不编造内容）；
 * - `media[].url` 与 `cover` 都是**需鉴权的路径**，故统一交 `AuthedImage` 取 blob 展示
 *   （该逻辑现在在 `ProductMediaPanel` 内）。
 * - ⚠️ SKU / 媒体的**写**接口只允许 `DRAFT` / `OFF_SALE` 状态的商品，
 *   两个子组件按 `productStatus` 自行禁用并说明原因。
 */

/** 卖点编辑草稿：用对象包一层，模板里可直接 `v-model="point.text"` */
interface SellingPointDraft {
  text: string
}

/** SPU 表单模型（空串表示未填；`brandId` 空串表示无品牌） */
interface SpuForm {
  title: string
  subtitle: string
  categoryId: string
  brandId: string
  sellingPoints: SellingPointDraft[]
  description: string
  servicePolicy: string
}

/**
 * 用于「脏检查」与差分的快照：全部是**将被提交的最终值**。
 *
 * 与表单的区别：文案字段取 `trim()` 结果、卖点已去空去首尾空格。
 * 这样「只改了空格」不会被误判成修改（后端提交前同样会 `trim()`）。
 */
interface SpuSnapshot {
  title: string
  subtitle: string
  categoryId: string
  brandId: string
  sellingPoints: string[]
  description: string
  servicePolicy: string
}

/** 发布前置校验面板的一行 */
interface PrecheckItem {
  label: string
  ok: boolean
  hint: string
  actionTo?: string
  actionLabel?: string
}

/** 卖点条数上限（后端 `ProductWriteService.MAX_SELLING_POINTS`） */
const SELLING_POINT_MAX_COUNT = 20

/** 卖点单项长度上限（后端 `@Size(max = 200)`） */
const SELLING_POINT_MAX_LENGTH = 200

/** 只在这些状态下展示「发布前置校验」面板；在售时隐藏 */
const PRECHECK_STATUSES: readonly string[] = ['DRAFT', 'PENDING_REVIEW', 'OFF_SALE']

const route = useRoute()
const router = useRouter()

const loading = ref(false)
const notFound = ref(false)
const errorMessage = ref('')
const product = ref<AdminProductDetailResponse | null>(null)

const categories = ref<AdminCategoryResponse[]>([])
const brands = ref<AdminBrandResponse[]>([])

/** 关联的知识来源列表（B04 关联 B06 知识库） */
const boundKnowledgeSources = ref<KnowledgeSourceItem[]>([])
const loadingKnowledge = ref(false)

/** 分类下拉选项：按「父 → 子」重排并缩进（见 `utils/category-options.ts`） */
const categoryOptions = computed(() => buildCategoryOptions(categories.value))

const saving = ref(false)
const statusChanging = ref(false)

const formRef = ref<FormInstance>()
const form = reactive<SpuForm>(emptyForm())

/** 最近一次「已保存」的快照；「重置」与差分提交都以它为基准 */
let baseline: SpuSnapshot = emptySnapshot()

const rules: FormRules<SpuForm> = {
  title: [{ required: true, message: '请输入标题', trigger: 'blur' }],
  categoryId: [{ required: true, message: '请选择分类', trigger: 'change' }],
  sellingPoints: [{ validator: validateSellingPoints, trigger: 'change' }],
}

const productId = computed<string>(() => String(route.params.productId ?? ''))

const pageTitle = computed<string>(() => {
  if (notFound.value) return '商品不存在'
  return product.value?.title ? `编辑商品：${product.value.title}` : '商品详情'
})

/** 当前状态允许的下一步（照后端 4 条边；未知状态返回空数组 → 不渲染按钮） */
const nextStatuses = computed<string[]>(() => {
  const status = product.value?.status ?? ''
  return [...(PRODUCT_STATUS_TRANSITIONS[status] ?? [])]
})

/** 当前状态下可执行的动作名（与 `PRODUCT_STATUS_TRANSITIONS` 一一对应） */
const nextActionLabel = computed<string>(
  () => PRODUCT_STATUS_ACTION_LABELS[product.value?.status ?? ''] ?? '',
)

/** 是否只在「接近发布」的状态下展示预检面板 */
const showPrecheck = computed<boolean>(
  () => !!product.value && PRECHECK_STATUSES.includes(product.value.status),
)

/**
 * 本地预检 1/5：分类是否启用。
 * 判定依据是本页刚拉取的分类列表。
 */
const categoryEnabled = computed<boolean | null>(() => {
  const current = product.value
  if (!current) return null
  const matched = categories.value.find((item) => item.id === current.categoryId)
  return matched ? matched.enabled : null
})

/** 本地预检 2/5：是否有可售 SKU（对应原型「至少有 1 个可售 SKU」） */
const sellableSkus = computed(() => (product.value?.skus ?? []).filter((sku) => sku.onSale))
const hasSellableSku = computed(() => sellableSkus.value.length > 0)

/** 本地预检 3/5：媒体图片上传（对应原型「已上传主图与详情图」） */
const mainImages = computed(() =>
  (product.value?.media ?? []).filter((item) => item.main && item.type === 'IMAGE'),
)
const detailImages = computed(() =>
  (product.value?.media ?? []).filter((item) => !item.main && item.type === 'IMAGE'),
)
const hasActiveMainImage = computed(() => mainImages.value.length > 0)

/** 本地预检 4/5：价格与可售状态（对应原型「价格大于 0 且库存已初始化」） */
const hasValidPriceAndStock = computed(() => {
  if (sellableSkus.value.length === 0) return false
  return sellableSkus.value.every((sku) => {
    const val = Number(sku.price)
    return !Number.isNaN(val) && val > 0
  })
})

/** 本地预检 5/5：知识文档绑定（对应原型「缺少知识文档绑定（AI 问答将无法引用说明书）」） */
const hasKnowledgeBinding = computed(() => boundKnowledgeSources.value.length > 0)

const precheckItems = computed<PrecheckItem[]>(() => {
  const enabled = categoryEnabled.value
  const currentId = product.value?.id ?? ''
  return [
    {
      label: '至少 1 个可售 SKU',
      ok: hasSellableSku.value,
      hint: hasSellableSku.value
        ? `当前共有 ${sellableSkus.value.length} 个可售 SKU`
        : 'skus 中没有可售（onSale=true）的项',
    },
    {
      label: '已上传主图与商品图',
      ok: hasActiveMainImage.value,
      hint: hasActiveMainImage.value
        ? `已上传主图（${mainImages.value.length} 张）与详情图（${detailImages.value.length} 张）`
        : 'media 中没有生效主图（main=true 且 type=IMAGE）',
    },
    {
      label: '价格大于 0 且库存初始化',
      ok: hasValidPriceAndStock.value,
      hint: hasValidPriceAndStock.value
        ? '全部可售 SKU 价格均大于 0'
        : '存在价格小于等于 0 或缺少可售 SKU',
    },
    {
      label: '分类处于启用状态',
      ok: enabled === true,
      hint:
        enabled === null
          ? '分类列表未取到该分类，本地无法判定'
          : enabled
            ? '当前分类已启用'
            : '当前分类已停用，后端会拒绝上架',
    },
    {
      label: hasKnowledgeBinding.value
        ? `已绑定知识文档（${boundKnowledgeSources.value.length} 部）`
        : '缺少知识文档绑定（AI 问答将无法引用说明书）',
      ok: hasKnowledgeBinding.value,
      hint: hasKnowledgeBinding.value
        ? boundKnowledgeSources.value
            .map((item) => `${item.title}${item.activeVersionNo ? ` (v${item.activeVersionNo}生效)` : ''}`)
            .join('、')
        : '缺少说明书或 FAQ 知识源，AI 问答无法溯源引用',
      actionTo: currentId ? `/knowledge/sources?productId=${encodeURIComponent(currentId)}` : undefined,
      actionLabel: '去绑定知识文档',
    },
  ]
})

/** 表单是否与「已保存」状态不一致 */
const isDirty = computed<boolean>(() => !sameSnapshot(currentSnapshot(), baseline))

function emptyForm(): SpuForm {
  return {
    title: '',
    subtitle: '',
    categoryId: '',
    brandId: '',
    sellingPoints: [{ text: '' }],
    description: '',
    servicePolicy: '',
  }
}

function emptySnapshot(): SpuSnapshot {
  return {
    title: '',
    subtitle: '',
    categoryId: '',
    brandId: '',
    sellingPoints: [],
    description: '',
    servicePolicy: '',
  }
}

/** 把表单收敛成「将要提交的值」 */
function currentSnapshot(): SpuSnapshot {
  return {
    title: form.title.trim(),
    subtitle: form.subtitle.trim(),
    categoryId: form.categoryId,
    brandId: form.brandId,
    sellingPoints: form.sellingPoints
      .map((point) => point.text.trim())
      .filter((text) => text.length > 0),
    description: form.description.trim(),
    servicePolicy: form.servicePolicy.trim(),
  }
}

function sameStringArray(left: readonly string[], right: readonly string[]): boolean {
  return left.length === right.length && left.every((item, index) => item === right[index])
}

function sameSnapshot(left: SpuSnapshot, right: SpuSnapshot): boolean {
  return (
    left.title === right.title &&
    left.subtitle === right.subtitle &&
    left.categoryId === right.categoryId &&
    left.brandId === right.brandId &&
    left.sellingPoints.length === right.sellingPoints.length &&
    sameStringArray(left.sellingPoints, right.sellingPoints) &&
    left.description === right.description &&
    left.servicePolicy === right.servicePolicy
  )
}

/** 用后端返回的详情回填表单，并把当前值记为新的差分基准 */
function fillFormFrom(detail: AdminProductDetailResponse): void {
  form.title = detail.title
  form.subtitle = detail.subtitle
  form.categoryId = detail.categoryId
  form.brandId = detail.brandId || ''
  form.sellingPoints =
    detail.sellingPoints.length > 0
      ? detail.sellingPoints.map((text) => ({ text }))
      : [{ text: '' }]
  form.description = detail.description
  form.servicePolicy = detail.servicePolicy
  baseline = currentSnapshot()
  formRef.value?.clearValidate()
}

/** 保存 / 状态流转成功后统一更新本地详情与表单基准 */
function applyProduct(detail: AdminProductDetailResponse): void {
  product.value = detail
  fillFormFrom(detail)
}

/** 状态 → `.tag` 修饰类（与列表页口径一致；未收录的状态回退中性灰） */
function statusTagClass(status: string): string {
  switch (status) {
    case 'ON_SALE':
      return 'tag--green'
    case 'PENDING_REVIEW':
      return 'tag--amber'
    default:
      return 'tag--gray'
  }
}

/**
 * 停用项在选项里带上标注；品牌的当前值即使停用也必须可表示，故不做禁用。
 *
 * 分类的同类文案已统一到 `utils/category-options.ts`（那边还要处理层级缩进），
 * 这里只留品牌。
 */
function brandOptionLabel(brand: AdminBrandResponse): string {
  return brand.enabled ? brand.name : `${brand.name}（已停用）`
}

/**
 * 卖点校验：逐项 ≤200、不可重复、最多 20 条
 * （与后端 `ProductWriteService.encodeSellingPoints` 一致；空行在提交前会被过滤）。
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
  if (form.sellingPoints.length === 0) addSellingPoint()
}

/**
 * 后端 `ProductWriteService.normalizePlainText` 会拒绝含 `<` / `>` 的纯文本字段
 * （`description` / `servicePolicy`）。这里只在**该字段确实被修改**时拦一次，
 * 避免历史数据里的富文本 HTML 让整张表单永远无法保存。
 */
function containsMarkup(value: string): boolean {
  return value.includes('<') || value.includes('>')
}

/** 读取错误上的业务码（`apiClient` 的 BusinessError 挂在 error 上，HTTP 错误在 response.data 里） */
function errorCodeOf(error: unknown): string | undefined {
  const err = (error ?? {}) as {
    code?: unknown
    response?: { data?: { code?: unknown } }
  }
  const code = err.response?.data?.code ?? err.code
  return typeof code === 'string' && code ? code : undefined
}

/** 商品不存在：后端返回 404 + `ERR-005` */
function isNotFound(error: unknown): boolean {
  const status = ((error ?? {}) as { response?: { status?: number } }).response?.status
  return errorCodeOf(error) === 'ERR-005' || status === 404
}

/** 统一的错误提示：经 `error-messages` 映射后端错误码为中文，未命中回退后端原文 */
function notifyError(error: unknown, fallback: string): void {
  ElMessage.error(resolveApiErrorMessage(error, fallback))
}

/** 加载商品绑定的知识来源列表 */
async function loadKnowledgeSources(targetProductId: string): Promise<void> {
  if (!targetProductId) return
  loadingKnowledge.value = true
  try {
    const data = await adminKnowledgeApi.listSources({ productId: targetProductId, size: 50 })
    boundKnowledgeSources.value = data.items || []
  } catch (error) {
    console.warn('[catalog] 加载关联知识库失败：', error)
    boundKnowledgeSources.value = []
  } finally {
    loadingKnowledge.value = false
  }
}

/** 加载详情；失败只提示，不抛给调用方 */
async function loadDetail(): Promise<void> {
  const id = productId.value
  if (!id) {
    notFound.value = true
    errorMessage.value = '缺少商品 ID，无法加载详情。'
    return
  }

  loading.value = true
  notFound.value = false
  errorMessage.value = ''

  try {
    const detail = await adminProductApi.getProductDetail(id)
    applyProduct(detail)
    await loadKnowledgeSources(id)
  } catch (error) {
    console.error('[catalog] 加载商品详情失败：', error)
    product.value = null
    if (isNotFound(error)) {
      // 404 用页面内的空态承接，不再额外弹提示
      notFound.value = true
      errorMessage.value = '该商品不存在或已被删除，请返回列表重新选择。'
    } else {
      errorMessage.value = resolveApiErrorMessage(error, '加载商品详情失败')
      ElMessage.error(errorMessage.value)
    }
  } finally {
    loading.value = false
  }
}

/** 分类与品牌下拉选项（失败不阻塞详情展示，预检面板会如实标注「无法判定」） */
async function loadOptions(): Promise<void> {
  try {
    categories.value = await adminCategoryApi.listCategories()
  } catch (error) {
    console.error('[catalog] 加载分类列表失败：', error)
    notifyError(error, '加载分类列表失败')
  }
  try {
    brands.value = await adminBrandApi.listBrands()
  } catch (error) {
    console.error('[catalog] 加载品牌列表失败：', error)
    notifyError(error, '加载品牌列表失败')
  }
}

/**
 * 保存 SPU：PATCH /admin/products/{id}。
 *
 * 只提交**真正被改过的字段**（未改的键不出现，因此不会触发后端「传 `null` = 清空」的语义），
 * `version` 取当前 `mysqlVersion`。
 * 例外：`brandId` **每次都提交** —— 绕开后端把「无品牌」读成 `brand_id = 0` 的外键缺陷，
 * 详见 `api/admin-product.ts` 中 `updateProduct` 的说明。
 */
async function handleSave(): Promise<void> {
  const current = product.value
  if (!current || !formRef.value) return

  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  const snapshot = currentSnapshot()
  if (sameSnapshot(snapshot, baseline)) {
    ElMessage.info('没有需要保存的修改')
    return
  }

  // 纯文本字段只校验「本次要提交的变更」，避免历史富文本数据卡死整张表单
  if (snapshot.description !== baseline.description && containsMarkup(snapshot.description)) {
    ElMessage.error('商品描述仅支持纯文本，不能包含 < 或 >')
    return
  }
  if (snapshot.servicePolicy !== baseline.servicePolicy && containsMarkup(snapshot.servicePolicy)) {
    ElMessage.error('服务承诺仅支持纯文本，不能包含 < 或 >')
    return
  }

  const payload: UpdateProductPayload = {
    // ⚠️ 必传（可为 null）：见 api/admin-product.ts 中后端 brand_id 缺陷的说明
    brandId: form.brandId || null,
    version: current.mysqlVersion,
  }
  if (snapshot.categoryId !== baseline.categoryId) payload.categoryId = snapshot.categoryId
  if (snapshot.title !== baseline.title) payload.title = snapshot.title
  if (snapshot.subtitle !== baseline.subtitle) payload.subtitle = snapshot.subtitle || null
  if (!sameStringArray(snapshot.sellingPoints, baseline.sellingPoints)) {
    payload.sellingPoints = snapshot.sellingPoints
  }
  if (snapshot.description !== baseline.description) {
    payload.description = snapshot.description || null
  }
  if (snapshot.servicePolicy !== baseline.servicePolicy) {
    payload.servicePolicy = snapshot.servicePolicy || null
  }

  saving.value = true
  try {
    applyProduct(await adminProductApi.updateProduct(current.id, payload))
    ElMessage.success('保存成功')
  } catch (error) {
    console.error('[catalog] 保存商品失败：', error)
    notifyError(error, '保存失败')
  } finally {
    saving.value = false
  }
}

/** 重置：放弃未保存的修改，回到最近一次保存（或刚加载）的状态 */
function handleReset(): void {
  if (!product.value) return
  fillFormFrom(product.value)
  ElMessage.info('已重置为最近保存的内容')
}

/**
 * 状态流转：PATCH /admin/products/{id}/status，version 取 `mysqlVersion`。
 *
 * 未保存的修改会被丢弃（流转响应返回的是**服务端**最新详情），
 * 所以这里要求先保存或重置，避免用户以为自己的编辑还在。
 */
async function handleChangeStatus(target: string): Promise<void> {
  const current = product.value
  if (!current || statusChanging.value) return
  if (isDirty.value) {
    ElMessage.warning('存在未保存的修改，请先「保存」或「重置」，再变更状态')
    return
  }

  statusChanging.value = true
  try {
    const result = await adminProductApi.changeProductStatus(current.id, {
      status: target,
      version: current.mysqlVersion,
    })
    applyProduct(result.product)
    ElMessage.success(`状态已更新为「${productStatusLabel(target)}」`)
  } catch (error) {
    console.error('[catalog] 商品状态流转失败：', error)
    notifyError(error, '状态更新失败')
  } finally {
    statusChanging.value = false
  }
}

function goBack(): void {
  void router.push('/catalog/products')
}

/**
 * SKU / 媒体子组件写操作成功后的回调。
 *
 * 子组件拿到的是后端返回的**整个商品详情**，这里只更新只读数据（`media` / `skus` /
 * `specAxes` / `mysqlVersion` 等），**故意不调用 `fillFormFrom`**：
 * 用户可能正在编辑 SPU 表单且尚未保存，整表回填会把那些未保存的修改抹掉。
 * 因此只替换 `product`，SPU 表单与差分基准（`baseline`）保持不动 ——
 * 副作用是：此时若再保存 SPU，用的会是**子组件刚刚推进过的新版本号**（这是正确的，
 * 否则必然撞乐观锁）。
 */
function handleSubResourceUpdated(detail: AdminProductDetailResponse): void {
  product.value = detail
}

/**
 * 后端时间为 `LocalDateTime.toString()`：形如 `2026-09-20T18:12`
 * 或 `2026-09-27T15:31:53.277`。直接展示会出现 `T` 与毫秒尾巴，这里格式化为
 * `2026-09-20 18:12`（秒/毫秒非零时保留到秒）。
 */
function formatDateTime(value: string): string {
  if (!value) return '—'
  const [date, time = ''] = value.split('T')
  const withoutMillis = time.split('.')[0]
  if (!withoutMillis) return date
  // 秒为 0 时只显示到分钟（如 `18:12:00` → `18:12`）
  const clock = withoutMillis.endsWith(':00')
    ? withoutMillis.slice(0, -3)
    : withoutMillis
  return `${date} ${clock}`
}

onMounted(() => {
  void loadOptions()
  void loadDetail()
})

/** 有未保存修改时离开页面先确认，避免静默丢失编辑 */
onBeforeRouteLeave(async () => {
  if (!isDirty.value) return true
  try {
    await ElMessageBox.confirm('当前有未保存的修改，确定离开吗？', '未保存的修改', {
      confirmButtonText: '离开',
      cancelButtonText: '留下',
      type: 'warning',
    })
    return true
  } catch {
    return false
  }
})
</script>

<template>
  <div class="admin-page">
    <div class="admin-top">
      <div>
        <span class="micro">商品与目录</span>
        <h1 class="h1">{{ pageTitle }}</h1>
        <p class="caption">
          <template v-if="product">
            SPU {{ product.productNo }} · MySQL v{{ product.mysqlVersion }}
          </template>
          <template v-else>商品详情</template>
        </p>
      </div>
      <div class="admin-top__actions">
        <span v-if="product" class="tag" :class="statusTagClass(product.status)">
          {{ productStatusLabel(product.status) }}
        </span>
        <!-- 只渲染后端允许的下一步（每个状态恰好 1 个），文案取状态→动作名映射 -->
        <button
          v-for="target in nextStatuses"
          :key="target"
          type="button"
          class="btn btn--primary"
          :disabled="statusChanging || loading"
          @click="handleChangeStatus(target)"
        >
          {{ statusChanging ? '处理中…' : nextActionLabel }}
        </button>
        <button type="button" class="btn btn--ghost" @click="goBack">返回列表</button>
      </div>
    </div>

    <div class="notice notice--info">
      <div class="notice__body">
        <div class="notice__title">SPU 与 SKU、媒体均可编辑</div>
        <div class="notice__desc">
          本页可修改商品编码以外的 SPU 字段（标题 / 副标题 / 分类 / 品牌 / 卖点 / 描述 / 服务承诺），
          并按后端状态机提交审核、上架、下架；SKU 与媒体也可在此增删改。
          其中 <strong>SKU 与媒体的写操作只允许「草稿」或「已下架」状态的商品</strong>，
          其它状态下对应按钮会置灰并说明原因。
          仍<strong>未开放</strong>的是『索引同步』与『批量导入』（后端尚无接口）。
        </div>
      </div>
    </div>

    <div v-loading="loading" class="detail-body">
      <el-result
        v-if="notFound"
        icon="warning"
        title="商品不存在"
        :sub-title="errorMessage"
      >
        <template #extra>
          <button type="button" class="btn btn--primary" @click="goBack">返回列表</button>
        </template>
      </el-result>

      <div v-else-if="!product" class="detail-placeholder">
        <el-empty :description="errorMessage || '正在加载商品详情…'" />
        <button
          v-if="errorMessage && !loading"
          type="button"
          class="btn btn--ghost"
          @click="loadDetail"
        >
          重新加载
        </button>
      </div>

      <template v-else>
        <!--
          发布前置校验（对应原型 product-edit.html 的 publishGate 区块）。
          ⚠️ 这是**本地预检**：只依据本页已加载的详情与分类列表，后端才是权威判定。
        -->
        <section v-if="showPrecheck" class="card panel precheck">
          <div class="section__head">
            <h3 class="h3">发布前置校验</h3>
            <RouterLink
              v-if="!hasKnowledgeBinding && product"
              :to="`/knowledge/sources?productId=${encodeURIComponent(product.id)}`"
              class="btn btn--ghost btn--sm"
            >
              去绑定知识文档
            </RouterLink>
          </div>
          <ul class="precheck__list">
            <li
              v-for="item in precheckItems"
              :key="item.label"
              class="precheck__item"
              :class="item.ok ? 'precheck__item--ok' : 'precheck__item--bad'"
            >
              <span class="precheck__mark" aria-hidden="true">{{ item.ok ? '✓' : '✗' }}</span>
              <span class="precheck__label">{{ item.label }}</span>
              <span class="caption">—— {{ item.hint }}</span>
              <RouterLink
                v-if="item.actionTo && !item.ok"
                :to="item.actionTo"
                class="precheck__action-link"
              >
                {{ item.actionLabel }}
              </RouterLink>
            </li>
          </ul>
          <p class="caption precheck__note">
            仅为前端本地预检，<strong>以后端校验为准</strong>：后端在「发布上架」时还会校验媒体文件本身的
            生效状态等本页拿不到的条件；被拒时以后端返回的说明为准。
          </p>
          <p class="caption precheck__note">
            ⚠️ <strong>「能上架」不等于「C 端能买」</strong>：C 端加购还要求该 SKU 有库存行；
            新建 SKU 不会自动产生库存，请到「订单履约 → 库存盘点调整」补现存，或使用种子数据。
          </p>
        </section>

        <div class="detail-grid">
          <!-- 左栏 -->
          <div>
            <section class="card panel">
              <div class="section__head">
                <h3 class="h3">基本信息（SPU）</h3>
                <div class="spu-actions">
                  <button
                    type="button"
                    class="btn btn--ghost btn--sm"
                    :disabled="saving || !isDirty"
                    @click="handleReset"
                  >
                    重置
                  </button>
                  <button
                    type="button"
                    class="btn btn--primary btn--sm"
                    :disabled="saving || !isDirty"
                    @click="handleSave"
                  >
                    {{ saving ? '保存中…' : '保存' }}
                  </button>
                </div>
              </div>

              <el-form ref="formRef" :model="form" :rules="rules" label-width="96px">
                <el-form-item label="商品编码">
                  <div class="readonly-value">{{ product.productNo || '—' }}</div>
                  <div class="form-tip">后端编辑接口不接受该字段，创建后不可修改。</div>
                </el-form-item>

                <el-form-item label="标题" prop="title">
                  <el-input v-model="form.title" :maxlength="200" placeholder="请输入标题" />
                </el-form-item>

                <el-form-item label="副标题" prop="subtitle">
                  <el-input
                    v-model="form.subtitle"
                    :maxlength="255"
                    placeholder="可选，清空后保存即删除该字段"
                  />
                </el-form-item>

                <el-form-item label="分类" prop="categoryId">
                  <el-select v-model="form.categoryId" placeholder="请选择分类" style="width: 100%">
                    <el-option
                      v-for="option in categoryOptions"
                      :key="option.category.id"
                      :label="option.label"
                      :value="option.category.id"
                    />
                  </el-select>
                  <div class="form-tip">含停用分类（会标注），因为当前商品可能正挂在停用分类下。</div>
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

                <el-form-item label="商品描述" class="description-field">
                  <!--
                    该字段对应后端 `detail_html`（mediumtext，富文本 HTML）。
                    这里**按源码原样展示与编辑**（等宽字体），既不渲染 HTML（避免引入 v-html 的 XSS 面），
                    也让人能看清真实存储内容。注意后端写入只接受**纯文本**，故提示 `<` / `>` 会被拒。
                  -->
                  <el-input
                    v-model="form.description"
                    type="textarea"
                    :rows="6"
                    :maxlength="200000"
                    placeholder="后端字段为富文本 HTML；写入仅支持纯文本"
                  />
                  <div class="form-tip">
                    按源码（不渲染 HTML）展示与编辑；后端写入仅接受纯文本，不能包含
                    <code>&lt;</code> 或 <code>&gt;</code>，清空后保存即删除该字段。
                  </div>
                </el-form-item>

                <el-form-item label="服务承诺">
                  <el-input
                    v-model="form.servicePolicy"
                    type="textarea"
                    :rows="2"
                    :maxlength="10000"
                    placeholder="可选，如 7 天无理由退换"
                  />
                  <div class="form-tip">
                    仅支持纯文本，不能包含 <code>&lt;</code> 或 <code>&gt;</code>。
                  </div>
                </el-form-item>
              </el-form>

              <!-- 后端 usageSummary 目前恒为空字符串，为空时不渲染该区块 -->
              <div v-if="product.usageSummary" class="block">
                <div class="block__label">使用说明</div>
                <p class="text-block">{{ product.usageSummary }}</p>
              </div>
            </section>

            <!--
              SKU 区块：表格 + 增删改（含启停）已抽成独立组件。
              写操作只允许草稿 / 已下架状态的商品，组件内部按 productStatus 自行禁用。
            -->
            <ProductSkuPanel
              :product-id="product.id"
              :product-status="product.status"
              :category-id="product.categoryId"
              :product-version="product.mysqlVersion"
              :skus="product.skus"
              :spec-axes="product.specAxes"
              @updated="handleSubResourceUpdated"
            />
          </div>

          <!-- 右栏 -->
          <div>
            <!--
              媒体区块：网格 + 上传 / 设为主图 / 编辑 / 删除已抽成独立组件。
              图片经组件的 AuthedImage 带鉴权取 blob 展示（不能直接 <img src>）。
            -->
            <ProductMediaPanel
              :product-id="product.id"
              :product-status="product.status"
              :product-version="product.mysqlVersion"
              :media="product.media"
              @updated="handleSubResourceUpdated"
            />

            <!-- 关联知识库（B04 对齐 prototype product-edit.html 与 B06 知识库） -->
            <section class="card panel mb-16">
              <div class="section__head">
                <h3 class="h3 section-title">关联知识库</h3>
                <RouterLink
                  :to="`/knowledge/sources?productId=${encodeURIComponent(product.id)}`"
                  class="btn btn--ghost btn--sm"
                >
                  {{ boundKnowledgeSources.length ? '管理知识库' : '去绑定知识' }}
                </RouterLink>
              </div>
              <div v-if="loadingKnowledge" class="caption text-muted py-8">
                正在加载关联知识源…
              </div>
              <div v-else-if="boundKnowledgeSources.length > 0" class="bound-knowledge-list">
                <div
                  v-for="source in boundKnowledgeSources"
                  :key="source.id"
                  class="bound-knowledge-item"
                >
                  <div class="bound-knowledge-info">
                    <strong>{{ source.title }}</strong>
                    <p class="caption">
                      {{ source.sourceCode }} · {{ source.sourceType }}
                      <span v-if="source.activeVersionNo != null"> · 当前生效 v{{ source.activeVersionNo }}</span>
                    </p>
                  </div>
                  <div style="display: flex; gap: 8px; align-items: center">
                    <el-tag
                      :type="source.status === 'ENABLED' ? 'success' : 'info'"
                      size="small"
                    >
                      {{ source.status === 'ENABLED' ? '启用中' : '已停用' }}
                    </el-tag>
                    <RouterLink
                      :to="`/knowledge/versions?sourceId=${encodeURIComponent(source.id)}&title=${encodeURIComponent(source.title)}&preview=true`"
                      class="caption linkish"
                      style="color: var(--primary, #1e56a0)"
                    >
                      分块预览 →
                    </RouterLink>
                  </div>
                </div>
              </div>
              <div v-else class="bound-knowledge-empty">
                <p class="caption text-muted">
                  当前商品尚未绑定知识文档。绑定后，用户在 AI 导购与客服问答时可精准引用说明书、规格参数或保修条款。
                </p>
              </div>
            </section>

            <!-- 版本与审核（对齐原型 product-edit.html 的时间线结构） -->
            <section class="card panel">
              <h3 class="h3 section-title">版本与审核</h3>
              <el-timeline class="mb-16">
                <el-timeline-item :timestamp="`${formatDateTime(product.updatedAt)} · 运营台`" type="primary">
                  <p class="timeline-summary">
                    当前状态：{{ productStatusLabel(product.status) }}（MySQL v{{ product.mysqlVersion }}）
                  </p>
                </el-timeline-item>
                <el-timeline-item
                  v-if="product.publishedAt"
                  :timestamp="`${formatDateTime(product.publishedAt)} · 审核通过`"
                  type="success"
                >
                  <p class="timeline-summary">
                    审核通过并上架，触发索引同步（ES {{ product.esVersion > 0 ? `v${product.esVersion}` : '就绪' }}）
                  </p>
                </el-timeline-item>
                <el-timeline-item timestamp="商品初始录入 · 系统" type="info">
                  <p class="timeline-summary">
                    SPU {{ product.productNo }} · 分类：{{ product.categoryName || '未指定' }}
                  </p>
                </el-timeline-item>
              </el-timeline>

              <div class="amount-row">
                <span>MySQL 版本</span>
                <span>{{ product.mysqlVersion }}</span>
              </div>
              <div class="amount-row">
                <span>ES 版本</span>
                <!-- 只有版本号这一个依据，不断言「已同步」 -->
                <span>{{ product.esVersion > 0 ? `v${product.esVersion}` : '未索引' }}</span>
              </div>
              <div class="amount-row">
                <span>发布时间</span>
                <span>{{ product.publishedAt ? formatDateTime(product.publishedAt) : '未发布' }}</span>
              </div>
              <div class="amount-row">
                <span>更新时间</span>
                <span>{{ formatDateTime(product.updatedAt) }}</span>
              </div>
              <!-- 列表页仍只读展示 esVersion，这里如实说明为什么没有「同步」按钮 -->
              <p class="caption version-note">
                索引同步后端尚未提供接口，故不提供「同步」操作；此处只如实展示版本号。
              </p>
            </section>
          </div>
        </div>
      </template>
    </div>
  </div>
</template>

<style scoped>
/* loading 遮罩需要有高度，否则首屏加载时看不到 */
.detail-body {
  min-height: 240px;
}

.detail-placeholder {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
  padding: 24px 0 32px;
}

/* 发布前置校验面板：原型用琥珀色描边强调，这里沿用 */
.precheck {
  margin-bottom: 16px;
  border-color: var(--warning);
}

.precheck__list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin: 0;
  padding: 0;
  list-style: none;
  font-size: 14px;
}

.precheck__item {
  display: flex;
  align-items: baseline;
  gap: 8px;
}

.precheck__item--ok {
  color: var(--primary-dark);
}

.precheck__item--bad {
  color: var(--danger);
}

.precheck__mark {
  flex: 0 0 auto;
  font-weight: 700;
}

.precheck__note {
  margin: 14px 0 0;
}

/* 原型 product-edit.html 的两栏：1fr / 380px；窄屏并为一栏 */
.detail-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 380px;
  gap: 22px;
  align-items: start;
}

@media (max-width: 1080px) {
  .detail-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}

/* 卡片内小标题：抵消 .panel 已有内边距，保持与其它卡片一致 */
.section-title {
  margin-bottom: 14px;
}

/* SPU 卡片的「重置 / 保存」按钮组 */
.spu-actions {
  display: flex;
  gap: 8px;
}

/* 只读字段（商品编码）：做成静态文本，避免看起来可改 */
.readonly-value {
  display: flex;
  align-items: center;
  min-height: 32px;
  color: var(--ink);
  font-weight: 700;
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

/* 富文本源码（`detail_html`）：等宽、浅底，让「按源码展示」一眼可辨 */
.description-field :deep(.el-textarea__inner) {
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 12px;
  line-height: 1.6;
}

/* 只读字段块（使用说明，后端恒为空故通常不渲染） */
.block {
  margin-top: 18px;
}

.block__label {
  margin-bottom: 7px;
  font-size: var(--fs-small);
  font-weight: 700;
  color: var(--muted);
}

.text-block {
  font-size: var(--fs-small);
  line-height: 1.7;
  color: var(--ink-2);
  white-space: pre-wrap;
}

/* 版本卡片底部说明 */
.version-note {
  margin: 12px 0 0;
}

/* 表格行内危险操作：文字按钮的红色态 */
.btn--danger-text {
  color: var(--danger);
}

.btn--danger-text:hover {
  color: var(--danger);
  background: var(--danger-soft);
}

.precheck__label {
  font-weight: 500;
}

.precheck__action-link {
  margin-left: 8px;
  font-size: var(--fs-small);
  color: var(--cta);
  text-decoration: underline;
}

.precheck__action-link:hover {
  color: var(--cta-dark);
}

.bound-knowledge-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.bound-knowledge-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 8px 10px;
  background: var(--bg);
  border-radius: 6px;
}

.bound-knowledge-info strong {
  font-size: 13px;
  color: var(--ink);
}

.bound-knowledge-info p {
  margin: 2px 0 0;
  font-size: 12px;
  color: var(--muted);
}

.bound-knowledge-empty {
  padding: 8px 0;
}

.timeline-summary {
  margin: 0;
  font-size: 13px;
  color: var(--ink);
  line-height: 1.5;
}

.mb-16 {
  margin-bottom: 16px;
}

.py-8 {
  padding-top: 8px;
  padding-bottom: 8px;
}
</style>
