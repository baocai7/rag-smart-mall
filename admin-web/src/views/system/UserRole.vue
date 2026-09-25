<script setup lang="ts">
import { ref, reactive } from 'vue'
import { ElMessage } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { adminUserApi } from '@/api/admin-user'
import { resolveApiErrorMessage } from '@/api/error-messages'
import type { UserRoleResponse } from '@/api/admin-user'
import type { AppRole } from '@/types/auth'

interface RoleForm {
  userId: string
  roleCodes: AppRole[]
}

/**
 * 可选角色 —— 与后端 `sys_role` 表**实测一致**（2026-09-24 联调）。
 * 共 5 个码：普通消费者 + 4 个管理端角色（R3~R6）。
 */
const ROLE_OPTIONS: ReadonlyArray<{ value: AppRole; label: string }> = [
  { value: 'CUSTOMER', label: '普通消费者' },
  { value: 'CUSTOMER_SERVICE', label: '客服' },
  { value: 'PRODUCT_OPERATOR', label: '商品内容运营' },
  { value: 'FULFILLMENT_OPERATOR', label: '仓储履约' },
  { value: 'PLATFORM_ADMIN', label: '平台管理员' },
]

const formRef = ref<FormInstance>()
const submitting = ref(false)
const form = reactive<RoleForm>({ userId: '', roleCodes: [] })
/** 最近一次提交结果（用于下方回显） */
const lastResult = ref<UserRoleResponse | null>(null)

const rules: FormRules<RoleForm> = {
  userId: [
    { required: true, message: '请输入用户 ID', trigger: 'blur' },
    { pattern: /^\d+$/, message: '用户 ID 必须为纯数字', trigger: 'blur' },
  ],
  roleCodes: [
    { required: true, type: 'array', min: 1, message: '请至少选择一个角色', trigger: 'change' },
  ],
}

/** 统一的错误提示：经 `error-messages` 映射后端错误码为中文，未命中回退后端原文 */
function notifyError(error: unknown, fallback: string): void {
  ElMessage.error(resolveApiErrorMessage(error, fallback))
}

/** 角色编码 → 中文标签，未知编码原样展示 */
function roleLabel(value: string): string {
  return ROLE_OPTIONS.find((item) => item.value === value)?.label ?? value
}

async function handleSubmit(): Promise<void> {
  if (!formRef.value) return

  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  submitting.value = true
  try {
    const result = await adminUserApi.replaceUserRoles(form.userId, [...form.roleCodes])
    lastResult.value = result
    ElMessage.success(result.changed ? '角色已更新' : '角色无变化')
  } catch (error) {
    console.error('[system] 更新用户角色失败：', error)
    notifyError(error, '更新用户角色失败')
  } finally {
    submitting.value = false
  }
}

/** 清空表单与校验状态、清掉上一次结果 */
function handleReset(): void {
  formRef.value?.resetFields()
  form.userId = ''
  form.roleCodes = []
  lastResult.value = null
}
</script>

<template>
  <div class="user-role-page">
    <div class="page-card">
      <div class="page-header">
        <div class="page-header-text">
          <h2 class="page-title">用户角色</h2>
          <p class="page-desc">按用户 ID 覆盖其管理端角色集合。</p>
        </div>
      </div>

      <el-alert
        class="page-alert"
        type="info"
        show-icon
        title="后端暂未提供用户列表接口"
        description="因此本页按用户 ID 直接操作：填写用户 ID 并选择角色后提交，将覆盖该用户的全部角色。"
      />

      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px">
        <el-form-item label="用户 ID" prop="userId">
          <el-input v-model="form.userId" placeholder="请输入纯数字用户 ID" maxlength="32" />
        </el-form-item>
        <el-form-item label="角色" prop="roleCodes">
          <el-select
            v-model="form.roleCodes"
            multiple
            collapse-tags
            collapse-tags-tooltip
            placeholder="请至少选择一个角色"
            style="width: 100%"
          >
            <el-option
              v-for="item in ROLE_OPTIONS"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="submitting" @click="handleSubmit">提交</el-button>
          <el-button @click="handleReset">重置</el-button>
        </el-form-item>
      </el-form>

      <el-card v-if="lastResult" class="result-card" shadow="never">
        <template #header>
          <span class="result-title">最近一次提交结果</span>
        </template>
        <el-descriptions :column="1" border>
          <el-descriptions-item label="用户 ID">{{ lastResult.userId }}</el-descriptions-item>
          <el-descriptions-item label="角色">
            <template v-if="lastResult.roleCodes.length > 0">
              <el-tag
                v-for="code in lastResult.roleCodes"
                :key="code"
                class="role-tag"
                type="success"
              >
                {{ roleLabel(code) }}
              </el-tag>
            </template>
            <span v-else>—</span>
          </el-descriptions-item>
          <el-descriptions-item label="是否变更">
            <el-tag :type="lastResult.changed ? 'success' : 'info'">
              {{ lastResult.changed ? '角色已更新' : '角色无变化' }}
            </el-tag>
          </el-descriptions-item>
        </el-descriptions>
      </el-card>
    </div>
  </div>
</template>

<style scoped>
.user-role-page {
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

.page-alert {
  margin-bottom: 16px;
}

.result-card {
  margin-top: 8px;
}

.result-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--el-text-color-primary, #303133);
}

.role-tag {
  margin-right: 8px;
}
</style>
