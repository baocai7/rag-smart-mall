<script setup lang="ts">
import { ref, reactive, computed, onMounted } from 'vue'
import { adminAttributeApi } from '@/api/admin-attribute'
import type {
  AdminAttributeResponse,
  CategoryAttributeResponse,
  CreateAttributePayload,
  BindCategoryAttributePayload,
} from '@/api/admin-attribute'
import { adminCategoryApi } from '@/api/admin-category'
import type { AdminCategoryResponse } from '@/api/admin-category'
import { resolveApiErrorMessage } from '@/api/error-messages'
import { buildCategoryOptions } from '@/utils/category-options'
import { ElMessage } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import CatalogTabs from './CatalogTabs.vue'

/**
 * 属性管理。
 *
 * 后端已开放：全局属性字典 / 分类属性模板两个 GET，外加
 * **新增属性**（`POST /admin/attributes`）与**把属性绑定到分类**
 * （`POST /admin/categories/{categoryId}/attributes`）两个 POST。
 *
 * ⚠️ 后端**没有**编辑 / 删除属性，也**没有**解绑接口，故本页不提供对应操作。
 */

/**
 * `value_type` 的中文映射 —— 唯一口径。
 *
 * 后端建表 SQL 的 CHECK 约束只有这 4 个取值；未知值**原样回显**，便于联调排查。
 */
const VALUE_TYPE_LABELS: Readonly<Record<string, string>> = {
  TEXT: '文本',
  NUMBER: '数值',
  BOOLEAN: '布尔',
  OPTION: '枚举',
}

function valueTypeLabel(valueType: string): string {
  return VALUE_TYPE_LABELS[valueType] ?? valueType
}

/** 值类型下拉选项（顺序与后端 CHECK 约束一致） */
const VALUE_TYPE_OPTIONS: ReadonlyArray<{ value: string; label: string }> = Object.entries(
  VALUE_TYPE_LABELS,
).map(([value, label]) => ({ value, label }))

/** 后端对 `code` 的校验正则（`AttributeWriteService`） */
const CODE_PATTERN = /^[A-Z][A-Z0-9_]{0,63}$/

/** 选项长度上限（后端 `@Size(max = 64)`） */
const OPTION_MAX_LENGTH = 64

/**
 * 归一化 `optionJson`。
 *
 * ⚠️ 后端该字段带 `@JsonRawValue`，正常情况前端收到的**已是数组**，切勿 `JSON.parse`。
 * 这里仅做安全兜底：数组直接用；字符串容错尝试解析；其他一律忽略。
 */
function normalizeOptionJson(optionJson: unknown): string[] {
  const toStrings = (items: unknown[]): string[] =>
    items.map((item) => (typeof item === 'string' ? item : String(item)))

  if (Array.isArray(optionJson)) return toStrings(optionJson)

  if (typeof optionJson === 'string') {
    try {
      const parsed: unknown = JSON.parse(optionJson)
      return Array.isArray(parsed) ? toStrings(parsed) : []
    } catch {
      return []
    }
  }

  return []
}

/** 选项列取值：非 `OPTION` 类型不渲染选项 */
function optionsOf(row: AdminAttributeResponse): string[] {
  if (row.valueType !== 'OPTION') return []
  return normalizeOptionJson(row.optionJson)
}

/**
 * el-table 插槽的 `row` 被 Element Plus 标注为宽泛的 `DefaultRow`，
 * 这里统一收窄回具体响应类型，避免模板里重复写类型断言。
 */
function asAttribute(row: unknown): AdminAttributeResponse {
  return row as AdminAttributeResponse
}

/** 统一的错误提示：经 `error-messages` 映射后端错误码为中文，未命中回退后端原文 */
function notifyError(error: unknown, fallback: string): void {
  ElMessage.error(resolveApiErrorMessage(error, fallback))
}

// —— 区块一：全局属性字典 ——
const dictLoading = ref(false)
const attributes = ref<AdminAttributeResponse[]>([])

// —— 区块二：分类属性模板 ——
const categoryLoading = ref(false)
const categories = ref<AdminCategoryResponse[]>([])
const selectedCategoryId = ref<string | null>(null)

/** 分类下拉选项：按「父 → 子」重排并缩进（见 `utils/category-options.ts`） */
const categoryOptions = computed(() => buildCategoryOptions(categories.value))
const templateLoading = ref(false)
const categoryAttributes = ref<CategoryAttributeResponse[]>([])

/** 当前所选分类名（绑定对话框回显用，避免选错分类） */
const selectedCategoryName = computed<string>(() => {
  const id = selectedCategoryId.value
  if (!id) return ''
  return categories.value.find((item) => item.id === id)?.name ?? id
})

