<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import IconPicker from '@/components/IconSelector/IconPicker.vue'
import RichEditor from '@/components/RichEditor/index.vue'
import ImagePicker from '@/components/ImagePicker/index.vue'

interface FormData {
  name: string
  type: string
  icon: string
  desc: string
  content: string
  cover: string // 单图
  gallery: string[] // 多图
  email: string
  phone: string
}

interface UploadFileItem {
  name: string
  size: number
}

const form = ref<FormData>({
  name: '',
  type: '',
  icon: '',
  desc: '',
  content: '',
  cover: '', // 单图
  gallery: [], // 多图
  email: '',
  phone: ''
})

const fileList = ref<UploadFileItem[]>([])

function handleFileChange(e: Event): void {
  const files = (e.target as HTMLInputElement).files
  const first = files?.[0]
  if (first) {
    fileList.value.push({ name: first.name, size: first.size })
  }
}

function handleRemoveFile(index: number): void {
  fileList.value.splice(index, 1)
}

function handleSubmit(): void {
  if (!form.value.name) {
    ElMessage.warning('请填写名称')
    return
  }
  ElMessage.success('提交成功')
  console.log('form data:', form.value)
}

function handleReset(): void {
  form.value = { name: '', type: '', icon: '', desc: '', content: '', cover: '', gallery: [], email: '', phone: '' }
  fileList.value = []
}
</script>

<template>
  <div class="demo-form">
    <div class="page-card">
      <h3 class="card-title">基础表单</h3>
      <div class="form-body">
        <div class="form-item">
          <label class="form-label"><span class="required">*</span> 名称</label>
          <input v-model="form.name" class="form-input" placeholder="请输入名称" />
        </div>

        <div class="form-item">
          <label class="form-label">类型</label>
          <select v-model="form.type" class="form-input">
            <option value="">请选择</option>
            <option value="1">类型一</option>
            <option value="2">类型二</option>
            <option value="3">类型三</option>
          </select>
        </div>

        <div class="form-item">
          <label class="form-label">图标</label>
          <div style="flex: 1;">
            <IconPicker v-model="form.icon" />
          </div>
        </div>

        <div class="form-item">
          <label class="form-label">描述</label>
          <textarea v-model="form.desc" class="form-input form-textarea" placeholder="请输入描述" rows="4"></textarea>
        </div>

        <div class="form-item" style="align-items: stretch;">
          <label class="form-label">详细内容</label>
          <div style="flex: 1;">
            <RichEditor v-model="form.content" :height="300" placeholder="请输入详细内容（富文本）" />
          </div>
        </div>

        <div class="form-item">
          <label class="form-label">邮箱</label>
          <input v-model="form.email" class="form-input" placeholder="请输入邮箱" />
        </div>

        <div class="form-item">
          <label class="form-label">手机号</label>
          <input v-model="form.phone" class="form-input" placeholder="请输入手机号" />
        </div>

        <div class="form-item">
          <label class="form-label">封面图</label>
          <div style="flex: 1;">
            <ImagePicker v-model="form.cover" mode="single" />
          </div>
        </div>

        <div class="form-item">
          <label class="form-label">图集</label>
          <div style="flex: 1;">
            <ImagePicker v-model="form.gallery" mode="multiple" :limit="5" />
            <div style="font-size: 12px; color: #9ca3af; margin-top: 4px;">最多选择 5 张图片</div>
          </div>
        </div>

        <div class="form-item">
          <label class="form-label">附件上传</label>
          <div class="upload-area">
            <label class="upload-trigger">
              <svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2"><path d="M12 16V4m0 0L8 8m4-4l4 4M20 20H4"/></svg>
              <span>点击上传</span>
              <input type="file" hidden @change="handleFileChange" />
            </label>
            <div v-for="(file, idx) in fileList" :key="idx" class="file-item">
              <span>{{ file.name }}</span>
              <button class="file-remove" @click="handleRemoveFile(idx)">
                <svg viewBox="0 0 24 24" width="14" height="14" fill="none" stroke="currentColor" stroke-width="2"><path d="M18 6L6 18M6 6l12 12"/></svg>
              </button>
            </div>
          </div>
        </div>
      </div>

      <div class="form-footer">
        <button class="btn btn-primary" @click="handleSubmit">提交</button>
        <button class="btn btn-default" @click="handleReset">重置</button>
      </div>
    </div>
  </div>
</template>

<style scoped>
.demo-form {
  max-width: 700px;
}

.page-card {
  background: #fff;
  border-radius: var(--app-radius, 8px);
  padding: 24px;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.06);
}

html.dark .page-card {
  background: #1f1f1f;
}

.card-title {
  font-size: 16px;
  font-weight: 600;
  margin: 0 0 24px;
  color: #1f2937;
}

html.dark .card-title {
  color: #e5e5e5;
}

.form-body {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.form-item {
  display: flex;
  align-items: flex-start;
  gap: 12px;
}

.form-label {
  width: 80px;
  font-size: 13px;
  color: #4b5563;
  padding-top: 8px;
  flex-shrink: 0;
  text-align: right;
}

html.dark .form-label {
  color: #d1d5db;
}

.required {
  color: #ef4444;
}

.form-input {
  flex: 1;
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

html.dark .form-input {
  background: #2d2d2d;
  border-color: #374151;
  color: #e5e5e5;
}

.form-input:focus {
  border-color: var(--el-color-primary);
}

select.form-input {
  appearance: none;
  cursor: pointer;
}

.form-textarea {
  height: auto;
  padding: 8px 10px;
  resize: vertical;
}

.upload-area {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.upload-trigger {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 8px 14px;
  border: 1px dashed #d1d5db;
  border-radius: 6px;
  cursor: pointer;
  color: #6b7280;
  font-size: 13px;
  transition: all 0.2s;
}

.upload-trigger:hover {
  border-color: var(--el-color-primary);
  color: var(--el-color-primary);
}

.file-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 6px 10px;
  border: 1px solid #e5e7eb;
  border-radius: 4px;
  font-size: 12px;
  color: #374151;
}

html.dark .file-item {
  border-color: #374151;
  color: #d1d5db;
}

.file-remove {
  border: none;
  background: none;
  cursor: pointer;
  color: #9ca3af;
  padding: 0;
  display: flex;
}

.file-remove:hover {
  color: #ef4444;
}

.form-footer {
  margin-top: 24px;
  padding-top: 16px;
  border-top: 1px solid #e5e7eb;
  display: flex;
  gap: 8px;
}

html.dark .form-footer {
  border-color: #333;
}

.btn {
  height: 36px;
  padding: 0 20px;
  border-radius: 6px;
  font-size: 13px;
  cursor: pointer;
  border: 1px solid #e5e7eb;
  transition: all 0.2s;
}

.btn-default {
  background: #fff;
  color: #374151;
}

html.dark .btn-default {
  background: #2d2d2d;
  border-color: #374151;
  color: #d1d5db;
}

.btn-default:hover {
  border-color: var(--el-color-primary);
  color: var(--el-color-primary);
}

.btn-primary {
  background: var(--el-color-primary);
  border-color: var(--el-color-primary);
  color: #fff;
}

.btn-primary:hover {
  opacity: 0.9;
}
</style>
