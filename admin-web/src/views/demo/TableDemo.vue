<script setup lang="ts">
import { ref, computed } from 'vue'
import { ElMessage } from 'element-plus'

interface SearchForm {
  keyword: string
}

interface TableRow {
  id: number
  name: string
  role: string
  email: string
  status: number
}

interface FormData {
  name: string
  role: string
  email: string
  status: number
}

const searchForm = ref<SearchForm>({ keyword: '' })
const currentPage = ref<number>(1)
const pageSize = ref<number>(10)

const tableData = ref<TableRow[]>([
  { id: 1, name: '张三', role: '管理员', email: 'zhangsan@test.com', status: 1 },
  { id: 2, name: '李四', role: '用户', email: 'lisi@test.com', status: 1 },
  { id: 3, name: '王五', role: '用户', email: 'wangwu@test.com', status: 0 },
  { id: 4, name: '赵六', role: '编辑', email: 'zhaoliu@test.com', status: 1 },
  { id: 5, name: '钱七', role: '用户', email: 'qianqi@test.com', status: 0 }
])

const total = computed<number>(() => tableData.value.length)

const dialogVisible = ref<boolean>(false)
const dialogTitle = ref<string>('新增')
const formData = ref<FormData>({ name: '', role: '', email: '', status: 1 })
const isEdit = ref<boolean>(false)
const editId = ref<number | null>(null)

function handleSearch(): void {
  currentPage.value = 1
}

function handleReset(): void {
  searchForm.value = { keyword: '' }
  currentPage.value = 1
}

function handleAdd(): void {
  dialogTitle.value = '新增'
  isEdit.value = false
  formData.value = { name: '', role: '', email: '', status: 1 }
  dialogVisible.value = true
}

function handleEdit(row: TableRow): void {
  dialogTitle.value = '编辑'
  isEdit.value = true
  editId.value = row.id
  formData.value = { ...row }
  dialogVisible.value = true
}

function handleDelete(row: TableRow): void {
  const index = tableData.value.findIndex(item => item.id === row.id)
  if (index !== -1) {
    tableData.value.splice(index, 1)
    ElMessage.success('删除成功')
  }
}

function handleSubmit(): void {
  if (isEdit.value) {
    const index = tableData.value.findIndex(item => item.id === editId.value)
    if (index !== -1) {
      tableData.value[index] = { ...tableData.value[index], ...formData.value }
    }
    ElMessage.success('编辑成功')
  } else {
    tableData.value.push({ id: Date.now(), ...formData.value })
    ElMessage.success('新增成功')
  }
  dialogVisible.value = false
}
</script>

<template>
  <div class="demo-table">
    <div class="page-card">
      <div class="search-bar">
        <input v-model="searchForm.keyword" class="search-input" placeholder="请输入关键词搜索" @keyup.enter="handleSearch" />
        <button class="btn btn-default" @click="handleSearch">搜索</button>
        <button class="btn btn-default" @click="handleReset">重置</button>
        <button class="btn btn-primary" @click="handleAdd">新增</button>
      </div>

      <table class="data-table">
        <thead>
          <tr>
            <th>ID</th>
            <th>姓名</th>
            <th>角色</th>
            <th>邮箱</th>
            <th>状态</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in tableData" :key="row.id">
            <td>{{ row.id }}</td>
            <td>{{ row.name }}</td>
            <td>{{ row.role }}</td>
            <td>{{ row.email }}</td>
            <td>
              <span class="status-tag" :class="row.status === 1 ? 'status-active' : 'status-inactive'">
                {{ row.status === 1 ? '启用' : '禁用' }}
              </span>
            </td>
            <td>
              <div class="action-btns">
                <button class="action-btn" @click="handleEdit(row)">编辑</button>
                <button class="action-btn danger" @click="handleDelete(row)">删除</button>
              </div>
            </td>
          </tr>
        </tbody>
      </table>

      <div class="pagination">
        <span>共 {{ total }} 条</span>
        <div class="page-btns">
          <button class="page-btn" :disabled="currentPage <= 1" @click="currentPage--">上一页</button>
          <button class="page-btn active">{{ currentPage }}</button>
          <button class="page-btn" :disabled="currentPage * pageSize >= total" @click="currentPage++">下一页</button>
        </div>
      </div>
    </div>

    <Teleport to="body">
      <div v-if="dialogVisible" class="dialog-overlay" @click.self="dialogVisible = false">
        <div class="dialog-panel">
          <div class="dialog-header">
            <h3>{{ dialogTitle }}</h3>
            <button class="close-btn" @click="dialogVisible = false">
              <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="2"><path d="M18 6L6 18M6 6l12 12"/></svg>
            </button>
          </div>
          <div class="dialog-body">
            <div class="form-item">
              <label>姓名</label>
              <input v-model="formData.name" class="form-input" placeholder="请输入" />
            </div>
            <div class="form-item">
              <label>角色</label>
              <input v-model="formData.role" class="form-input" placeholder="请输入" />
            </div>
            <div class="form-item">
              <label>邮箱</label>
              <input v-model="formData.email" class="form-input" placeholder="请输入" />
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
.demo-table {
  height: 100%;
}

.page-card {
  background: #fff;
  border-radius: var(--app-radius, 8px);
  padding: 20px;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.06);
  display: flex;
  flex-direction: column;
  gap: 16px;
}

