<script setup lang="ts">
/**
 * 品牌字典维护页：加载列表后进行新增、编辑、启停和确认删除。
 * 编辑与状态写入携带当前版本，最终校验和冲突处理由接口返回决定。
 */
import '@/styles/functional-pages.scss'
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { Icon } from '@iconify/vue'
import { adminBrandApi } from '@/api/admin-brand'
import { resolveApiErrorMessage } from '@/api/error-messages'
import type {
  AdminBrandResponse,
  CreateBrandPayload,
  UpdateBrandPayload,
} from '@/api/admin-brand'
import CatalogTabs from './CatalogTabs.vue'

interface BrandForm {
  code: string
  name: string
  description: string
  sort: number
}

const loading = ref(false)
const submitting = ref(false)
const brands = ref<AdminBrandResponse[]>([])

const dialogVisible = ref(false)
const isEdit = ref(false)
/** 编辑中的品牌 id / version（乐观锁） */
const editingId = ref<string | null>(null)
const editingVersion = ref(0)

const formRef = ref<FormInstance>()
const form = reactive<BrandForm>({
  code: '',
  name: '',
  description: '',
  sort: 0,
})

const rules: FormRules<BrandForm> = {
  code: [{ required: true, message: '请输入品牌编码', trigger: 'blur' }],
  name: [{ required: true, message: '请输入品牌名称', trigger: 'blur' }],
}

const dialogTitle = computed(() => (isEdit.value ? '编辑品牌' : '新增品牌'))

/** 统一的错误提示：经 `error-messages` 映射后端错误码为中文，未命中回退后端原文 */
function notifyError(error: unknown, fallback: string): void {
  ElMessage.error(resolveApiErrorMessage(error, fallback))
}

/**
 * el-table 插槽的 `row` 被 Element Plus 标注为宽泛的 `DefaultRow`，
 * 这里统一收窄回 `AdminBrandResponse`，避免模板里重复写类型断言。
 */
function asBrand(row: unknown): AdminBrandResponse {
  return row as AdminBrandResponse
}

function brandColor(name: string): string {
  const colors = [
    'linear-gradient(135deg, #3b82f6, #1d4ed8)',
    'linear-gradient(135deg, #10b981, #047857)',
    'linear-gradient(135deg, #8b5cf6, #6d28d9)',
    'linear-gradient(135deg, #f59e0b, #d97706)',
    'linear-gradient(135deg, #ec4899, #be185d)',
    'linear-gradient(135deg, #06b6d4, #0e7490)',
  ]
  let hash = 0
  for (let i = 0; i < name.length; i++) hash = (hash << 5) - hash + name.charCodeAt(i)
  return colors[Math.abs(hash) % colors.length]
}

/** 加载品牌列表；失败只提示，不抛给调用方，避免炸页面 */
async function loadBrands(): Promise<void> {
  loading.value = true
  try {
    brands.value = await adminBrandApi.listBrands()
  } catch (error) {
    console.error('[catalog] 加载品牌列表失败：', error)
    notifyError(error, '加载品牌列表失败')
  } finally {
    loading.value = false
  }
}

function openCreate(): void {
  isEdit.value = false
  editingId.value = null
  editingVersion.value = 0
  Object.assign(form, { code: '', name: '', description: '', sort: 0 })
  dialogVisible.value = true
}

function openEdit(row: AdminBrandResponse): void {
  isEdit.value = true
  editingId.value = row.id
  editingVersion.value = row.version
  Object.assign(form, {
    code: row.code,
    name: row.name,
    // 后端省略 null 字段，row.description 可能为 undefined，统一回填为 ''
    description: row.description ?? '',
    sort: row.sort,
  })
  dialogVisible.value = true
}

