<script setup lang="ts">
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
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
  <div class="admin-page">
    <div class="admin-top">
      <div>
        <span class="micro">商品与目录 · B02</span>
        <h1 class="h1">分类 / 品牌 / 属性</h1>
        <p class="caption">维护品牌信息，支持启用 / 停用与删除，写操作均带乐观锁版本校验。</p>
      </div>
      <div class="admin-top__actions">
        <button type="button" class="btn btn--primary" @click="openCreate">＋ 新增品牌</button>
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
        <el-table-column prop="code" label="编码" min-width="150" show-overflow-tooltip />
        <el-table-column prop="name" label="品牌名称" min-width="160" show-overflow-tooltip />
        <el-table-column prop="description" label="描述" min-width="220" show-overflow-tooltip>
          <template #default="{ row }">
            <span>{{ row.description || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="sort" label="排序" width="90" align="center" />
        <el-table-column prop="productCount" label="商品数" width="100" align="center" />
        <el-table-column label="状态" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="row.enabled ? 'success' : 'info'">
              {{ row.enabled ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="version" label="版本" width="90" align="center" />
        <el-table-column label="操作" width="210" fixed="right">
          <template #default="{ row }">
            <button type="button" class="btn btn--text btn--sm" @click="openEdit(asBrand(row))">编辑</button>
            <button type="button" class="btn btn--text btn--sm" @click="handleToggleStatus(asBrand(row))">
              {{ row.enabled ? '停用' : '启用' }}
            </button>
            <!-- 业务规则：启用态品牌不允许删除（ERR-007），故置灰并提示先停用 -->
            <el-tooltip
              v-if="row.enabled"
              content="请先停用该品牌再删除"
              placement="top"
            >
              <span class="delete-btn-wrapper">
                <button type="button" class="btn btn--text btn--sm btn--danger-text" disabled>删除</button>
              </span>
            </el-tooltip>
            <button v-else type="button" class="btn btn--text btn--sm btn--danger-text" @click="handleDelete(asBrand(row))">
              删除
            </button>
          </template>
        </el-table-column>

        <template #empty>
          <el-empty description="暂无品牌数据" />
        </template>
      </el-table>
    </div>

    <el-dialog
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
/* 表单字段补充说明（如编码转大写） */
.form-tip {
  margin-top: 6px;
  font-size: var(--fs-small);
  line-height: 1.4;
  color: var(--muted);
}

/* disabled 按钮不派发鼠标事件，包一层 span 让 tooltip 仍可触发 */
.delete-btn-wrapper {
  display: inline-flex;
}

/* 表格行内危险操作：文字按钮的红色态 */
.btn--danger-text {
  color: var(--danger);
}

.btn--danger-text:hover {
  color: var(--danger);
  background: var(--danger-soft);
}
</style>
