<script setup lang="ts">
/**
 * LoginPage：用户登录页组件。
 * 提供账号密码表单登录、演示账号快捷填充、429 限流提示、错误摘要聚焦，以及登录后游客购物车合并与安全回跳。
 */
import { reactive, ref } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import AppButton from '@/components/common/AppButton.vue'
import FormErrorSummary from '@/components/common/FormErrorSummary.vue'
import { ApiError } from '@/api/http/error'
import { notify } from '@/app/notify'
import { useFormSubmit } from '@/composables/useFormSubmit'
import { useAuthStore } from '@/stores/auth'
import { useCartStore } from '@/stores/cart'
import { isSafeReturnUrl } from '@/utils/safe-url'
import { normalizeLoginAccount } from '@/utils/account'

const router = useRouter()
const route = useRoute()
const auth = useAuthStore()
const cart = useCartStore()
const { submitting, fieldErrors, formError, submit } = useFormSubmit()
const summary = ref<HTMLElement | null>(null)
const rateLimited = ref(false)
const retryAfter = ref<number | null>(null)

/** 快捷演示账号列表 */
const demoAccounts = [
  { label: '演示买家', account: 'demo_customer', password: 'Admin123456!' },
  { label: '管理员账户', account: 'admin', password: 'Admin123456!' },
]

/**
 * 将选中的演示账号和密码填入登录表单并给出提示。
 * @param account 演示账号
 * @param pass 演示密码
 */
function fillDemoAccount(account: string, pass: string) {
  form.account = account
  form.password = pass
  notify.info(`已填入账号：${account}`)
}

const form = reactive({
  account: '',
  password: '',
})

/**
 * 提示忘记密码为规划中功能。
 */
function plannedForgot() {
  notify.info('忘记密码为规划中能力，当前请使用演示账号登录。')
}

/**
 * 根据错误摘要中的字段名聚焦对应的登录输入框。
 * @param field 表单字段名
 */
function focusField(field: string) {
  const el = document.getElementById(`login-${field}`)
  el?.focus()
}

/**
 * 提交登录表单：记录游客购物车合并提示、调用登录接口、合并游客购物车并安全跳转回原页面或首页；
 * 若触发 429 则保存建议等待秒数供展示并聚焦错误摘要；此页没有倒计时定时器。
 */
async function onSubmit() {
  rateLimited.value = false
  retryAfter.value = null
  try {
    await submit(async () => {
      await cart.captureGuestMergeNote()
      await auth.login({
        account: normalizeLoginAccount(form.account),
        password: form.password,
      })
      await cart.mergeGuestIfNeeded()
      const ret = route.query.returnUrl
      await router.replace(isSafeReturnUrl(ret) ? String(ret) : '/')
    })
  } catch (caught) {
    const error = caught instanceof ApiError ? caught : null
    if (error?.status === 429) {
      rateLimited.value = true
      retryAfter.value = error.retryAfterSeconds ?? 60
    }
    requestAnimationFrame(() => {
      summary.value?.querySelector<HTMLElement>('[role="alert"]')?.focus()
    })
  }
}
</script>

<template>
  <form class="login-form" novalidate @submit.prevent="onSubmit">
    <div ref="summary">
      <FormErrorSummary
        v-if="formError"
        :errors="Object.keys(fieldErrors).length ? fieldErrors : { form: formError }"
        :title="rateLimited ? '登录已被限流' : '请修正以下问题后重试'"
        @focus-field="focusField"
      />
    </div>

    <div class="field" :class="{ 'has-error': fieldErrors.account }">
      <label for="login-account">手机号 / 用户名</label>
      <input
        id="login-account"
        v-model="form.account"
        autocomplete="username"
        required
        placeholder="请输入手机号或用户名"
      />
      <p v-if="fieldErrors.account" class="error-msg">{{ fieldErrors.account }}</p>
    </div>

    <div class="field" :class="{ 'has-error': fieldErrors.password }">
      <label for="login-password">密码</label>
      <input
        id="login-password"
        v-model="form.password"
        type="password"
        minlength="6"
        autocomplete="current-password"
        required
        placeholder="请输入密码"
      />
      <p v-if="fieldErrors.password" class="error-msg">{{ fieldErrors.password }}</p>
    </div>

    <p v-if="rateLimited" class="field-error">
      请{{ retryAfter ? ` ${retryAfter} 秒后` : '稍后' }}再试。
    </p>

    <AppButton class="btn--block" type="submit" size="large" :loading="submitting" :disabled="rateLimited">
      登 录
    </AppButton>
  </form>

  <div class="auth-actions">
    <RouterLink :to="{ path: '/register', query: route.query.returnUrl ? { returnUrl: String(route.query.returnUrl) } : undefined }">
      注册新账号
    </RouterLink>
    <button class="auth-forgot" type="button" @click="plannedForgot">忘记密码</button>
  </div>

  <div class="demo-accounts-box">
    <div class="demo-title">快捷填入演示账号：</div>
    <div class="demo-tags">
      <button
        v-for="acc in demoAccounts"
        :key="acc.account"
        type="button"
        class="demo-chip-btn"
        @click="fillDemoAccount(acc.account, acc.password)"
      >
        {{ acc.label }} ({{ acc.account }})
      </button>
    </div>
  </div>

  <div class="notice notice--info" style="margin-top: 16px">
    演示账号：demo_customer / Admin123456!。登录接口有限流保护，access token 只留在内存。
  </div>
</template>

<style scoped>
.demo-accounts-box {
  margin-top: 20px;
  padding: 12px 14px;
  background: #f8fafc;
  border: 1px dashed #cbd5e1;
  border-radius: 8px;
}

.demo-title {
  font-size: 12px;
  color: #64748b;
  margin-bottom: 8px;
}

.demo-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.demo-chip-btn {
  padding: 4px 10px;
  font-size: 12px;
  border: 1px solid #cbd5e1;
  border-radius: 6px;
  background: #ffffff;
  color: #334155;
  cursor: pointer;
  transition: all 0.2s;
}

.demo-chip-btn:hover {
  border-color: #2563eb;
  color: #2563eb;
  background: #eff6ff;
}
</style>