// 区分新增与编辑：编辑携带版本并可清空说明，成功后重新拉取列表。
async function handleSubmit(): Promise<void> {
  if (!formRef.value) return

  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  submitting.value = true
  try {
    const description = form.description.trim()
    if (isEdit.value) {
      if (!editingId.value) return
      // 后端编辑契约不含 code（编码不可修改），且必须带乐观锁 version；
      // description 传 null 表示清空，传字符串表示覆盖
      const payload: UpdateBrandPayload = {
        name: form.name,
        description: description ? description : null,
        sort: form.sort,
        version: editingVersion.value,
      }
      await adminBrandApi.updateBrand(editingId.value, payload)
      ElMessage.success('保存成功')
    } else {
      const payload: CreateBrandPayload = {
        code: form.code,
        name: form.name,
        sort: form.sort,
      }
      // 描述为空时不提交该字段，交给后端保持缺省
      if (description) payload.description = description
      await adminBrandApi.createBrand(payload)
      ElMessage.success('新增成功')
    }

    dialogVisible.value = false
    await loadBrands()
  } catch (error) {
    console.error('[catalog] 保存品牌失败：', error)
    notifyError(error, '保存失败')
  } finally {
    submitting.value = false
  }
}

/** 启用 / 停用：必须带上该行的 version */
async function handleToggleStatus(row: AdminBrandResponse): Promise<void> {
  const nextEnabled = !row.enabled
  try {
    await adminBrandApi.updateBrandStatus(row.id, {
      enabled: nextEnabled,
      version: row.version,
    })
    ElMessage.success(nextEnabled ? '已启用' : '已停用')
    await loadBrands()
  } catch (error) {
    console.error('[catalog] 更新品牌状态失败：', error)
    notifyError(error, '状态更新失败')
  }
}

/** 删除：二次确认 + 乐观锁 version */
async function handleDelete(row: AdminBrandResponse): Promise<void> {
  try {
    await ElMessageBox.confirm(
      `确定删除品牌「${row.name}」吗？该操作不可撤销。`,
      '删除确认',
      { confirmButtonText: '确定', cancelButtonText: '取消', type: 'warning' },
    )
  } catch {
    // 用户取消
    return
  }

  try {
    await adminBrandApi.deleteBrand(row.id, row.version)
    ElMessage.success('删除成功')
    await loadBrands()
  } catch (error) {
    console.error('[catalog] 删除品牌失败：', error)
    notifyError(error, '删除失败')
  }
}

onMounted(() => {
  void loadBrands()
})
</script>

