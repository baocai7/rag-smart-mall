<script setup lang="ts">
import { ref, reactive, computed, watch, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { adminCategoryApi } from '@/api/admin-category'
import { resolveApiErrorMessage } from '@/api/error-messages'
import type {
  AdminCategoryResponse,
  CreateCategoryPayload,
  UpdateCategoryPayload,
} from '@/api/admin-category'
import CatalogTabs from './CatalogTabs.vue'

interface CategoryForm {
  code: string
  name: string
  parentId: string | null
  sort: number
}

/** 分类树节点：`category` 为原始 DTO，`children` 为按 sort 排好序的下级 */
interface CategoryTreeNode {
  category: AdminCategoryResponse
  children: CategoryTreeNode[]
}

/** 树形视图的一行（展开后的扁平序列，depth 从 0 开始） */
interface CategoryTreeRow {
  category: AdminCategoryResponse
  depth: number
  hasChildren: boolean
}

type CategoryViewMode = 'tree' | 'table'

const VIEW_MODE_STORAGE_KEY = 'catalog-category-view'

/** 视图模式：默认树形；切换后写入 localStorage，刷新可恢复 */
function readStoredViewMode(): CategoryViewMode {
  return localStorage.getItem(VIEW_MODE_STORAGE_KEY) === 'table' ? 'table' : 'tree'
}

const viewMode = ref<CategoryViewMode>(readStoredViewMode())
watch(viewMode, (mode) => {
  localStorage.setItem(VIEW_MODE_STORAGE_KEY, mode)
})

const loading = ref(false)
const submitting = ref(false)
const categories = ref<AdminCategoryResponse[]>([])

/** 树中被收起的节点 id（默认全部展开，新增子分类后能立刻看到） */
const collapsedIds = ref<Set<string>>(new Set())
/** 右栏详情当前选中的分类 id */
const selectedId = ref<string | null>(null)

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

/**
 * 仅在前端建树：接口返回的是扁平数组，这里按 `parentId` 关联；
 * 同一父级下按 `sort` 升序，`sort` 相同时按名称兜底，保证顺序稳定。
 */
const categoryTree = computed<CategoryTreeNode[]>(() => {
  const nodeMap = new Map<string, CategoryTreeNode>()
  for (const category of categories.value) {
    nodeMap.set(category.id, { category, children: [] })
  }

  const roots: CategoryTreeNode[] = []
  for (const category of categories.value) {
    const node = nodeMap.get(category.id)
    if (!node) continue
    // 后端省略 null 字段，parentId 可能是 undefined，统一归一为 null
    const parentId = category.parentId ?? null
    // 父级缺失 / 不存在 / 指向自身时按根节点处理，避免脏数据导致节点凭空消失
    const parent = parentId && parentId !== category.id ? nodeMap.get(parentId) : undefined
    if (parent) parent.children.push(node)
    else roots.push(node)
  }

  const sortNodes = (nodes: CategoryTreeNode[]): void => {
    nodes.sort(
      (a, b) =>
        a.category.sort - b.category.sort ||
        a.category.name.localeCompare(b.category.name),
    )
    for (const node of nodes) sortNodes(node.children)
  }
  sortNodes(roots)

  return roots
})

/** 展开后的可见行：收起节点的子树不进入序列 */
const treeRows = computed<CategoryTreeRow[]>(() => {
  const rows: CategoryTreeRow[] = []
  const walk = (nodes: CategoryTreeNode[], depth: number): void => {
    for (const node of nodes) {
      rows.push({
        category: node.category,
        depth,
        hasChildren: node.children.length > 0,
      })
      if (node.children.length > 0 && !collapsedIds.value.has(node.category.id)) {
        walk(node.children, depth + 1)
      }
    }
  }
  walk(categoryTree.value, 0)
  return rows
})

/** 右栏详情数据：始终从最新列表里取，保证启停 / 编辑后展示的是新 version */
const selectedCategory = computed<AdminCategoryResponse | null>(
  () => categories.value.find((item) => item.id === selectedId.value) ?? null,
)

/** 父级分类名；根分类无父级，右栏不展示该字段 */
const selectedParentName = computed<string | null>(() => {
  const parentId = selectedCategory.value?.parentId ?? null
  if (!parentId) return null
  return categories.value.find((item) => item.id === parentId)?.name ?? null
})

function selectCategory(id: string): void {
  selectedId.value = id
}

function toggleExpand(id: string): void {
  const next = new Set(collapsedIds.value)
  if (next.has(id)) next.delete(id)
  else next.add(id)
  collapsedIds.value = next
}

/** 右栏动作：复用表格视图那套编辑 / 启停 / 删除逻辑，只做空值收窄 */
function handleEditSelected(): void {
  if (selectedCategory.value) openEdit(selectedCategory.value)
}

function handleToggleSelected(): void {
  if (selectedCategory.value) void handleToggleStatus(selectedCategory.value)
}

function handleDeleteSelected(): void {
  if (selectedCategory.value) void handleDelete(selectedCategory.value)
}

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
    // 首次进入或选中的分类已被删除时，默认选中排序最靠前的根分类
    if (!categories.value.some((item) => item.id === selectedId.value)) {
      selectedId.value = categoryTree.value[0]?.category.id ?? null
    }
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
  <div class="admin-page">
    <div class="admin-top">
      <div>
        <h1 class="h1">商品分类</h1>
        <p class="caption">维护全站多级商品分类体系，支持启用 / 停用与层级排序。</p>
      </div>
      <div class="admin-top__actions">
        <div class="chips" role="group" aria-label="视图切换">
          <button
            type="button"
            class="chip"
            :class="{ active: viewMode === 'tree' }"
            :aria-pressed="viewMode === 'tree'"
            @click="viewMode = 'tree'"
          >
            树形
          </button>
          <button
            type="button"
            class="chip"
            :class="{ active: viewMode === 'table' }"
            :aria-pressed="viewMode === 'table'"
            @click="viewMode = 'table'"
          >
            表格
          </button>
        </div>
        <button type="button" class="btn btn--primary" @click="openCreate">＋ 新增分类</button>
      </div>
    </div>

    <CatalogTabs />

    <!-- 树形视图（新增）：左 300px 分类树 + 右分类详情 -->
    <div v-if="viewMode === 'tree'" class="tree-layout">
      <div v-loading="loading" class="card panel tree-panel">
        <h3 class="h3 tree-panel__title">分类树</h3>
        <div v-if="treeRows.length" class="tree-list">
          <button
            v-for="row in treeRows"
            :key="row.category.id"
            type="button"
            class="tree-node"
            :class="{ 'tree-node--active': row.category.id === selectedId }"
            :style="{ paddingLeft: `${10 + row.depth * 22}px` }"
            @click="selectCategory(row.category.id)"
          >
            <span
              v-if="row.hasChildren"
              class="tree-node__toggle"
              @click.stop="toggleExpand(row.category.id)"
            >{{ collapsedIds.has(row.category.id) ? '▸' : '▾' }}</span>
            <span v-else class="tree-node__toggle tree-node__toggle--empty" aria-hidden="true" />
            <span class="tree-node__name">{{ row.category.name }}</span>
            <span class="caption">（{{ row.category.productCount }} 商品）</span>
          </button>
        </div>
        <p v-else class="caption">暂无分类数据</p>
      </div>

      <div class="card panel detail-panel">
        <template v-if="selectedCategory">
          <div class="section__head detail-panel__head">
            <h3 class="h3">{{ selectedCategory.name }} · 分类详情</h3>
            <span
              class="tag"
              :class="selectedCategory.enabled ? 'tag--green' : 'tag--gray'"
            >{{ selectedCategory.enabled ? '启用中' : '已停用' }}</span>
          </div>

          <div class="detail-grid">
            <div class="field">
              <label>分类编码</label>
              <div class="detail-value">{{ selectedCategory.code }}</div>
            </div>
            <div class="field">
              <label>层级</label>
              <div class="detail-value">{{ selectedCategory.level }}</div>
            </div>
            <div class="field">
              <label>排序</label>
              <div class="detail-value">{{ selectedCategory.sort }}</div>
            </div>
            <div class="field">
              <label>商品数</label>
              <div class="detail-value">{{ selectedCategory.productCount }}</div>
            </div>
            <div v-if="selectedParentName" class="field">
              <label>父级分类</label>
              <div class="detail-value">{{ selectedParentName }}</div>
            </div>
            <div class="field">
              <label>版本</label>
              <div class="detail-value">{{ selectedCategory.version }}</div>
            </div>
          </div>

          <div class="notice notice--info detail-panel__notice">
            层级由父级自动推导（根分类为 1，最多 5 级）；新增分类默认为停用状态，删除前需先停用。
          </div>

          <div class="detail-panel__actions">
            <button type="button" class="btn btn--primary" @click="handleEditSelected">编辑</button>
            <button type="button" class="btn btn--ghost" @click="handleToggleSelected">
              {{ selectedCategory.enabled ? '停用' : '启用' }}
            </button>
            <!-- 与表格视图同规则：启用态分类不允许删除（ERR-007），置灰并提示先停用 -->
            <el-tooltip
              v-if="selectedCategory.enabled"
              content="请先停用该分类再删除"
              placement="top"
            >
              <span class="delete-btn-wrapper">
                <button type="button" class="btn btn--danger-ghost" disabled>删除</button>
              </span>
            </el-tooltip>
            <button v-else type="button" class="btn btn--danger-ghost" @click="handleDeleteSelected">删除</button>
          </div>
        </template>
        <el-empty v-else description="请选择左侧分类查看详情" />
      </div>
    </div>

    <!-- 表格视图：原有实现，未做改动 -->
    <div v-else class="card table-card">
      <el-table
        v-loading="loading"
        :data="categories"
        row-key="id"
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
            <button type="button" class="btn btn--text btn--sm" @click="openEdit(asCategory(row))">编辑</button>
            <button type="button" class="btn btn--text btn--sm" @click="handleToggleStatus(asCategory(row))">
              {{ row.enabled ? '停用' : '启用' }}
            </button>
            <!-- 实测业务规则：启用态分类不允许删除（ERR-007），故置灰并提示先停用 -->
            <el-tooltip
              v-if="row.enabled"
              content="请先停用该分类再删除"
              placement="top"
            >
              <span class="delete-btn-wrapper">
                <button type="button" class="btn btn--text btn--sm btn--danger-text" disabled>删除</button>
              </span>
            </el-tooltip>
            <button v-else type="button" class="btn btn--text btn--sm btn--danger-text" @click="handleDelete(asCategory(row))">
              删除
            </button>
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
        <button type="button" class="btn btn--ghost" :disabled="submitting" @click="dialogVisible = false">取消</button>
        <button type="button" class="btn btn--primary" :disabled="submitting" @click="handleSubmit">
          {{ submitting ? '保存中…' : '确定' }}
        </button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
/* ============================================================
   树形视图：左 300px 分类树 + 右分类详情（照 prototype 的
   .grid-2[grid-template-columns:300px 1fr] + .card.panel 两栏）
   ============================================================ */
.tree-layout {
  display: grid;
  grid-template-columns: 300px 1fr;
  gap: 22px;
  align-items: start;
}

@media (max-width: 1100px) {
  .tree-layout {
    grid-template-columns: minmax(0, 1fr);
  }
}

/* 原型的 .panel + .panel 会给右栏补 16px 上边距，栅格两栏里抹平以顶部对齐 */
.tree-layout > .panel + .panel {
  margin-top: 0;
}

.tree-panel__title {
  margin-bottom: 12px;
}

.tree-list {
  font-size: 14px;
  line-height: 2.1;
}

/* padding-left 由模板内联 style 按 depth 逐级 +22px 覆盖 */
.tree-node {
  display: flex;
  align-items: center;
  gap: 6px;
  width: 100%;
  min-height: 30px;
  padding: 0 8px;
  font: inherit;
  font-size: 14px;
  color: var(--ink);
  text-align: left;
  background: none;
  border: 0;
  border-radius: var(--r-md);
  cursor: pointer;
}

.tree-node:hover {
  background: var(--primary-softer);
}

/* 选中态：照原型用主色 + 加粗强调 */
.tree-node--active {
  color: var(--primary);
  font-weight: 700;
}

/* 展开 / 收起图标：原型里 ▾ / ▸ 与节点文字同色同字号 */
.tree-node__toggle {
  flex: 0 0 auto;
  width: 14px;
  line-height: 1;
  text-align: center;
}

/* 叶子节点占位，保证同级名称左边缘对齐 */
.tree-node__toggle--empty {
  visibility: hidden;
}

.tree-node__name {
  flex: 0 1 auto;
  min-width: 0;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.tree-node .caption {
  flex: 0 0 auto;
}

/* 右栏详情 */
.detail-panel__head {
  margin-bottom: 14px;
}

.detail-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 0 20px;
}

/* 只读展示：对齐原型 input 的高度，但不做成输入框，避免误以为可编辑 */
.detail-value {
  display: flex;
  align-items: center;
  min-height: 46px;
  color: var(--ink);
}

.detail-panel__notice {
  margin-bottom: 14px;
}

.detail-panel__actions {
  display: flex;
  gap: 10px;
}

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
