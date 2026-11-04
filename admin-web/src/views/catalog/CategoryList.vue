<script setup lang="ts">
import '@/styles/functional-pages.scss'
import { ref, reactive, computed, watch, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { Icon } from '@iconify/vue'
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

function expandAll(): void {
  collapsedIds.value = new Set()
}

function collapseAll(): void {
  collapsedIds.value = new Set(categories.value.map((c) => c.id))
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
  <div data-functional-page="CategoryList" class="admin-page">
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
            <Icon icon="mdi:file-tree" width="14" />
            <span>树形</span>
          </button>
          <button
            type="button"
            class="chip"
            :class="{ active: viewMode === 'table' }"
            :aria-pressed="viewMode === 'table'"
            @click="viewMode = 'table'"
          >
            <Icon icon="mdi:table-large" width="14" />
            <span>表格</span>
          </button>
        </div>
        <button type="button" class="btn btn--primary" @click="openCreate">
          <Icon icon="mdi:plus" width="16" />
          <span>新增分类</span>
        </button>
      </div>
    </div>

    <CatalogTabs />

    <!-- 树形视图：左 320px 分类树 + 右分类详情 -->
    <div v-if="viewMode === 'tree'" class="tree-layout">
      <div v-loading="loading" class="card panel tree-panel">
        <div class="tree-panel__header">
          <h3 class="h3 tree-panel__title">分类层级</h3>
          <div class="tree-quick-actions">
            <button
              type="button"
              class="btn-tree-tool"
              title="全部展开"
              @click="expandAll"
            >
              <Icon icon="mdi:arrow-expand-vertical" width="15" />
            </button>
            <button
              type="button"
              class="btn-tree-tool"
              title="全部收起"
              @click="collapseAll"
            >
              <Icon icon="mdi:arrow-collapse-vertical" width="15" />
            </button>
          </div>
        </div>

        <div v-if="treeRows.length" class="tree-list">
          <button
            v-for="row in treeRows"
            :key="row.category.id"
            type="button"
            class="tree-node"
            :class="{ 'tree-node--active': row.category.id === selectedId }"
            :style="{ paddingLeft: `${8 + row.depth * 18}px` }"
            @click="selectCategory(row.category.id)"
          >
            <span
              v-if="row.hasChildren"
              class="tree-node__toggle"
              @click.stop="toggleExpand(row.category.id)"
            >
              <Icon
                :icon="collapsedIds.has(row.category.id) ? 'mdi:chevron-right' : 'mdi:chevron-down'"
                width="14"
              />
            </span>
            <span v-else class="tree-node__toggle tree-node__toggle--empty" aria-hidden="true" />

            <Icon
              :icon="
                row.hasChildren
                  ? (collapsedIds.has(row.category.id) ? 'mdi:folder-outline' : 'mdi:folder-open-outline')
                  : 'mdi:tag-outline'
              "
              class="tree-node__icon"
              width="16"
            />

            <span class="tree-node__name">{{ row.category.name }}</span>
            <span class="count-badge" title="该分类下商品数量">{{ row.category.productCount }}</span>
          </button>
        </div>
        <div v-else class="empty-state">
          <p class="caption">暂无分类数据</p>
        </div>
      </div>

      <div class="card panel detail-panel">
        <template v-if="selectedCategory">
          <div class="section__head detail-panel__head">
            <div>
              <h3 class="h3 detail-title">{{ selectedCategory.name }}</h3>
              <p class="caption">分类 ID: {{ selectedCategory.id }}</p>
            </div>
            <span
              class="tag"
              :class="selectedCategory.enabled ? 'tag--green' : 'tag--gray'"
            >
              {{ selectedCategory.enabled ? '启用中' : '已停用' }}
            </span>
          </div>

          <div class="detail-grid">
            <div class="prop-card">
              <span class="prop-label">分类编码</span>
              <span class="prop-value font-mono">{{ selectedCategory.code }}</span>
            </div>
            <div class="prop-card">
              <span class="prop-label">层级深度</span>
              <span class="prop-value">
                <span class="level-badge">L{{ selectedCategory.level }} 级</span>
              </span>
            </div>
            <div class="prop-card">
              <span class="prop-label">排序权重</span>
              <span class="prop-value">{{ selectedCategory.sort }}</span>
            </div>
            <div class="prop-card">
              <span class="prop-label">挂载商品数</span>
              <span class="prop-value">{{ selectedCategory.productCount }} 件</span>
            </div>
            <div v-if="selectedParentName" class="prop-card">
              <span class="prop-label">上级所属分类</span>
              <span class="prop-value">{{ selectedParentName }}</span>
            </div>
            <div class="prop-card">
              <span class="prop-label">乐观锁版本</span>
              <span class="prop-value font-mono">v{{ selectedCategory.version }}</span>
            </div>
          </div>

          <div class="notice notice--info detail-panel__notice">
            <Icon icon="mdi:information-outline" class="notice-icon" width="16" />
            <span>层级由父级自动推导（根分类为 1，最多 5 级）；新增分类默认为停用状态，删除前需先停用。</span>
          </div>

          <div class="detail-panel__actions">
            <button type="button" class="btn btn--primary" @click="handleEditSelected">
              <Icon icon="mdi:square-edit-outline" width="15" />
              <span>编辑分类</span>
            </button>
            <button type="button" class="btn btn--ghost" @click="handleToggleSelected">
              <Icon icon="mdi:power" width="15" />
              <span>{{ selectedCategory.enabled ? '停用分类' : '启用分类' }}</span>
            </button>
            <!-- 与表格视图同规则：启用态分类不允许删除（ERR-007），置灰并提示先停用 -->
            <el-tooltip
              v-if="selectedCategory.enabled"
              content="请先停用该分类再删除"
              placement="top"
            >
              <span class="delete-btn-wrapper">
                <button type="button" class="btn btn--danger-ghost" disabled>
                  <Icon icon="mdi:trash-can-outline" width="15" />
                  <span>删除</span>
                </button>
              </span>
            </el-tooltip>
            <button
              v-else
              type="button"
              class="btn btn--danger-ghost"
              @click="handleDeleteSelected"
            >
              <Icon icon="mdi:trash-can-outline" width="15" />
              <span>删除</span>
            </button>
          </div>
        </template>
        <el-empty v-else description="请选择左侧分类查看详情" />
      </div>
    </div>

    <!-- 表格视图 -->
    <div v-else class="card table-card">
      <el-table
        v-loading="loading"
        :data="categories"
        row-key="id"
        style="width: 100%"
      >
        <el-table-column prop="name" label="分类名称" min-width="180" show-overflow-tooltip>
          <template #default="{ row }">
            <div class="category-name-cell">
              <Icon icon="mdi:folder-outline" width="16" class="folder-icon" />
              <strong>{{ row.name }}</strong>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="code" label="编码" min-width="150" show-overflow-tooltip>
          <template #default="{ row }">
            <span class="font-mono text-muted">{{ row.code }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="level" label="层级" width="90" align="center">
          <template #default="{ row }">
            <span class="level-badge">L{{ row.level }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="sort" label="排序" width="90" align="center" />
        <el-table-column prop="productCount" label="商品数" width="100" align="center">
          <template #default="{ row }">
            <span>{{ row.productCount }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="110" align="center">
          <template #default="{ row }">
            <span class="tag" :class="row.enabled ? 'tag--green' : 'tag--gray'">
              {{ row.enabled ? '启用中' : '已停用' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="220" fixed="right">
          <template #default="{ row }">
            <div class="table-actions">
              <button
                type="button"
                class="btn-action btn-action--primary"
                @click="openEdit(asCategory(row))"
              >
                <Icon icon="mdi:square-edit-outline" width="14" />
                <span>编辑</span>
              </button>
              <button
                type="button"
                class="btn-action btn-action--ghost"
                @click="handleToggleStatus(asCategory(row))"
              >
                <span>{{ row.enabled ? '停用' : '启用' }}</span>
              </button>
              <!-- 业务规则：启用态分类不允许删除（ERR-007），故置灰并提示先停用 -->
              <el-tooltip
                v-if="row.enabled"
                content="请先停用该分类再删除"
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
                @click="handleDelete(asCategory(row))"
              >
                <span>删除</span>
              </button>
            </div>
          </template>
        </el-table-column>

        <template #empty>
          <el-empty description="暂无分类数据" />
        </template>
      </el-table>
    </div>

    <el-dialog data-functional-overlay="CategoryList"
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
   树形视图：左 320px 分类树 + 右分类详情
   ============================================================ */
.tree-layout {
  display: grid;
  grid-template-columns: 320px 1fr;
  gap: 20px;
  align-items: start;
}

@media (max-width: 1100px) {
  .tree-layout {
    grid-template-columns: minmax(0, 1fr);
  }
}

.tree-panel__header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
  padding-bottom: 10px;
  border-bottom: 1px solid var(--line);
}

.tree-panel__title {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
}

.tree-quick-actions {
  display: flex;
  align-items: center;
  gap: 4px;
}

.btn-tree-tool {
  width: 26px;
  height: 26px;
  border-radius: 6px;
  border: 1px solid var(--line);
  background: var(--surface);
  color: var(--muted);
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  transition: all 0.15s ease;
}

.btn-tree-tool:hover {
  color: var(--ink);
  border-color: var(--line);
  background: var(--bg);
}

.tree-list {
  display: flex;
  flex-direction: column;
  gap: 2px;
  max-height: calc(100vh - 280px);
  overflow-y: auto;
  padding-right: 4px;
}

.tree-node {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  min-height: 34px;
  padding: 4px 8px;
  font-size: 13.5px;
  color: var(--ink);
  text-align: left;
  background: transparent;
  border: 0;
  border-radius: 6px;
  cursor: pointer;
  border-left: 2px solid transparent;
  transition: all 0.15s ease;
}

.tree-node:hover {
  background: var(--bg);
  color: var(--cta);
}

.tree-node--active {
  background: rgba(0, 113, 227, 0.08) !important;
  color: var(--cta) !important;
  font-weight: 600;
  border-left-color: var(--cta) !important;
}

.tree-node__toggle {
  flex: 0 0 auto;
  width: 16px;
  height: 16px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--muted);
}

.tree-node__toggle--empty {
  visibility: hidden;
}

.tree-node__icon {
  flex: 0 0 auto;
  color: var(--ink-2);
  transition: color 0.15s ease;
}

.tree-node--active .tree-node__icon {
  color: var(--cta);
}

.tree-node__name {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.count-badge {
  flex: 0 0 auto;
  font-size: 11px;
  background: var(--bg);
  color: var(--ink-2);
  padding: 1px 6px;
  border-radius: 10px;
  font-weight: 500;
  font-family: ui-monospace, monospace;
}

.tree-node--active .count-badge {
  background: var(--surface);
  color: var(--cta);
}

/* 右栏详情 */
.detail-panel__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  margin-bottom: 20px;
  padding-bottom: 14px;
  border-bottom: 1px solid var(--line);
}

.detail-title {
  margin: 0 0 4px 0;
  font-size: 18px;
  font-weight: 700;
  color: var(--ink);
}

.detail-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(200px, 1fr));
  gap: 12px;
  margin-bottom: 18px;
}

.prop-card {
  padding: 12px 14px;
  background: var(--bg);
  border: 1px solid var(--line);
  border-radius: 8px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.prop-label {
  font-size: 11.5px;
  color: var(--muted);
  font-weight: 500;
}

.prop-value {
  font-size: 13.5px;
  color: var(--ink);
  font-weight: 600;
}

.font-mono {
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
}

.level-badge {
  display: inline-flex;
  align-items: center;
  font-size: 11px;
  background: rgba(0, 113, 227, 0.08);
  color: var(--cta);
  padding: 1px 6px;
  border-radius: 4px;
  font-weight: 600;
}

.detail-panel__notice {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 14px;
  border-radius: 8px;
  background: var(--bg);
  border: 1px solid #bfdbfe;
  color: #1e40af;
  font-size: 12.5px;
  margin-bottom: 20px;
}

.notice-icon {
  flex-shrink: 0;
  color: #3b82f6;
}

.detail-panel__actions {
  display: flex;
  align-items: center;
  gap: 10px;
}

/* 表格视图 */
.category-name-cell {
  display: flex;
  align-items: center;
  gap: 8px;
}

.folder-icon {
  color: #3b82f6;
  flex-shrink: 0;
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

.delete-btn-wrapper {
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
