<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import { usePermissionStore } from '@/stores/permission'

interface SearchForm {
  keyword: string
}

interface UserRow {
  id: number
  username: string
  realName: string
  role: string
  phone: string
  /** 新增时表单未采集该字段，故允许为空 */
  status?: number
}

interface UserForm {
  username: string
  realName: string
  password: string
  role: string
  phone: string
}

const permissionStore = usePermissionStore()

const searchForm = ref<SearchForm>({ keyword: '' })
const tableData = ref<UserRow[]>([
  { id: 1, username: 'admin', realName: '系统管理员', role: '管理员', phone: '13800000001', status: 1 },
  { id: 2, username: 'zhangsan', realName: '张三', role: '用户', phone: '13800000002', status: 1 },
  { id: 3, username: 'lisi', realName: '李四', role: '用户', phone: '13800000003', status: 0 }
])

const dialogVisible = ref<boolean>(false)
const dialogTitle = ref<string>('新增用户')
const formData = ref<UserForm>({ username: '', realName: '', password: '', role: '', phone: '' })
const isEdit = ref<boolean>(false)
const editId = ref<number | null>(null)

function handleAdd(): void {
  dialogTitle.value = '新增用户'
  isEdit.value = false
  formData.value = { username: '', realName: '', password: '', role: '', phone: '' }
  dialogVisible.value = true
}

function handleEdit(row: UserRow): void {
  dialogTitle.value = '编辑用户'
  isEdit.value = true
  editId.value = row.id
  formData.value = { ...row, password: '' }
  dialogVisible.value = true
}

function handleDelete(row: UserRow): void {
  const idx = tableData.value.findIndex(i => i.id === row.id)
  if (idx !== -1) { tableData.value.splice(idx, 1); ElMessage.success('删除成功') }
}

function handleSubmit(): void {
  if (isEdit.value) {
    const idx = tableData.value.findIndex(i => i.id === editId.value)
    if (idx !== -1) tableData.value[idx] = { ...tableData.value[idx], ...formData.value }
    ElMessage.success('编辑成功')
  } else {
    tableData.value.push({ id: Date.now(), ...formData.value })
    ElMessage.success('新增成功')
  }
  dialogVisible.value = false
}

const hasPermission = (perm: string): boolean => permissionStore.hasPermission(perm)
</script>

<template>
  <div class="user-demo">
    <div class="page-card">
      <div class="search-bar">
        <input v-model="searchForm.keyword" class="search-input" placeholder="搜索用户..." />
        <button class="btn btn-default">搜索</button>
        <button v-if="hasPermission('system:user:add')" class="btn btn-primary" @click="handleAdd">新增用户</button>
      </div>

      <table class="data-table">
        <thead>
          <tr>
            <th>用户名</th>
            <th>姓名</th>
            <th>角色</th>
            <th>手机号</th>
            <th>状态</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in tableData" :key="row.id">
            <td>{{ row.username }}</td>
            <td>{{ row.realName }}</td>
            <td>{{ row.role }}</td>
            <td>{{ row.phone }}</td>
            <td>
              <span class="status-tag" :class="row.status === 1 ? 'on' : 'off'">{{ row.status === 1 ? '启用' : '禁用' }}</span>
            </td>
            <td>
              <button v-if="hasPermission('system:user:edit')" class="action-btn" @click="handleEdit(row)">编辑</button>
              <button v-if="hasPermission('system:user:delete')" class="action-btn danger" @click="handleDelete(row)">删除</button>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <Teleport to="body">
      <div v-if="dialogVisible" class="dialog-overlay" @click.self="dialogVisible = false">
        <div class="dialog-panel">
          <div class="dialog-header">
            <h3>{{ dialogTitle }}</h3>
            <button class="close-btn" @click="dialogVisible = false">✕</button>
          </div>
          <div class="dialog-body">
            <div class="form-item">
              <label>用户名</label><input v-model="formData.username" class="form-input" />
            </div>
            <div class="form-item">
              <label>姓名</label><input v-model="formData.realName" class="form-input" />
            </div>
            <div class="form-item">
              <label>密码</label><input v-model="formData.password" type="password" class="form-input" />
            </div>
            <div class="form-item">
              <label>角色</label><input v-model="formData.role" class="form-input" />
            </div>
            <div class="form-item">
              <label>手机号</label><input v-model="formData.phone" class="form-input" />
            </div>
          </div>
          <div class="dialog-footer">
            <button class="btn btn-default" @click="dialogVisible = false">取消</button>
            <button class="btn btn-primary" @click="handleSubmit">确定</button>
          </div>
        </div>
      </div>
    </Teleport>
  </div>