/** 当前分类模板里已绑定的属性 ID 集合，用于在绑定下拉里提前标记 / 禁用重复项 */
const boundAttributeIds = computed<Set<string>>(
  () => new Set(categoryAttributes.value.map((item) => item.attributeId)),
)

/** 绑定下拉的候选属性：标注是否已在本分类模板中 */
const bindableAttributes = computed(() =>
  attributes.value.map((item) => ({
    id: item.id,
    name: item.name,
    bound: boundAttributeIds.value.has(item.id),
  })),
)

/** 加载全局属性字典；失败只提示，不抛给调用方，避免炸页面 */
async function loadAttributes(): Promise<void> {
  dictLoading.value = true
  try {
    attributes.value = await adminAttributeApi.listAttributes()
  } catch (error) {
    console.error('[catalog] 加载属性字典失败：', error)
    notifyError(error, '加载属性字典失败')
  } finally {
    dictLoading.value = false
  }
}

/** 加载分类下拉选项 */
async function loadCategories(): Promise<void> {
  categoryLoading.value = true
  try {
    categories.value = await adminCategoryApi.listCategories()
  } catch (error) {
    console.error('[catalog] 加载分类列表失败：', error)
    notifyError(error, '加载分类列表失败')
  } finally {
    categoryLoading.value = false
  }
}

/** 加载所选分类的属性模板 */
async function loadCategoryAttributes(): Promise<void> {
  if (!selectedCategoryId.value) {
    categoryAttributes.value = []
    return
  }

  templateLoading.value = true
  try {
    categoryAttributes.value = await adminAttributeApi.listCategoryAttributes(
      selectedCategoryId.value,
    )
  } catch (error) {
    console.error('[catalog] 加载分类属性模板失败：', error)
    notifyError(error, '加载分类属性模板失败')
    categoryAttributes.value = []
  } finally {
    templateLoading.value = false
  }
}

/** 切换分类：清空旧数据后重新拉取，避免展示上一个分类的残留 */
function handleCategoryChange(): void {
  categoryAttributes.value = []
  void loadCategoryAttributes()
}

// —— 新增属性 ——

interface AttributeForm {
  code: string
  name: string
  valueType: string
  unit: string
  options: string[]
}

const attributeDialogVisible = ref(false)
const attributeSubmitting = ref(false)
const attributeFormRef = ref<FormInstance>()
const attributeForm = reactive<AttributeForm>({
  code: '',
  name: '',
  valueType: 'TEXT',
  unit: '',
  options: [],
})

/** 选项去空白：提交与校验统一走这里，保证「trim 后不重复」与后端口径一致 */
function normalizeOptions(options: string[]): string[] {
  return options.map((item) => item.trim()).filter((item) => item.length > 0)
}

/**
 * `options` 自定义校验（仅 `OPTION` 生效）：
 * 至少 1 项、每项 ≤ 64 字符、trim 后不重复 —— 与后端规则逐条对应。
 */
function validateOptions(
  _rule: unknown,
  _value: unknown,
  callback: (error?: string | Error) => void,
): void {
  if (attributeForm.valueType !== 'OPTION') {
    callback()
    return
  }

  const normalized = normalizeOptions(attributeForm.options)

  if (normalized.length === 0) {
    callback(new Error('枚举类型至少需要 1 个选项'))
    return
  }
  if (normalized.some((item) => item.length > OPTION_MAX_LENGTH)) {
    callback(new Error(`每个选项最多 ${OPTION_MAX_LENGTH} 个字符`))
    return
  }
  if (new Set(normalized).size !== normalized.length) {
    callback(new Error('选项不能重复（忽略首尾空白）'))
    return
  }

  callback()
}

/**
 * 编码校验：对**转大写后**的值做校验。
 *
 * 实测（2026-09-27 联调）：后端 `AttributeWriteService` 会**先 `toUpperCase` 再校验正则**，
 * 即传 `newlow` 会成功并落库为 `NEWLOW`。因此这里不能直接对原始输入套大写正则，
 * 否则会把小写输入误判为非法（与分类 / 品牌页「提交后自动转为大写」的口径也不一致）。
 */
function validateCode(
  _rule: unknown,
  value: string,
  callback: (error?: Error) => void,
): void {
  const trimmed = (value ?? '').trim()
  if (!trimmed) {
    callback()
    return
  }
  if (!CODE_PATTERN.test(trimmed.toUpperCase())) {
    callback(new Error('仅允许字母、数字、下划线，且必须以字母开头'))
    return
  }
  callback()
}

