<script setup lang="ts">
import { ref, reactive, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { adminCategoryApi } from '@/api/admin-category'
import { resolveApiErrorMessage } from '@/api/error-messages'
import type {
  AdminCategoryResponse,
  CreateCategoryPayload,
  UpdateCategoryPayload,
} from '@/api/admin-category'

interface CategoryForm {
  code: string
  name: string
  parentId: string | null
  sort: number
}

const loading = ref(false)
const submitting = ref(false)
const categories = ref<AdminCategoryResponse[]>([])

const dialogVisible = ref(false)
const isEdit = ref(false)
/** 编辑中的分类 id / version（乐观锁） */
const editingId = ref<string | null>(null)
const editingVersion = ref(0)

const formRef = ref<FormInstance>()
const form = reactive<CategoryForm>({
  code: '',
  name: '',
  parentId: null,
  sort: 0,
})

const rules: FormRules<CategoryForm> = {
  code: [{ required: true, message: '请输入分类编码', trigger: 'blur' }],
  name: [{ required: true, message: '请输入分类名称', trigger: 'blur' }],
}

const dialogTitle = computed(() => (isEdit.value ? '编辑分类' : '新增分类'))

/** 父级候选：后端返回的是扁平数组，编辑时排除自身，避免把分类挂到自身之下 */
const parentOptions = computed(() =>
  categories.value.filter((item) => item.id !== editingId.value),
)

/** 统一的错误提示：经 `error-messages` 映射后端错误码为中文，未命中回退后端原文 */
function notifyError(error: unknown, fallback: string): void {
  ElMessage.error(resolveApiErrorMessage(error, fallback))
}

/**
 * el-table 插槽的 `row` 被 Element Plus 标注为宽泛的 `DefaultRow`，
 * 这里统一收窄回 `AdminCategoryResponse`，避免模板里重复写类型断言。
 */
function asCategory(row: unknown): AdminCategoryResponse {
  return row as AdminCategoryResponse
}

/** 加载分类列表；失败只提示，不抛给调用方，避免炸页面 */
async function loadCategories(): Promise<void> {
  loading.value = true
  try {
    categories.value = await adminCategoryApi.listCategories()
  } catch (error) {
    console.error('[catalog] 加载分类列表失败：', error)
    notifyError(error, '加载分类列表失败')
  } finally {
    loading.value = false
  }
}

function openCreate(): void {
  isEdit.value = false
  editingId.value = null
  editingVersion.value = 0
  Object.assign(form, { code: '', name: '', parentId: null, sort: 0 })
  dialogVisible.value = true
}

function openEdit(row: AdminCategoryResponse): void {
  isEdit.value = true
  editingId.value = row.id
  editingVersion.value = row.version
  Object.assign(form, {
    code: row.code,
    name: row.name,
    // 后端省略 null 字段，row.parentId 可能为 undefined，统一回填为 null
    parentId: row.parentId ?? null,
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
    if (isEdit.value) {
      if (!editingId.value) return
      // 后端编辑契约不含 code（编码不可修改），且必须带乐观锁 version
      const payload: UpdateCategoryPayload = {
        name: form.name,
        parentId: form.parentId || null,
        sort: form.sort,
        version: editingVersion.value,
      }
      await adminCategoryApi.updateCategory(editingId.value, payload)
      ElMessage.success('保存成功')
    } else {
      const payload: CreateCategoryPayload = {
        code: form.code,
        name: form.name,
        sort: form.sort,
      }
      if (form.parentId) payload.parentId = form.parentId
      await adminCategoryApi.createCategory(payload)
      ElMessage.success('新增成功')
    }

    dialogVisible.value = false
    await loadCategories()
  } catch (error) {
    console.error('[catalog] 保存分类失败：', error)
    notifyError(error, '保存失败')
  } finally {
    submitting.value = false
  }
}

/** 启用 / 停用：必须带上该行的 version */
async function handleToggleStatus(row: AdminCategoryResponse): Promise<void> {
  const nextEnabled = !row.enabled
  try {
    await adminCategoryApi.updateCategoryStatus(row.id, {
      enabled: nextEnabled,
      version: row.version,
    })
    ElMessage.success(nextEnabled ? '已启用' : '已停用')
    await loadCategories()
  } catch (error) {
    console.error('[catalog] 更新分类状态失败：', error)
    notifyError(error, '状态更新失败')
  }
}

/** 删除：二次确认 + 乐观锁 version */
async function handleDelete(row: AdminCategoryResponse): Promise<void> {
  try {
    await ElMessageBox.confirm(
      `确定删除分类「${row.name}」吗？该操作不可撤销。`,
      '删除确认',
      { confirmButtonText: '确定', cancelButtonText: '取消', type: 'warning' },
    )
  } catch {
    // 用户取消
    return
  }

  try {
    await adminCategoryApi.deleteCategory(row.id, row.version)
    ElMessage.success('删除成功')
    await loadCategories()
  } catch (error) {
    console.error('[catalog] 删除分类失败：', error)
    notifyError(error, '删除失败')
  }
}

onMounted(() => {
  void loadCategories()
})
</script>

<template>
  <div class="category-page">
    <div class="page-card">
      <div class="page-header">
        <div class="page-header-text">
          <h2 class="page-title">分类管理</h2>
          <p class="page-desc">维护商品分类，支持启用 / 停用，写操作均带乐观锁版本校验。</p>
        </div>
        <el-button type="primary" @click="openCreate">新增分类</el-button>
      </div>

      <el-table
        v-loading="loading"
        :data="categories"
        row-key="id"
        border
        stripe
        style="width: 100%"
      >
        <el-table-column prop="name" label="分类名称" min-width="180" show-overflow-tooltip />
        <el-table-column prop="code" label="编码" min-width="150" show-overflow-tooltip />
        <el-table-column prop="level" label="层级" width="90" align="center" />
        <el-table-column prop="sort" label="排序" width="90" align="center" />
        <el-table-column prop="productCount" label="商品数" width="100" align="center" />
        <el-table-column label="状态" width="100" align="center">
          <template #default="{ row }">
            <el-tag :type="row.enabled ? 'success' : 'info'">
              {{ row.enabled ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="210" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(asCategory(row))">编辑</el-button>
            <el-button link type="primary" @click="handleToggleStatus(asCategory(row))">
              {{ row.enabled ? '停用' : '启用' }}
            </el-button>
            <!-- 实测业务规则：启用态分类不允许删除（ERR-007），故置灰并提示先停用 -->
            <el-tooltip
              v-if="row.enabled"
              content="请先停用该分类再删除"
              placement="top"
            >
              <span class="delete-btn-wrapper">
                <el-button link type="danger" disabled>删除</el-button>
              </span>
            </el-tooltip>
            <el-button v-else link type="danger" @click="handleDelete(asCategory(row))">
              删除
            </el-button>
          </template>
        </el-table-column>

        <template #empty>
          <el-empty description="暂无分类数据" />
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
        <el-form-item label="分类编码" prop="code">
          <el-input
            v-model="form.code"
            :disabled="isEdit"
            placeholder="如 FRESH-FRUIT"
            maxlength="64"
          />
          <div v-if="!isEdit" class="form-tip">提交后自动转为大写</div>
        </el-form-item>
        <el-form-item label="分类名称" prop="name">
          <el-input v-model="form.name" placeholder="请输入分类名称" maxlength="64" />
        </el-form-item>
        <el-form-item label="父级分类" prop="parentId">
          <el-select
            v-model="form.parentId"
            placeholder="不选则为顶级分类"
            clearable
            style="width: 100%"
          >
            <el-option
              v-for="item in parentOptions"
              :key="item.id"
              :label="item.name"
              :value="item.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="排序" prop="sort">
          <el-input-number v-model="form.sort" :min="0" :max="9999" />
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="handleSubmit">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.category-page {
  padding: 16px;
}

.page-card {
  background: var(--el-bg-color, #fff);
  border-radius: 6px;
  padding: 16px 20px 20px;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.06);
}

.page-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 16px;
}

.page-title {
  margin: 0;
  font-size: 18px;
  font-weight: 600;
  color: var(--el-text-color-primary, #303133);
}

.page-desc {
  margin: 4px 0 0;
  font-size: 13px;
  color: var(--el-text-color-secondary, #909399);
}

/* 表单字段补充说明（如编码转大写） */
.form-tip {
  margin-top: 4px;
  font-size: 12px;
  line-height: 1.4;
  color: var(--el-text-color-secondary, #909399);
}

/* disabled 按钮不派发鼠标事件，包一层 span 让 tooltip 仍可触发 */
.delete-btn-wrapper {
  display: inline-flex;
}
</style>