<template>
  <div data-functional-page="BrandList" class="admin-page">
    <div class="admin-top">
      <div>
        <h1 class="h1">品牌管理</h1>
        <p class="caption">维护商品所属品牌库，管理品牌信息与关联状态。</p>
      </div>
      <div class="admin-top__actions">
        <button type="button" class="btn btn--primary" @click="openCreate">
          <Icon icon="mdi:plus" width="16" />
          <span>新增品牌</span>
        </button>
      </div>
    </div>

    <CatalogTabs />

    <div class="card table-card">
      <el-table
        v-loading="loading"
        :data="brands"
        row-key="id"
        style="width: 100%"
      >
        <el-table-column label="品牌名称" min-width="200" show-overflow-tooltip>
          <template #default="{ row }">
            <div class="brand-cell">
              <span
                class="brand-avatar"
                :style="{ background: brandColor(row.name) }"
              >
                {{ row.name.slice(0, 1).toUpperCase() }}
              </span>
              <div class="brand-info">
                <strong class="brand-name">{{ row.name }}</strong>
                <span class="brand-code">{{ row.code }}</span>
              </div>
            </div>
          </template>
        </el-table-column>

        <el-table-column prop="description" label="品牌描述" min-width="240" show-overflow-tooltip>
          <template #default="{ row }">
            <span class="text-muted">{{ row.description || '暂无描述' }}</span>
          </template>
        </el-table-column>

        <el-table-column prop="sort" label="排序" width="90" align="center" />
        <el-table-column prop="productCount" label="关联商品" width="110" align="center">
          <template #default="{ row }">
            <span class="count-badge">{{ row.productCount }} 件</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="110" align="center">
          <template #default="{ row }">
            <span class="tag" :class="row.enabled ? 'tag--green' : 'tag--gray'">
              {{ row.enabled ? '启用中' : '已停用' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column prop="version" label="版本" width="90" align="center">
          <template #default="{ row }">
            <span class="font-mono text-muted">v{{ row.version }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="220" fixed="right">
          <template #default="{ row }">
            <div class="table-actions">
              <button
                type="button"
                class="btn-action btn-action--primary"
                @click="openEdit(asBrand(row))"
              >
                <Icon icon="mdi:square-edit-outline" width="14" />
                <span>编辑</span>
              </button>
              <button
                type="button"
                class="btn-action btn-action--ghost"
                @click="handleToggleStatus(asBrand(row))"
              >
                <span>{{ row.enabled ? '停用' : '启用' }}</span>
              </button>
              <!-- 业务规则：启用态品牌不允许删除（ERR-007），故置灰并提示先停用 -->
              <el-tooltip
                v-if="row.enabled"
                content="请先停用该品牌再删除"
                placement="top"
              >
                <span class="disabled-action">
                  <button type="button" class="btn-action btn-action--ghost" disabled>
                    <span>删除</span>
                  </button>
                </span>
              </el-tooltip>
              <button
                v-else
                type="button"
                class="btn-action btn-action--danger"
                @click="handleDelete(asBrand(row))"
              >
                <span>删除</span>
              </button>
            </div>
          </template>
        </el-table-column>

        <template #empty>
          <el-empty description="暂无品牌数据" />
        </template>
      </el-table>
    </div>

    <el-dialog data-functional-overlay="BrandList"
      v-model="dialogVisible"
      :title="dialogTitle"
      width="520px"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="88px">
        <el-form-item label="品牌编码" prop="code">
          <el-input
            v-model="form.code"
            :disabled="isEdit"
            placeholder="如 NIKE_CN"
            maxlength="64"
          />
          <div v-if="!isEdit" class="form-tip">提交后自动转为大写</div>
        </el-form-item>
        <el-form-item label="品牌名称" prop="name">
          <el-input v-model="form.name" placeholder="请输入品牌名称" maxlength="128" />
        </el-form-item>
        <el-form-item label="描述" prop="description">
          <el-input
            v-model="form.description"
            type="textarea"
            :rows="3"
            placeholder="选填，最多 1000 字"
            maxlength="1000"
            show-word-limit
          />
        </el-form-item>
        <el-form-item label="排序" prop="sort">
          <el-input-number v-model="form.sort" :min="0" :max="9999" />
        </el-form-item>
      </el-form>

      <template #footer>
        <button type="button" class="btn btn--ghost" :disabled="submitting" @click="dialogVisible = false">取消</button>
        <button type="button" class="btn btn--primary" :disabled="submitting" @click="handleSubmit">
          {{ submitting ? '保存中…' : '确定' }}
        </button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.brand-cell {
  display: flex;
  align-items: center;
  gap: 12px;
}

.brand-avatar {
  flex: 0 0 34px;
  width: 34px;
  height: 34px;
  border-radius: 8px;
  color: var(--on-accent-ink);
  display: flex;
  align-items: center;
  justify-content: center;
  font-weight: 700;
  font-size: 14px;
  box-shadow: 0 2px 5px rgba(0, 0, 0, 0.12);
}

.brand-info {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.brand-name {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--ink);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.brand-code {
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 11px;
  color: var(--muted);
}

.count-badge {
  font-size: 11.5px;
  background: var(--bg);
  color: var(--ink);
  padding: 2px 7px;
  border-radius: 6px;
  font-weight: 500;
}

.font-mono {
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
}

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

.disabled-action {
  display: inline-flex;
}

/* 表单字段补充说明 */
.form-tip {
  margin-top: 6px;
  font-size: var(--fs-small);
  line-height: 1.4;
  color: var(--muted);
}
</style>