const attributeRules: FormRules<AttributeForm> = {
  code: [
    { required: true, message: '请输入属性编码', trigger: 'blur' },
    { validator: validateCode, trigger: 'blur' },
  ],
  name: [
    { required: true, message: '请输入属性名称', trigger: 'blur' },
    { max: 128, message: '名称最多 128 个字符', trigger: 'blur' },
  ],
  valueType: [{ required: true, message: '请选择值类型', trigger: 'change' }],
  unit: [{ max: 32, message: '单位最多 32 个字符', trigger: 'blur' }],
  options: [{ validator: validateOptions, trigger: 'change' }],
}

/** 值类型切换后重跑选项校验（`OPTION` 才有该字段） */
function handleValueTypeChange(): void {
  if (attributeForm.valueType !== 'OPTION') return
  const formRef = attributeFormRef.value
  if (formRef) {
    formRef.validateField('options').catch(() => {})
  }
}

function openCreateAttribute(): void {
  Object.assign(attributeForm, {
    code: '',
    name: '',
    valueType: 'TEXT',
    unit: '',
    options: [],
  })
  attributeDialogVisible.value = true
}

async function handleAttributeSubmit(): Promise<void> {
  if (!attributeFormRef.value) return

  const valid = await attributeFormRef.value.validate().catch(() => false)
  if (!valid) return

  attributeSubmitting.value = true
  try {
    const payload: CreateAttributePayload = {
      // 与分类 / 品牌一致：编码由后端规范化为大写，这里主动转一次，避免用户以为要手打大写
      code: attributeForm.code.trim().toUpperCase(),
      name: attributeForm.name.trim(),
      valueType: attributeForm.valueType,
    }
    const unit = attributeForm.unit.trim()
    // 单位为空时不提交该字段，交给后端保持缺省
    if (unit) payload.unit = unit
    // 仅 OPTION 提交 options：其它类型携带该字段会被后端拒绝
    if (attributeForm.valueType === 'OPTION') {
      payload.options = normalizeOptions(attributeForm.options)
    }

    await adminAttributeApi.createAttribute(payload)
    ElMessage.success('新增成功')
    attributeDialogVisible.value = false
    await loadAttributes()
  } catch (error) {
    console.error('[catalog] 新增属性失败：', error)
    notifyError(error, '新增失败')
  } finally {
    attributeSubmitting.value = false
  }
}

// —— 绑定属性到分类 ——

interface BindForm {
  attributeId: string
  required: boolean
  sku: boolean
  sortOrder: number
}

const bindDialogVisible = ref(false)
const bindSubmitting = ref(false)
const bindFormRef = ref<FormInstance>()
const bindForm = reactive<BindForm>({
  attributeId: '',
  required: false,
  sku: false,
  sortOrder: 1,
})

const bindRules: FormRules<BindForm> = {
  attributeId: [{ required: true, message: '请选择要绑定的属性', trigger: 'change' }],
  sortOrder: [
    { required: true, message: '请输入排序值', trigger: 'blur' },
    { type: 'number', min: 0, message: '排序值不能小于 0', trigger: 'blur' },
  ],
}

function openBind(): void {
  if (!selectedCategoryId.value) return
  Object.assign(bindForm, {
    attributeId: '',
    required: false,
    sku: false,
    // 默认排在现有模板末尾，省去手工数数
    sortOrder: categoryAttributes.value.length + 1,
  })
  bindDialogVisible.value = true
}

async function handleBindSubmit(): Promise<void> {
  if (!bindFormRef.value || !selectedCategoryId.value) return

  const valid = await bindFormRef.value.validate().catch(() => false)
  if (!valid) return

  bindSubmitting.value = true
  try {
    const payload: BindCategoryAttributePayload = {
      attributeId: bindForm.attributeId,
      required: bindForm.required,
      sku: bindForm.sku,
      sortOrder: bindForm.sortOrder,
    }
    await adminAttributeApi.bindCategoryAttribute(selectedCategoryId.value, payload)
    ElMessage.success('绑定成功')
    bindDialogVisible.value = false
    await loadCategoryAttributes()
  } catch (error) {
    console.error('[catalog] 绑定属性到分类失败：', error)
    notifyError(error, '绑定失败')
  } finally {
    bindSubmitting.value = false
  }
}

onMounted(() => {
  void loadAttributes()
  void loadCategories()
})
</script>