html.dark .page-card {
  background: #1f1f1f;
}

.search-bar {
  display: flex;
  gap: 8px;
  align-items: center;
  flex-wrap: wrap;
}

.search-input {
  width: 220px;
  height: 36px;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
  padding: 0 10px;
  font-size: 13px;
  outline: none;
  transition: border-color 0.2s;
  background: #fff;
  color: #1f2937;
}

html.dark .search-input {
  background: #2d2d2d;
  border-color: #374151;
  color: #e5e5e5;
}

.search-input:focus {
  border-color: var(--el-color-primary);
}

.btn {
  height: 36px;
  padding: 0 16px;
  border-radius: 6px;
  border: 1px solid #e5e7eb;
  font-size: 13px;
  cursor: pointer;
  transition: all 0.2s;
  background: #fff;
  color: #374151;
}

html.dark .btn {
  background: #2d2d2d;
  border-color: #374151;
  color: #d1d5db;
}

.btn:hover {
  border-color: var(--el-color-primary);
  color: var(--el-color-primary);
}

.btn-primary {
  background: var(--el-color-primary);
  border-color: var(--el-color-primary);
  color: #fff;
  margin-left: auto;
}

.btn-primary:hover {
  opacity: 0.9;
  color: #fff;
}

.data-table {
  width: 100%;
  border-collapse: collapse;
}

.data-table th {
  padding: 10px 12px;
  text-align: left;
  font-size: 12px;
  font-weight: 600;
  color: #6b7280;
  border-bottom: 1px solid #e5e7eb;
  background: #f9fafb;
}

html.dark .data-table th {
  color: #9ca3af;
  border-color: #374151;
  background: #2d2d2d;
}

.data-table td {
  padding: 10px 12px;
  font-size: 13px;
  border-bottom: 1px solid #f3f4f6;
  color: #374151;
}

html.dark .data-table td {
  color: #d1d5db;
  border-color: #2d2d2d;
}

.data-table tr:hover td {
  background: #f9fafb;
}

html.dark .data-table tr:hover td {
  background: #2d2d2d;
}

.status-tag {
  display: inline-block;
  padding: 2px 8px;
  border-radius: 10px;
  font-size: 11px;
  font-weight: 500;
}

.status-active {
  background: rgba(16, 185, 129, 0.1);
  color: #10b981;
}

.status-inactive {
  background: rgba(239, 68, 68, 0.1);
  color: #ef4444;
}

.action-btns {
  display: flex;
  gap: 6px;
}

.action-btn {
  padding: 2px 10px;
  border: none;
  border-radius: 4px;
  font-size: 12px;
  cursor: pointer;
  background: rgba(99, 102, 241, 0.08);
  color: var(--el-color-primary);
  transition: all 0.2s;
}

.action-btn:hover {
  background: rgba(99, 102, 241, 0.15);
}

.action-btn.danger {
  background: rgba(239, 68, 68, 0.08);
  color: #ef4444;
}

.action-btn.danger:hover {
  background: rgba(239, 68, 68, 0.15);
}

.pagination {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 13px;
  color: #6b7280;
}

.page-btns {
  display: flex;
  gap: 4px;
}

.page-btn {
  width: 32px;
  height: 32px;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
  background: #fff;
  cursor: pointer;
  font-size: 13px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #374151;
  transition: all 0.2s;
}

html.dark .page-btn {
  background: #2d2d2d;
  border-color: #374151;
  color: #d1d5db;
}

.page-btn:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}

.page-btn.active {
  background: var(--el-color-primary);
  border-color: var(--el-color-primary);
  color: #fff;
}

.page-btn:not(:disabled):not(.active):hover {
  border-color: var(--el-color-primary);
  color: var(--el-color-primary);
}

.dialog-overlay {
  position: fixed;
  inset: 0;
  z-index: 1500;
  background: rgba(0, 0, 0, 0.3);
  display: flex;
  align-items: center;
  justify-content: center;
}

.dialog-panel {
  width: 480px;
  background: #fff;
  border-radius: var(--app-radius, 8px);
  box-shadow: 0 10px 40px rgba(0, 0, 0, 0.15);
}

html.dark .dialog-panel {
  background: #1f1f1f;
}

.dialog-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 16px 20px;
  border-bottom: 1px solid #e5e7eb;
}

html.dark .dialog-header {
  border-color: #333;
}

.dialog-header h3 {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
}

.close-btn {
  border: none;
  background: none;
  cursor: pointer;
  color: #6b7280;
  padding: 4px;
  border-radius: 4px;
}

.dialog-body {
  padding: 20px;
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.form-item {
  display: flex;
  align-items: center;
  gap: 12px;
}

.form-item label {
  width: 60px;
  font-size: 13px;
  color: #6b7280;
  flex-shrink: 0;
}

.form-input {
  flex: 1;
  height: 36px;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
  padding: 0 10px;
  font-size: 13px;
  outline: none;
}

html.dark .form-input {
  background: #2d2d2d;
  border-color: #374151;
  color: #e5e5e5;
}

.form-input:focus {
  border-color: var(--el-color-primary);
}

.dialog-footer {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  padding: 16px 20px;
  border-top: 1px solid #e5e7eb;
}

html.dark .dialog-footer {
  border-color: #333;
}
</style>
