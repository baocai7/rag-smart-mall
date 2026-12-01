<script setup lang="ts">
/**
 * 个人资料表单：进入组件时从用户 Store 拷贝初值，保存时合并回 Store。
 * 本页没有调用资料更新接口，成功提示仅对应本地 Store 更新。
 */
import '@/styles/functional-pages.scss'
import { ref } from 'vue'
import { useUserStore } from '@/stores/user'
import { ElMessage } from 'element-plus'

// 个人资料编辑字段（用户信息里可选的扩展字段）
interface ProfileFields {
  username?: string
  realName?: string
  email?: string
  phone?: string
}

interface ProfileForm {
  username: string
  realName: string
  email: string
  phone: string
}

const userStore = useUserStore()
// 此处读取的是初始化快照；后续 Store 资料变化不会自动重新填入表单。
const profile = userStore.userInfo as ProfileFields | null

const form = ref<ProfileForm>({
  username: profile?.username || '',
  realName: profile?.realName || '',
  email: profile?.email || '',
  phone: profile?.phone || ''
})

// 合并未编辑的已有字段；真实持久化行为取决于 Store，本函数不向后端提交。
function handleSave(): void {
  userStore.setUserInfo({ ...(userStore.userInfo ?? {}), ...form.value })
  ElMessage.success('保存成功')
}
</script>

<template>
  <div data-functional-page="Profile" class="profile-page">
    <div class="page-card">
      <h3 class="card-title">个人中心</h3>
      <div class="profile-form">
        <div class="form-item">
          <label>用户名</label>
          <span class="form-value">{{ form.username }}</span>
        </div>
        <div class="form-item">
          <label>姓名</label>
          <input v-model="form.realName" class="form-input" placeholder="请输入姓名" />
        </div>
        <div class="form-item">
          <label>邮箱</label>
          <input v-model="form.email" class="form-input" placeholder="请输入邮箱" />
        </div>
        <div class="form-item">
          <label>手机号</label>
          <input v-model="form.phone" class="form-input" placeholder="请输入手机号" />
        </div>
        <div class="form-actions">
          <button class="save-btn" @click="handleSave">保存修改</button>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.profile-page {
  max-width: 600px;
}

.page-card {
  background: var(--surface);
  border-radius: var(--app-radius, 8px);
  padding: 24px;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.06);
}

html.dark .page-card {
  background: var(--primary);
}

.card-title {
  font-size: 16px;
  font-weight: 600;
  margin: 0 0 20px;
  color: var(--ink);
}

html.dark .card-title {
  color: var(--ink-2);
}

.profile-form {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.form-item {
  display: flex;
  align-items: center;
  gap: 12px;
}

.form-item label {
  width: 70px;
  font-size: 13px;
  color: var(--ink-2);
  flex-shrink: 0;
}

.form-value {
  font-size: 14px;
  color: var(--ink);
}

html.dark .form-value {
  color: var(--ink-2);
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
  background: var(--surface);
  color: var(--ink);
}

html.dark .form-input {
  background: var(--primary);
  border-color: var(--line);
  color: var(--ink-2);
}

.form-input:focus {
  border-color: var(--el-color-primary);
}

.form-actions {
  padding-top: 8px;
}

.save-btn {
  height: 36px;
  padding: 0 20px;
  border: none;
  border-radius: 6px;
  background: var(--el-color-primary);
  color: var(--on-accent-ink);
  font-size: 13px;
  cursor: pointer;
  transition: opacity 0.2s;
}

.save-btn:hover {
  opacity: 0.9;
}
</style>