</template>

<style scoped>
.user-demo { height: 100%; }
.page-card {
  background: #fff; border-radius: var(--app-radius, 8px); padding: 20px;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.06); display: flex; flex-direction: column; gap: 16px;
}
html.dark .page-card { background: #1f1f1f; }
.search-bar { display: flex; gap: 8px; align-items: center; }
.search-input { width: 200px; height: 36px; border: 1px solid #e5e7eb; border-radius: 6px; padding: 0 10px; font-size: 13px; outline: none; background: #fff; }
html.dark .search-input { background: #2d2d2d; border-color: #374151; color: #e5e5e5; }
.search-input:focus { border-color: var(--el-color-primary); }
.btn { height: 36px; padding: 0 16px; border-radius: 6px; border: 1px solid #e5e7eb; font-size: 13px; cursor: pointer; transition: all 0.2s; background: #fff; color: #374151; }
html.dark .btn { background: #2d2d2d; border-color: #374151; color: #d1d5db; }
.btn:hover { border-color: var(--el-color-primary); color: var(--el-color-primary); }
.btn-primary { background: var(--el-color-primary); border-color: var(--el-color-primary); color: #fff; margin-left: auto; }
.btn-primary:hover { opacity: 0.9; color: #fff; }
.data-table { width: 100%; border-collapse: collapse; }
.data-table th { padding: 10px 12px; text-align: left; font-size: 12px; font-weight: 600; color: #6b7280; border-bottom: 1px solid #e5e7eb; background: #f9fafb; }
html.dark .data-table th { color: #9ca3af; border-color: #374151; background: #2d2d2d; }
.data-table td { padding: 10px 12px; font-size: 13px; border-bottom: 1px solid #f3f4f6; color: #374151; }
html.dark .data-table td { color: #d1d5db; border-color: #2d2d2d; }
.data-table tr:hover td { background: #f9fafb; }
html.dark .data-table tr:hover td { background: #2d2d2d; }
.status-tag { display: inline-block; padding: 2px 8px; border-radius: 10px; font-size: 11px; font-weight: 500; }
.status-tag.on { background: rgba(16, 185, 129, 0.1); color: #10b981; }
.status-tag.off { background: rgba(239, 68, 68, 0.1); color: #ef4444; }
.action-btn { padding: 2px 10px; border: none; border-radius: 4px; font-size: 12px; cursor: pointer; background: rgba(99, 102, 241, 0.08); color: var(--el-color-primary); transition: all 0.2s; margin-right: 4px; }
.action-btn:hover { background: rgba(99, 102, 241, 0.15); }
.action-btn.danger { background: rgba(239, 68, 68, 0.08); color: #ef4444; }
.action-btn.danger:hover { background: rgba(239, 68, 68, 0.15); }

.dialog-overlay { position: fixed; inset: 0; z-index: 1500; background: rgba(0,0,0,0.3); display: flex; align-items: center; justify-content: center; }
.dialog-panel { width: 460px; background: #fff; border-radius: var(--app-radius, 8px); box-shadow: 0 10px 40px rgba(0,0,0,0.15); }
html.dark .dialog-panel { background: #1f1f1f; }
.dialog-header { display: flex; align-items: center; justify-content: space-between; padding: 16px 20px; border-bottom: 1px solid #e5e7eb; }
html.dark .dialog-header { border-color: #333; }
.dialog-header h3 { margin: 0; font-size: 15px; font-weight: 600; color: #1f2937; }
html.dark .dialog-header h3 { color: #e5e5e5; }
.close-btn { border: none; background: none; cursor: pointer; color: #6b7280; font-size: 16px; }
.dialog-body { padding: 20px; display: flex; flex-direction: column; gap: 14px; }
.form-item { display: flex; align-items: center; gap: 12px; }
.form-item label { width: 60px; font-size: 13px; color: #6b7280; flex-shrink: 0; }
.form-input { flex: 1; height: 36px; border: 1px solid #e5e7eb; border-radius: 6px; padding: 0 10px; font-size: 13px; outline: none; }
html.dark .form-input { background: #2d2d2d; border-color: #374151; color: #e5e5e5; }
.form-input:focus { border-color: var(--el-color-primary); }
.dialog-footer { display: flex; justify-content: flex-end; gap: 8px; padding: 16px 20px; border-top: 1px solid #e5e7eb; }
html.dark .dialog-footer { border-color: #333; }
</style>
