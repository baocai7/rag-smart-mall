<script setup lang="ts">
/** 分类与品牌演示管理，api/admin-catalog 当前使用本地存储；抽屉共用表单，类别决定提交的字段。 */
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import AdminPageHeader from '@/components/admin/AdminPageHeader.vue'
import PageLoading from '@/components/common/PageLoading.vue'
import {
  listBrands,
  listCategories,
  saveBrand,
  saveCategory,
  setCategoryEnabled,
  toggleBrand,
} from '@/api/admin-catalog'
import type { AdminBrand, AdminCategory } from '@/types/admin-catalog'

const loading = ref(true)
const tab = ref('categories')
const categories = ref<AdminCategory[]>([])
const brands = ref<AdminBrand[]>([])

const drawerOpen = ref(false)
const drawerMode = ref<'category' | 'brand'>('category')
const saving = ref(false)
const form = reactive({
  id: '',
  name: '',
  parentId: '' as string | undefined,
  sort: 1,
  enabled: true,
})

/** 按 parentId 递归组装分类树，假定分类关系没有环；不在此处修复数据结构。 */
const treeData = computed(() => {
  const roots = categories.value.filter((c) => !c.parentId)
  const mapChildren = (parentId: string): Array<AdminCategory & { children?: AdminCategory[] }> =>
    categories.value
      .filter((c) => c.parentId === parentId)
      .map((c) => ({ ...c, children: mapChildren(c.id) }))
  return roots.map((c) => ({ ...c, children: mapChildren(c.id) }))
})

const parentOptions = computed(() =>
  categories.value.filter((c) => !c.parentId || c.id !== form.id),
)

/** 并发读取分类与品牌，任一失败会使本次加载拒绝，finally 仍会收起加载态。 */
async function load() {
  loading.value = true
  try {
    ;[categories.value, brands.value] = await Promise.all([listCategories(), listBrands()])
  } finally {
    loading.value = false
  }
}

function openCreate(mode: 'category' | 'brand') {
  drawerMode.value = mode
  form.id = ''
  form.name = ''
  form.parentId = undefined
  form.sort = mode === 'category' ? categories.value.length + 1 : brands.value.length + 1
  form.enabled = true
  drawerOpen.value = true
}

function openEditCategory(row: AdminCategory | Record<string, unknown>) {
  const item = row as AdminCategory
  drawerMode.value = 'category'
  form.id = item.id
  form.name = item.name
  form.parentId = item.parentId
  form.sort = item.sort
  form.enabled = item.enabled
  drawerOpen.value = true
}

function openEditBrand(row: AdminBrand | Record<string, unknown>) {
  const item = row as AdminBrand
  drawerMode.value = 'brand'
  form.id = item.id
  form.name = item.name
  form.parentId = undefined
  form.sort = item.sort
  form.enabled = item.enabled
  drawerOpen.value = true
}

/** 按抽屉类型保存分类或品牌，成功关闭抽屉；失败保留表单并提示。 */
async function onSave() {
  if (!form.name.trim()) {
    ElMessage.warning('请填写名称')
    return
  }
  saving.value = true
  try {
    if (drawerMode.value === 'category') {
      categories.value = await saveCategory({
        id: form.id || undefined,
        name: form.name,
        parentId: form.parentId || undefined,
        sort: form.sort,
        enabled: form.enabled,
      })
    } else {
      brands.value = await saveBrand({
        id: form.id || undefined,
        name: form.name,
        sort: form.sort,
        enabled: form.enabled,
      })
    }
    ElMessage.success('已保存')
    drawerOpen.value = false
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '保存失败')
  } finally {
    saving.value = false
  }
}

/** 切换分类后重新读取列表；失败也刷新，以撤回界面可能显示的乐观开关状态。 */
async function onToggleCategory(row: AdminCategory | Record<string, unknown>, enabled: boolean) {
  const item = row as AdminCategory
  try {
    await setCategoryEnabled(item.id, enabled)
    await load()
    ElMessage.success(enabled ? '已启用' : '已停用')
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '操作失败')
    await load()
  }
}

async function onToggleBrand(row: AdminBrand | Record<string, unknown>, enabled: boolean | string | number) {
  const item = row as AdminBrand
  try {
    await toggleBrand(item.id, Boolean(enabled))
    await load()
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '操作失败')
  }
}