<template>
  <div class="admin-page">
    <div class="admin-top">
      <div>
        <span class="micro">商品与目录 · B02</span>
        <h1 class="h1">分类 / 品牌 / 属性</h1>
        <p class="caption">
          维护全局属性字典，并把属性绑定到分类；值类型决定商品侧的录入方式。
        </p>
      </div>
      <div class="admin-top__actions">
        <button type="button" class="btn btn--primary" @click="openCreateAttribute">
          ＋ 新增属性
        </button>
      </div>
    </div>

    <CatalogTabs />

    <div class="notice notice--info">
      <div class="notice__body">
        <div class="notice__title">已开放新增属性与绑定到分类</div>
        <div class="notice__desc">编辑 / 删除 / 解绑后端尚未提供，页面暂不提供对应操作。</div>
      </div>
    </div>

    <!-- 区块一：全局属性字典 -->
    <div class="card table-card">
      <div class="section__head section__head--card">
        <div>
          <h2 class="h2">属性字典</h2>
          <p class="caption">全平台共用的属性定义，供各分类的属性模板引用。</p>
        </div>
        <button type="button" class="btn btn--primary" @click="openCreateAttribute">
          ＋ 新增属性
        </button>
      </div>

      <el-table v-loading="dictLoading" :data="attributes" row-key="id" style="width: 100%">
        <el-table-column prop="code" label="属性编码" min-width="160" show-overflow-tooltip />
        <el-table-column prop="name" label="属性名称" min-width="150" show-overflow-tooltip />
        <el-table-column label="值类型" width="110" align="center">
          <template #default="{ row }">
            <el-tag type="info" effect="plain">{{ valueTypeLabel(row.valueType) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="单位" width="100" align="center">
          <template #default="{ row }">
            <span>{{ row.unit || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="选项" min-width="240">
          <template #default="{ row }">
            <template v-if="optionsOf(asAttribute(row)).length > 0">
              <el-tag
                v-for="option in optionsOf(asAttribute(row))"
                :key="option"
                class="option-tag"
                type="info"
                effect="plain"
              >
                {{ option }}
              </el-tag>
            </template>
            <span v-else>—</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="row.enabled ? 'success' : 'info'">
              {{ row.enabled ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>

        <template #empty>
          <el-empty description="暂无属性数据" />
        </template>
      </el-table>
    </div>

    <!-- 区块二：分类属性模板 -->
    <div class="card table-card">
      <div class="section__head section__head--card">
        <div>
          <h2 class="h2">分类属性模板</h2>
          <p class="caption">选择分类后查看该分类下挂载的属性，以及是否必填、是否影响 SKU。</p>
        </div>
        <div class="template-actions">
          <el-select
            v-model="selectedCategoryId"
            v-loading="categoryLoading"
            class="category-select"
            placeholder="请选择分类"
            clearable
            filterable
            @change="handleCategoryChange"
          >
            <el-option
              v-for="option in categoryOptions"
              :key="option.category.id"
              :label="option.label"
              :value="option.category.id"
            />
          </el-select>
          <button
            type="button"
            class="btn btn--primary"
            :disabled="!selectedCategoryId"
            @click="openBind"
          >
            ＋ 绑定属性
          </button>
        </div>
      </div>

      <el-table
        v-if="selectedCategoryId"
        v-loading="templateLoading"
        :data="categoryAttributes"
        row-key="attributeId"
        style="width: 100%"
      >
        <el-table-column prop="code" label="属性编码" min-width="160" show-overflow-tooltip />
        <el-table-column prop="name" label="名称" min-width="150" show-overflow-tooltip />
        <el-table-column label="值类型" width="110" align="center">
          <template #default="{ row }">
            <el-tag type="info" effect="plain">{{ valueTypeLabel(row.valueType) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="单位" width="100" align="center">
          <template #default="{ row }">
            <span>{{ row.unit || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="必填" width="90" align="center">
          <template #default="{ row }">
            <el-tag :type="row.required ? 'danger' : 'info'" effect="plain">
              {{ row.required ? '必填' : '非必填' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="影响 SKU" width="110" align="center">
          <template #default="{ row }">
            <el-tag :type="row.sku ? 'success' : 'info'" effect="plain">
              {{ row.sku ? '是' : '否' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="sortOrder" label="排序" width="90" align="center" />

        <template #empty>
          <el-empty description="该分类暂未配置属性模板" />
        </template>
      </el-table>

      <div v-else class="template-placeholder">
        <el-empty description="请选择分类以查看其属性模板" />
      </div>
    </div>

    <!-- 新增属性 -->
    <el-dialog v-model="attributeDialogVisible" title="新增属性" width="560px" destroy-on-close>
      <el-form
        ref="attributeFormRef"
        :model="attributeForm"
        :rules="attributeRules"
        label-width="88px"
      >
        <el-form-item label="属性编码" prop="code">
          <el-input v-model="attributeForm.code" placeholder="如 COLOR" maxlength="64" />
          <div class="form-tip">仅字母、数字、下划线，且以字母开头；提交后自动转为大写</div>
        </el-form-item>
        <el-form-item label="属性名称" prop="name">
          <el-input v-model="attributeForm.name" placeholder="请输入属性名称" maxlength="128" />
        </el-form-item>
        <el-form-item label="值类型" prop="valueType">
          <el-select
            v-model="attributeForm.valueType"
            style="width: 100%"
            @change="handleValueTypeChange"
          >
            <el-option
              v-for="item in VALUE_TYPE_OPTIONS"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="单位" prop="unit">
          <el-input
            v-model="attributeForm.unit"
            placeholder="选填，如 kg / cm"
            maxlength="32"
          />
        </el-form-item>
        <el-form-item
          v-if="attributeForm.valueType === 'OPTION'"
          label="选项"
          prop="options"
        >
          <el-select
            v-model="attributeForm.options"
            multiple
            filterable
            allow-create
            default-first-option
            :reserve-keyword="false"
            placeholder="输入后回车添加选项"
            style="width: 100%"
          >
            <el-option
              v-for="option in attributeForm.options"
              :key="option"
              :label="option"
              :value="option"
            />
          </el-select>
          <div class="form-tip">至少 1 项，每项最多 64 字符，不可重复（忽略首尾空白）</div>
        </el-form-item>
      </el-form>

      <template #footer>
        <button
          type="button"
          class="btn btn--ghost"
          :disabled="attributeSubmitting"
          @click="attributeDialogVisible = false"
        >
          取消
        </button>
        <button
          type="button"
          class="btn btn--primary"
          :disabled="attributeSubmitting"
          @click="handleAttributeSubmit"
        >
          {{ attributeSubmitting ? '提交中…' : '确定' }}
        </button>
      </template>
    </el-dialog>

    <!-- 绑定属性到分类 -->
    <el-dialog v-model="bindDialogVisible" title="绑定属性" width="520px" destroy-on-close>
      <div class="form-tip bind-target">将绑定到分类：{{ selectedCategoryName }}</div>
      <el-form ref="bindFormRef" :model="bindForm" :rules="bindRules" label-width="88px">
        <el-form-item label="属性" prop="attributeId">
          <el-select
            v-model="bindForm.attributeId"
            filterable
            placeholder="请选择要绑定的属性"
            style="width: 100%"
          >
            <el-option
              v-for="item in bindableAttributes"
              :key="item.id"
              :label="item.bound ? `${item.name}（已绑定）` : item.name"
              :value="item.id"
              :disabled="item.bound"
            />
          </el-select>
          <div class="form-tip">已在本分类模板中的属性会标注「已绑定」且不可重复选择</div>
        </el-form-item>
        <el-form-item label="是否必填" prop="required">
          <el-switch v-model="bindForm.required" />
        </el-form-item>
        <el-form-item label="影响 SKU" prop="sku">
          <el-switch v-model="bindForm.sku" />
        </el-form-item>
        <el-form-item label="排序" prop="sortOrder">
          <el-input-number v-model="bindForm.sortOrder" :min="0" :max="9999" />
        </el-form-item>
      </el-form>

      <template #footer>
        <button
          type="button"
          class="btn btn--ghost"
          :disabled="bindSubmitting"
          @click="bindDialogVisible = false"
        >
          取消
        </button>
        <button
          type="button"
          class="btn btn--primary"
          :disabled="bindSubmitting"
          @click="handleBindSubmit"
        >
          {{ bindSubmitting ? '提交中…' : '确定' }}
        </button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
/* 卡片内的区块标题：抵消 .section__head 默认的下边距，改由表格自带间距承接 */
.section__head--card {
  margin-bottom: 0;
  padding: 20px 20px 16px;
}

/* 区块二右侧操作区：分类下拉 + 绑定按钮 */
.template-actions {
  display: flex;
  flex: 0 0 auto;
  align-items: center;
  gap: 10px;
}

.category-select {
  flex: 0 0 auto;
  width: 220px;
}

/* 表单字段补充说明（如编码规则、选项约束） */
.form-tip {
  margin-top: 6px;
  font-size: var(--fs-small);
  line-height: 1.4;
  color: var(--muted);
}

/* 绑定对话框顶部的目标分类回显 */
.bind-target {
  margin-bottom: 12px;
}

/* 选项标签之间留出间距 */
.option-tag {
  margin: 2px 6px 2px 0;
}

.template-placeholder {
  padding: 24px 0 32px;
}
</style>
