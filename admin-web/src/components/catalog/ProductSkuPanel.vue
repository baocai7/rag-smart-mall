<script setup lang="ts">
import { computed, nextTick, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import adminProductApi, { isProductEditable, productStatusLabel } from '@/api/admin-product'
import type {
  AdminProductDetailResponse,
  AdminProductSku,
  AdminProductSpecAxis,
  CreateProductSkuPayload,
  ProductSkuSpecPayload,
  ReplaceProductSkuPayload,
} from '@/api/admin-product'
import adminAttributeApi from '@/api/admin-attribute'
import type { CategoryAttributeResponse } from '@/api/admin-attribute'
import { resolveApiErrorMessage } from '@/api/error-messages'

/**
 * SKU 管理面板（可写版）。
 *
 * 本组件取代了 `ProductDetail.vue` 里原先那份**只读**的「规格与 SKU」区块，
 * 接上后端的 SKU 写接口（新增 / 整体替换 / 删除）。
 *
 * 关键契约（逐条对照后端 `ProductSkuWriteService` / `AdminProductSkuController`）：
 * - 写操作只允许 `DRAFT` / `OFF_SALE` 状态的商品（`SKU changes require a DRAFT or
 *   OFF_SALE product.`），故非该状态时全部按钮 `disabled` + tooltip；
 * - 删除前该 SKU 必须已停用（`Disable the SKU before deleting it.`），故可售态行置灰；
 * - 写操作成功后后端返回**整个商品详情**，本组件据此 `emit('updated', detail)`，
 *   由父页面整体刷新（含 `productVersion`）。删除返回 204 无响应体，本组件重新拉一次详情再 emit。
 *
 * 「启用 / 停用」没有独立接口，只能走 `replaceProductSku`（PUT 整体替换）。
 */

interface Props {
  productId: string
  /** 商品状态；非 DRAFT / OFF_SALE 时全部写操作禁用 */
  productStatus: string
  /** 该商品的分类 ID —— 用于拉取 SKU 规格模板 */
  categoryId: string
  /** 商品当前的乐观锁版本（详情里的 mysqlVersion）；写操作都要带 */
  productVersion: number
  skus: AdminProductSku[]
  specAxes: AdminProductSpecAxis[]
}

const props = defineProps<Props>()

const emit = defineEmits<{ (e: 'updated', detail: AdminProductDetailResponse): void }>()

/** 「只有草稿 / 已下架可改 SKU」的说明文案（后端原文的中文） */
const EDIT_LOCKED_TIP = '只有「草稿」或「已下架」状态的商品才能增删改 SKU'

/** SKU 编码规则：允许数字开头，只允许大写字母 / 数字 / 下划线 / 连字符，最多 64 位 */
const SKU_CODE_PATTERN = /^[A-Z0-9][A-Z0-9_-]{0,63}$/

/**
 * 价格规则：整数部分 1–10 位、小数最多 2 位。
 *
 * 整数部分限 10 位即等价于「≤ 9999999999.99」，与后端
 * `salePrice must be between 0 and 9999999999.99 with at most 2 decimals.` 同口径。
 */
const PRICE_PATTERN = /^\d{1,10}(\.\d{1,2})?$/

/** 后端 `mall_attribute.value_type` 的全部合法取值 */
const KNOWN_VALUE_TYPES = ['TEXT', 'NUMBER', 'BOOLEAN', 'OPTION']

/** 表单模型（规格值按 attributeId 存放，提交时用模板构造成 `ProductSkuSpecPayload[]`） */
interface SkuForm {
  skuCode: string
  barcode: string
  salePrice: string
  marketPrice: string
  weightGrams: number
  sort: number
  enabled: boolean
  specs: Record<string, string>
}

const editable = computed(() => isProductEditable(props.productStatus))

// —————————————— 规格模板 ——————————————

const templateAttrs = ref<CategoryAttributeResponse[]>([])
const templateLoading = ref(false)
const templateError = ref('')

/**
 * 拉取分类属性模板，只保留 `sku === true`（影响 SKU）的项，按 sortOrder 升序。
 * 失败只提示并置空，不抛给调用方，避免炸页面。
 */
async function loadTemplate(): Promise<void> {
  if (!props.categoryId) {
    templateAttrs.value = []
    templateError.value = ''
    return
  }
  templateLoading.value = true
  templateError.value = ''
  try {
    const all = await adminAttributeApi.listCategoryAttributes(props.categoryId)
    templateAttrs.value = all
      .filter((item) => item.sku)
      .sort((a, b) => a.sortOrder - b.sortOrder)
  } catch (error) {
    console.error('[catalog] 加载分类属性模板失败：', error)
    templateError.value = resolveApiErrorMessage(error, '加载分类属性模板失败')
    templateAttrs.value = []
  } finally {
    templateLoading.value = false
  }
}

// 分类变化时重新拉模板（父页面切分类会传新 categoryId）
watch(() => props.categoryId, () => void loadTemplate(), { immediate: true })

/** `optionJson` 是后端 `@JsonRawValue` 内联的**原始结构**，到前端已是数组，**不要 JSON.parse** */
function optionValues(attr: CategoryAttributeResponse): string[] {
  if (!Array.isArray(attr.optionJson)) return []
  return attr.optionJson.filter((item): item is string => typeof item === 'string')
}

/** OPTION 属性的选项数据异常（不是数组）—— 给空选项并在表单里如实说明 */
function hasOptionDataIssue(attr: CategoryAttributeResponse): boolean {
  return !Array.isArray(attr.optionJson)
}

function isKnownValueType(valueType: string): boolean {
  return KNOWN_VALUE_TYPES.includes(valueType)
}

/** 标签带上单位（如「净含量（g）」） */
function attrLabel(attr: CategoryAttributeResponse): string {
  return attr.unit ? `${attr.name}（${attr.unit}）` : attr.name
}

function specPlaceholder(attr: CategoryAttributeResponse): string {
  if (attr.valueType === 'NUMBER') return attr.unit ? `请输入数值（${attr.unit}）` : '请输入数值'
  return '请输入'
}

// —————————————— 对话框与表单 ——————————————

const dialogVisible = ref(false)
const isEdit = ref(false)
const submitting = ref(false)
/** 编辑中的 SKU 行（乐观锁 `version` 取自它） */
const editingSku = ref<AdminProductSku | null>(null)
/** 表格行内操作进行中的 SKU id（用于临时禁用该行按钮） */
const busySkuId = ref<string | null>(null)

const formRef = ref<FormInstance>()
const form = reactive<SkuForm>({
  skuCode: '',
  barcode: '',
  salePrice: '',
  marketPrice: '',
  weightGrams: 0,
  sort: 0,
  enabled: true,
  specs: {},
})

const dialogTitle = computed(() => (isEdit.value ? '编辑 SKU' : '新增 SKU'))

/** 无规格模板时无法构造 specs，禁止提交 */
const canSubmit = computed(() => templateAttrs.value.length > 0)

const rules = computed<FormRules>(() => {
  const specRules: FormRules = {}
  for (const attr of templateAttrs.value) {
    if (!attr.required) continue
    // 必填规格：后端原文 `All required SKU specifications must be provided.`
    const name = attr.name
    specRules[`specs.${attr.attributeId}`] = [
      {
        validator: (_rule, value, callback) => {
          const raw = typeof value === 'string' ? value.trim() : ''
          if (!raw) {
            callback(new Error(`请填写规格「${name}」`))
            return
          }
          callback()
        },
        trigger: ['blur', 'change'],
      },
    ]
  }
  return {
    skuCode: [
      {
        validator: (_rule, value, callback) => {
          const raw = typeof value === 'string' ? value.trim().toUpperCase() : ''
          if (!raw) {
            callback(new Error('请输入 SKU 编码'))
            return
          }
          if (!SKU_CODE_PATTERN.test(raw)) {
            callback(
              new Error('仅大写字母、数字、下划线、连字符，最多 64 位；提交后自动转为大写'),
            )
            return
          }
          callback()
        },
        trigger: 'blur',
      },
    ],
    salePrice: [
      {
        validator: (_rule, value, callback) => {
          const raw = typeof value === 'string' ? value.trim() : ''
          if (!raw) {
            callback(new Error('请填写销售价'))
            return
          }
          if (!PRICE_PATTERN.test(raw)) {
            callback(new Error('需为数字，最多 2 位小数，范围 0 – 9999999999.99'))
            return
          }
          callback()
        },
        trigger: 'blur',
      },
    ],
    marketPrice: [
      {
        // 市场价选填：留空即不填；填了则按同规则校验
        validator: (_rule, value, callback) => {
          const raw = typeof value === 'string' ? value.trim() : ''
          if (raw && !PRICE_PATTERN.test(raw)) {
            callback(new Error('需为数字，最多 2 位小数，范围 0 – 9999999999.99'))
            return
          }
          callback()
        },
        trigger: 'blur',
      },
    ],
    weightGrams: [
      {
        validator: (_rule, value, callback) => {
          if (typeof value !== 'number' || !Number.isInteger(value) || value < 0) {
            callback(new Error('重量需为不小于 0 的整数'))
            return
          }
          callback()
        },
        trigger: 'change',
      },
    ],
    sort: [
      {
        validator: (_rule, value, callback) => {
          if (typeof value !== 'number' || !Number.isInteger(value) || value < 0) {
            callback(new Error('排序需为不小于 0 的整数'))
            return
          }
          callback()
        },
        trigger: 'change',
      },
    ],
    ...specRules,
  }
})

function openCreate(): void {
  isEdit.value = false
  editingSku.value = null
  const specDefaults: Record<string, string> = {}
  for (const attr of templateAttrs.value) specDefaults[attr.attributeId] = ''
  Object.assign(form, {
    skuCode: '',
    barcode: '',
    salePrice: '',
    marketPrice: '',
    weightGrams: 0,
    sort: 0,
    enabled: true,
    specs: specDefaults,
  })
  dialogVisible.value = true
  void nextTick(() => formRef.value?.clearValidate())
}

function openEdit(row: AdminProductSku): void {
  isEdit.value = true
  editingSku.value = row
  // ⚠️ 行内 `specs` 的键是**属性名称**，提交需要 `attributeId`，故按模板的 name 反查预填
  const specValues: Record<string, string> = {}
  for (const attr of templateAttrs.value) {
    const value = row.specs?.[attr.name]
    specValues[attr.attributeId] = typeof value === 'string' ? value : ''
  }
  Object.assign(form, {
    skuCode: row.code,
    barcode: row.barcode ?? '',
    salePrice: row.price,
    marketPrice: row.marketPrice ?? '',
    weightGrams: row.weightGrams,
    // ⚠️ `AdminProductSku` 没有 sort 字段（详情接口不回传），预填只能给 0，
    // 提交时会以表单值为准（用户可在此改），见交付报告中的接口契约缺口说明。
    sort: 0,
    enabled: row.onSale,
    specs: specValues,
  })
  dialogVisible.value = true
  void nextTick(() => formRef.value?.clearValidate())
}

/** 表单规格值 → 提交用 `ProductSkuSpecPayload[]`；**留空的属性从数组里省略**（后端要求 1..255 字符） */
function collectSpecs(): ProductSkuSpecPayload[] {
  const result: ProductSkuSpecPayload[] = []
  for (const attr of templateAttrs.value) {
    const raw = form.specs[attr.attributeId]
    const value = typeof raw === 'string' ? raw.trim() : ''
    if (!value) continue
    result.push({ attributeId: attr.attributeId, value })
  }
  return result
}

/** 行内 `specs`（名称 → 值）→ `ProductSkuSpecPayload[]`（名称经模板映射回 attributeId） */
function specsFromRow(row: AdminProductSku): ProductSkuSpecPayload[] {
  const result: ProductSkuSpecPayload[] = []
  for (const attr of templateAttrs.value) {
    const value = row.specs?.[attr.name]
    if (typeof value === 'string' && value.trim()) {
      result.push({ attributeId: attr.attributeId, value: value.trim() })
    }
  }
  return result
}

async function handleSubmit(): Promise<void> {
  if (!formRef.value) return
  if (!canSubmit.value) {
    ElMessage.error('该分类未配置影响 SKU 的属性，无法维护规格')
    return
  }

  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  // 动态必填兜底：即使某个动态 el-form-item 的校验未触发，也不放过必填项
  const missing = templateAttrs.value.filter(
    (attr) => attr.required && !(form.specs[attr.attributeId] ?? '').trim(),
  )
  if (missing.length > 0) {
    ElMessage.error(`请填写必填规格：${missing.map((attr) => attr.name).join('、')}`)
    return
  }

  submitting.value = true
  try {
    const skuCode = form.skuCode.trim().toUpperCase()
    const barcode = form.barcode.trim()
    const marketPrice = form.marketPrice.trim()
    const specs = collectSpecs()

    if (isEdit.value) {
      const row = editingSku.value
      if (!row) return
      // 编辑 = 整体替换：必须同时带 SKU 自身的 version 与商品的 productVersion
      const payload: ReplaceProductSkuPayload = {
        skuCode,
        specs,
        salePrice: form.salePrice.trim(),
        weightGrams: form.weightGrams,
        enabled: form.enabled,
        sort: form.sort,
        version: row.version,
        productVersion: props.productVersion,
        // 空串按「不填」处理：显式传 null，语义上等同于清空
        barcode: barcode ? barcode : null,
        marketPrice: marketPrice ? marketPrice : null,
      }
      const detail = await adminProductApi.replaceProductSku(props.productId, row.id, payload)
      ElMessage.success('保存成功')
      dialogVisible.value = false
      emit('updated', detail)
    } else {
      const payload: CreateProductSkuPayload = {
        skuCode,
        specs,
        salePrice: form.salePrice.trim(),
        weightGrams: form.weightGrams,
        enabled: form.enabled,
        sort: form.sort,
        productVersion: props.productVersion,
      }
      // 选填字段为空时不提交该键，交给后端保持缺省（不填）
      if (barcode) payload.barcode = barcode
      if (marketPrice) payload.marketPrice = marketPrice
      const detail = await adminProductApi.createProductSku(props.productId, payload)
      ElMessage.success('新增成功')
      dialogVisible.value = false
      emit('updated', detail)
    }
  } catch (error) {
    console.error('[catalog] 保存 SKU 失败：', error)
    ElMessage.error(resolveApiErrorMessage(error, '保存 SKU 失败'))
  } finally {
    submitting.value = false
  }
}

/**
 * 启用 / 停用 —— 后端没有独立接口，只能走 `replaceProductSku` 整体替换：
 * 把该行的其它字段**原样带上**，只把 `enabled` 取反。
 */
async function handleToggleSale(row: AdminProductSku): Promise<void> {
  const nextEnabled = !row.onSale
  try {
    await ElMessageBox.confirm(
      `确定将 SKU「${row.code}」设为${nextEnabled ? '可售' : '不可售'}吗？` +
        '注意：详情接口未回传排序值，本次提交会把该 SKU 的排序重置为 0；' +
        '如需保留排序，请改用「编辑」对话框维护。',
      '状态变更确认',
      { confirmButtonText: '确定', cancelButtonText: '取消', type: 'warning' },
    )
  } catch {
    // 用户取消
    return
  }

  busySkuId.value = row.id
  try {
    const payload: ReplaceProductSkuPayload = {
      skuCode: row.code,
      specs: specsFromRow(row),
      salePrice: row.price,
      weightGrams: row.weightGrams,
      enabled: nextEnabled,
      // ⚠️ 接口契约缺口：`AdminProductSku` 不含 sort 字段（详情不回传），
      // PUT 又要求 sort 必填，故这里只能保守地传 0（已在确认框里向用户说明）。
      sort: 0,
      version: row.version,
      productVersion: props.productVersion,
      barcode: row.barcode ? row.barcode : null,
      marketPrice: row.marketPrice ? row.marketPrice : null,
    }
    const detail = await adminProductApi.replaceProductSku(props.productId, row.id, payload)
    ElMessage.success(nextEnabled ? '已启用' : '已停用')
    emit('updated', detail)
  } catch (error) {
    console.error('[catalog] 更新 SKU 状态失败：', error)
    ElMessage.error(resolveApiErrorMessage(error, '状态更新失败'))
  } finally {
    busySkuId.value = null
  }
}

/** 删除：二次确认 + 两个乐观锁版本；删除接口返回 204，故重新拉详情后 emit */
async function handleDelete(row: AdminProductSku): Promise<void> {
  try {
    await ElMessageBox.confirm(
      `确定删除 SKU「${row.code}」吗？该操作不可撤销。`,
      '删除确认',
      { confirmButtonText: '确定', cancelButtonText: '取消', type: 'warning' },
    )
  } catch {
    // 用户取消
    return
  }

  busySkuId.value = row.id
  try {
    await adminProductApi.deleteProductSku(
      props.productId,
      row.id,
      row.version,
      props.productVersion,
    )
    ElMessage.success('删除成功')
    // 删除是 204 无响应体，拿不到详情，故主动重拉一次再交给父页面刷新
    try {
      const detail = await adminProductApi.getProductDetail(props.productId)
      emit('updated', detail)
    } catch (error) {
      console.error('[catalog] 删除 SKU 后刷新商品详情失败：', error)
      ElMessage.warning('SKU 已删除，但刷新详情失败，请手动刷新页面')
    }
  } catch (error) {
    console.error('[catalog] 删除 SKU 失败：', error)
    ElMessage.error(resolveApiErrorMessage(error, '删除失败'))
  } finally {
    busySkuId.value = null
  }
}

/**
 * el-table 插槽的 `row` 被 Element Plus 标注为宽泛的 `DefaultRow`，
 * 这里统一收窄回 `AdminProductSku`。
 */
function asSku(row: unknown): AdminProductSku {
  return row as AdminProductSku
}

/** 规格组合 → 「值1 / 值2」；无规格时给占位符 */
function specsText(sku: AdminProductSku): string {
  const values = Object.values(sku.specs ?? {})
  return values.length > 0 ? values.join(' / ') : '—'
}
</script>

<template>
  <section class="card panel">
    <div class="panel__head">
      <h3 class="h3">规格与 SKU</h3>
      <!-- 非 DRAFT / OFF_SALE 时禁用新增；disabled 按钮不派发事件，包一层 span 让 tooltip 生效 -->
      <el-tooltip :disabled="editable" :content="EDIT_LOCKED_TIP" placement="top">
        <span class="action-item">
          <button
            type="button"
            class="btn btn--primary btn--sm"
            :disabled="!editable"
            @click="openCreate"
          >
            ＋ 新增 SKU
          </button>
        </span>
      </el-tooltip>
    </div>

    <p v-if="!editable" class="caption panel__note">
      当前商品状态为「{{ productStatusLabel(props.productStatus) }}」，{{ EDIT_LOCKED_TIP }}。
    </p>

    <!-- 规格轴（沿用只读区块的视觉） -->
    <div v-if="props.specAxes.length > 0" class="spec-axes">
      <div v-for="axis in props.specAxes" :key="axis.name" class="chips spec-chips">
        <span class="caption spec-chips__label">{{ axis.name }}：</span>
        <span v-for="value in axis.values" :key="value" class="chip">{{ value }}</span>
      </div>
    </div>
    <p v-else class="caption">该商品未定义规格轴</p>

    <el-table
      v-loading="busySkuId !== null"
      :data="props.skus"
      row-key="id"
      style="width: 100%; margin-top: 14px"
    >
      <el-table-column prop="code" label="SKU 编码" min-width="150" show-overflow-tooltip />
      <el-table-column label="规格" min-width="170">
        <template #default="{ row }">{{ specsText(asSku(row)) }}</template>
      </el-table-column>
      <el-table-column label="价格" width="110" align="right">
        <template #default="{ row }">{{ row.price ? `¥${row.price}` : '—' }}</template>
      </el-table-column>
      <el-table-column label="市场价" width="110" align="right">
        <template #default="{ row }">
          {{ row.marketPrice ? `¥${row.marketPrice}` : '—' }}
        </template>
      </el-table-column>
      <el-table-column label="重量(g)" width="100" align="right">
        <template #default="{ row }">{{ row.weightGrams }}</template>
      </el-table-column>
      <!--
        ⚠️ 这里是 `mall_sku.stock_hint` —— SKU 自带的**提示值**，不是真实库存。
        真实可售量是后端库存表按「已启用仓库」汇总的 `available_qty`，而管理端**没有库存接口**
        （既读不到也改不了），所以本列不能当作库存使用。表格下方有完整说明。
      -->
      <el-table-column width="110" align="right">
        <template #header>
          <el-tooltip
            content="SKU 字段自带的提示值（mall_sku.stock_hint），不是真实库存；真实库存不在本管理端维护。"
            placement="top"
          >
            <span class="col-head">
              库存提示<span class="col-head__mark" aria-hidden="true">ⓘ</span>
            </span>
          </el-tooltip>
        </template>
        <template #default="{ row }">{{ row.stockHint }}</template>
      </el-table-column>
      <el-table-column label="状态" width="100" align="center">
        <template #default="{ row }">
          <span class="tag" :class="row.onSale ? 'tag--green' : 'tag--gray'">
            {{ row.onSale ? '可售' : '不可售' }}
          </span>
        </template>
      </el-table-column>
      <el-table-column label="条码" min-width="140" show-overflow-tooltip>
        <template #default="{ row }">{{ row.barcode || '—' }}</template>
      </el-table-column>
      <!--
        操作列宽按**实测**留足：3 个文字按钮各 60px（13px 字号 + 左右各 16px 内边距）
        + 按钮间的空白间隙 + 单元格内边距 12px×2 ≈ 212px。
        原来给 200px 会挤到第三行去（实测 spanTop = [13,13,49]，行高被撑到 98px），
        故给到 232px 并用 nowrap 兜底。
      -->
      <el-table-column label="操作" width="232" fixed="right" class-name="sku-action-cell">
        <template #default="{ row }">
          <el-tooltip :disabled="editable" :content="EDIT_LOCKED_TIP" placement="top">
            <span class="action-item">
              <button
                type="button"
                class="btn btn--text btn--sm"
                :disabled="!editable || busySkuId === row.id"
                @click="openEdit(asSku(row))"
              >
                编辑
              </button>
            </span>
          </el-tooltip>
          <el-tooltip :disabled="editable" :content="EDIT_LOCKED_TIP" placement="top">
            <span class="action-item">
              <button
                type="button"
                class="btn btn--text btn--sm"
                :disabled="!editable || busySkuId === row.id"
                @click="handleToggleSale(asSku(row))"
              >
                {{ row.onSale ? '停用' : '启用' }}
              </button>
            </span>
          </el-tooltip>
          <!-- 业务规则：可售态 SKU 不允许删除（ERR-007），置灰并提示先停用 -->
          <el-tooltip
            :disabled="editable && !row.onSale"
            :content="editable ? '请先停用该 SKU 再删除' : EDIT_LOCKED_TIP"
            placement="top"
          >
            <span class="action-item">
              <button
                type="button"
                class="btn btn--text btn--sm btn--danger-text"
                :disabled="!editable || row.onSale || busySkuId === row.id"
                @click="handleDelete(asSku(row))"
              >
                删除
              </button>
            </span>
          </el-tooltip>
        </template>
      </el-table-column>

      <template #empty>
        <el-empty description="该商品暂无 SKU" />
      </template>
    </el-table>

    <!--
      ⚠️ 库存不在本管理端维护 —— 这是 B 端与 C 端之间最容易误解的一处（已实测，见
      《今日完成报告-2026-09-29-管理端》§十二）。写在这里而不是只放进 tooltip，
      是因为「新建 SKU」这个动作就发生在本组件，用户需要当场知道。
    -->
    <p class="caption inventory-note">
      ⚠️ <strong>库存不在本管理端维护</strong>：上表「库存提示」是 SKU 字段自带的提示值，
      <strong>不是真实库存</strong>。真实可售量由后端库存表按「已启用仓库」汇总
      <code>available_qty</code>（实测：无库存记录时按 <code>0</code> 处理），
      而后端<strong>没有提供库存接口</strong> —— 这里既读不到、也改不了库存，
      <strong>新建的 SKU 不会产生库存记录</strong>，C 端加购会被拒
      （<code>ERR-006</code>「Requested quantity exceeds currently available stock.」）。
      库存目前只能由 DB 种子 / SQL 维护。
    </p>

    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="560px" destroy-on-close>
      <!-- 分类未配置影响 SKU 的属性：如实说明，并禁止提交 -->
      <div v-if="!canSubmit && !templateLoading" class="notice notice--info form-notice">
        <div class="notice__body">
          <div class="notice__title">该分类未配置影响 SKU 的属性，无法维护规格</div>
          <div class="notice__desc">
            请先到「属性管理」把属性绑定到该分类并勾选「影响 SKU」。
          </div>
        </div>
      </div>
      <p v-else-if="templateError" class="caption form-notice">{{ templateError }}</p>

      <el-form
        ref="formRef"
        v-loading="templateLoading"
        :model="form"
        :rules="rules"
        label-width="96px"
      >
        <el-form-item label="SKU 编码" prop="skuCode">
          <el-input v-model="form.skuCode" placeholder="如 BLACK-256G" maxlength="64" />
          <div class="form-tip">
            仅大写字母、数字、下划线、连字符，最多 64 位；提交后自动转为大写。
          </div>
        </el-form-item>

        <el-form-item label="条码" prop="barcode">
          <el-input v-model="form.barcode" placeholder="选填，最多 64 字符" maxlength="64" />
        </el-form-item>

        <!-- 动态规格：模板来自分类属性（sku === true），按 valueType 决定控件 -->
        <el-form-item
          v-for="attr in templateAttrs"
          :key="attr.attributeId"
          :label="attrLabel(attr)"
          :prop="`specs.${attr.attributeId}`"
        >
          <el-select
            v-if="attr.valueType === 'OPTION'"
            v-model="form.specs[attr.attributeId]"
            clearable
            placeholder="请选择"
            style="width: 100%"
          >
            <el-option v-for="opt in optionValues(attr)" :key="opt" :label="opt" :value="opt" />
          </el-select>
          <!-- BOOLEAN 只接受小写字符串 'true' / 'false'，故直接用字符串选项 -->
          <el-select
            v-else-if="attr.valueType === 'BOOLEAN'"
            v-model="form.specs[attr.attributeId]"
            clearable
            placeholder="请选择"
            style="width: 100%"
          >
            <el-option label="true" value="true" />
            <el-option label="false" value="false" />
          </el-select>
          <el-input
            v-else
            v-model="form.specs[attr.attributeId]"
            :placeholder="specPlaceholder(attr)"
          />
          <div v-if="attr.valueType === 'OPTION' && hasOptionDataIssue(attr)" class="caption spec-tip">
            选项数据异常（非数组），该规格暂不可选，请检查属性配置。
          </div>
          <div v-else-if="!isKnownValueType(attr.valueType)" class="caption spec-tip">
            未知属性类型「{{ attr.valueType }}」，将按文本提交。
          </div>
        </el-form-item>

        <el-form-item label="销售价" prop="salePrice">
          <el-input v-model="form.salePrice" placeholder="如 899.00" />
          <div class="form-tip">需为数字，最多 2 位小数，范围 0 – 9999999999.99。</div>
        </el-form-item>

        <el-form-item label="市场价" prop="marketPrice">
          <el-input v-model="form.marketPrice" placeholder="选填，如 1099.00" />
        </el-form-item>

        <el-form-item label="重量(g)" prop="weightGrams">
          <el-input-number v-model="form.weightGrams" :min="0" :precision="0" />
        </el-form-item>

        <el-form-item label="排序" prop="sort">
          <el-input-number v-model="form.sort" :min="0" :precision="0" />
          <div v-if="isEdit" class="form-tip">
            详情接口未回传排序值，提交时会按此处填写值覆盖（默认 0）。
          </div>
        </el-form-item>

        <el-form-item label="可售" prop="enabled">
          <el-switch v-model="form.enabled" />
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
          :disabled="submitting || !canSubmit"
          @click="handleSubmit"
        >
          {{ submitting ? '保存中…' : '确定' }}
        </button>
      </template>
    </el-dialog>
  </section>
</template>

<style scoped>
/* 卡片标题行：左标题 + 右主操作（沿用原型 .section__head 的基线对齐思路） */
.panel__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  margin-bottom: 14px;
}