async function confirmDisableCategory(row: AdminCategory | Record<string, unknown>) {
  const item = row as AdminCategory
  try {
    await ElMessageBox.confirm(
      `确认停用分类「${item.name}」？若仍有商品引用将被阻断。`,
      '停用分类',
      { type: 'warning' },
    )
    await onToggleCategory(item, false)
  } catch {
    /* cancelled */
  }
}

onMounted(load)
</script>

<template>
  <div class="page">
    <AdminPageHeader
      page-id="B02"
      title="分类 / 品牌管理"
      description="维护前台导航树与品牌字典。停用前若仍有商品引用，服务端会阻断并提示先迁移。"
    >
      <template #actions>
        <el-button v-if="tab === 'categories'" class="btn-brand" @click="openCreate('category')">
          新建分类
        </el-button>
        <el-button v-else class="btn-brand" @click="openCreate('brand')">新建品牌</el-button>
      </template>
    </AdminPageHeader>

    <PageLoading v-if="loading" text="加载目录…" />

    <template v-else>
      <el-tabs v-model="tab">
        <el-tab-pane label="分类树" name="categories">
          <div class="panel">
            <el-table :data="treeData" row-key="id" default-expand-all>
              <el-table-column prop="name" label="名称" min-width="180" />
              <el-table-column prop="id" label="ID" width="160">
                <template #default="{ row }">
                  <span class="mono">{{ row.id }}</span>
                </template>
              </el-table-column>
              <el-table-column prop="sort" label="排序" width="80" />
              <el-table-column prop="productCount" label="商品数" width="90" />
              <el-table-column label="状态" width="100">
                <template #default="{ row }">
                  <span
                    class="status-tag"
                    :class="row.enabled ? 'status-tag--success' : 'status-tag--muted'"
                  >
                    {{ row.enabled ? '启用' : '停用' }}
                  </span>
                </template>
              </el-table-column>
              <el-table-column label="操作" width="200" fixed="right">
                <template #default="{ row }">
                  <el-button text type="primary" @click="openEditCategory(row)">编辑</el-button>
                  <el-button
                    v-if="row.enabled"
                    text
                    type="danger"
                    @click="confirmDisableCategory(row)"
                  >
                    停用
                  </el-button>
                  <el-button v-else text type="primary" @click="onToggleCategory(row, true)">
                    启用
                  </el-button>
                </template>
              </el-table-column>
            </el-table>
          </div>
        </el-tab-pane>

        <el-tab-pane label="品牌" name="brands">
          <div class="panel">
            <el-table :data="brands">
              <el-table-column prop="name" label="品牌" min-width="140" />
              <el-table-column prop="sort" label="排序" width="90" />
              <el-table-column label="状态" width="120">
                <template #default="{ row }">
                  <el-switch
                    :model-value="row.enabled"
                    @change="(v: string | number | boolean) => onToggleBrand(row, Boolean(v))"
                  />
                </template>
              </el-table-column>
              <el-table-column label="操作" width="100" fixed="right">
                <template #default="{ row }">
                  <el-button text type="primary" @click="openEditBrand(row)">编辑</el-button>
                </template>
              </el-table-column>
            </el-table>
          </div>
        </el-tab-pane>
      </el-tabs>
    </template>

    <el-drawer v-model="drawerOpen" :title="form.id ? '编辑' : '新建'" size="400px">
      <el-form label-position="top" @submit.prevent>
        <el-form-item label="名称" required>
          <el-input v-model="form.name" maxlength="40" show-word-limit />
        </el-form-item>
        <el-form-item v-if="drawerMode === 'category'" label="上级分类">
          <el-select v-model="form.parentId" clearable placeholder="无（一级分类）" style="width: 100%">
            <el-option
              v-for="c in parentOptions"
              :key="c.id"
              :label="c.name"
              :value="c.id"
              :disabled="c.id === form.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="form.sort" :min="1" :max="999" />
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="form.enabled" />
        </el-form-item>
        <el-button class="btn-brand" :loading="saving" style="width: 100%" @click="onSave">
          保存
        </el-button>
      </el-form>
    </el-drawer>
  </div>
</template>

<style scoped>
.panel {
  background: var(--bg-surface);
  border: 1px solid var(--border);
  border-radius: 10px;
  padding: 8px;
}

.mono {
  font-family: var(--font-mono);
  font-size: 12px;
  color: var(--ink-secondary);
}
</style>