.panel__head .h3 {
  margin: 0;
}

/* 非可编辑状态下的说明行 */
.panel__note {
  margin: 0 0 12px;
}

/* 表格下方的库存说明：位置在表格之后，故改用上边距 */
.inventory-note {
  margin: 12px 0 0;
}

/* 「库存提示」列表头：加 ⓘ 与帮助光标，提示"这不是真实库存" */
.col-head {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  cursor: help;
}

.col-head__mark {
  font-size: 11px;
  opacity: 0.7;
}

/* 操作列：三个文字按钮必须待在同一行，不因宽度不足换行（列宽见模板注释） */
:deep(.sku-action-cell) {
  white-space: nowrap;
}

/* 规格轴：一行一条轴，用原型的 .chips 形态（与只读区块一致） */
.spec-chips {
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
}

.spec-chips:last-child {
  margin-bottom: 0;
}

.spec-chips__label {
  flex: 0 0 auto;
}

/* 规格 chip 仅为展示，去掉 .chip 的指针与悬浮反馈，避免看起来可点 */
.spec-chips .chip {
  display: inline-flex;
  align-items: center;
  cursor: default;
}

.spec-chips .chip:hover {
  color: var(--ink);
  background: var(--primary-softer);
}

/* disabled 按钮不派发鼠标事件，包一层 span 让 tooltip 仍可触发 */
.action-item {
  display: inline-flex;
}

/* 表单字段补充说明 */
.form-tip {
  margin-top: 6px;
  font-size: var(--fs-small);
  line-height: 1.5;
  color: var(--muted);
}

/* 动态规格项内的说明文字 */
.spec-tip {
  margin-top: 4px;
}

.form-notice {
  margin-bottom: 12px;
}

/* 表格行内危险操作：文字按钮的红色态（与 BrandList / ProductDetail 一致） */
.btn--danger-text {
  color: var(--danger);
}

.btn--danger-text:hover {
  color: var(--danger);
  background: var(--danger-soft);
}
</style>
