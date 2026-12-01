<script setup lang="ts">
/**
 * RegisterPage：用户注册页组件。
 * 提供用户名、手机号、密码强度实时评估、确认密码及协议勾选校验，注册成功后自动登录并合并游客购物车。
 */
import { computed, reactive, ref } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import AppButton from '@/components/common/AppButton.vue'
import FormErrorSummary from '@/components/common/FormErrorSummary.vue'
import { ApiError } from '@/api/http/error'
import { notify } from '@/app/notify'
import { useFormSubmit } from '@/composables/useFormSubmit'
import { useAuthStore } from '@/stores/auth'
import { useCartStore } from '@/stores/cart'
import { isSafeReturnUrl } from '@/utils/safe-url'
import {
  isValidPhone,
  isValidUsername,
  normalizePhone,
  normalizeUsername,
  passwordStrength,
} from '@/utils/account'

const router = useRouter()
const route = useRoute()
const auth = useAuthStore()
const cart = useCartStore()
const { submitting, fieldErrors, formError, submit } = useFormSubmit()
const summary = ref<HTMLElement | null>(null)

const form = reactive({
  username: '',
  phone: '',
  password: '',
  confirmPassword: '',
  agree: false,
})

/** 实时计算输入密码的强度等级与提示标签 */
const strength = computed(() => passwordStrength(form.password))

/**
 * 执行注册表单客户端校验（用户名格式、手机号格式、密码长度、确认密码一致性和协议勾选）。
 * @returns 字段级错误映射对象
 */
function clientErrors() {
  const errors: Record<string, string> = {}
  if (!isValidUsername(form.username)) errors.username = '用户名为 3–20 位字母、数字或下划线'
  if (!isValidPhone(form.phone)) errors.phone = '请输入有效的 11 位手机号'
  if (form.password.length < 8) errors.password = '密码至少 8 位'
  if (form.confirmPassword !== form.password) errors.confirmPassword = '两次输入的密码不一致'
  if (!form.agree) errors.agree = '请先阅读并同意协议'
  return errors
}

/**
 * 提示短信验证码通道尚在规划中，当前以手机号唯一性校验为准。
 */
function plannedSms() {
  notify.info('短信验证码通道规划中，注册以手机号唯一性校验为准，不会假装已经发码。')
}

/**
 * 根据错误摘要中的字段名聚焦对应的注册表单控件。
 * @param field 表单字段名
 */
function focusField(field: string) {
  const el = document.getElementById(`register-${field}`)
  el?.focus()
}

/**
 * 提交注册表单：先执行前端校验，通过后提交注册接口并自动完成游客购物车合并与安全页面跳转。
 */
async function onSubmit() {
  const local = clientErrors()
  if (Object.keys(local).length) {
    Object.keys(fieldErrors).forEach((key) => delete fieldErrors[key])
    Object.assign(fieldErrors, local)
    formError.value = '请修正表单后重试'
    requestAnimationFrame(() => {
      summary.value?.querySelector<HTMLElement>('[role="alert"]')?.focus()
    })
    return
  }

  try {
    await submit(async () => {
      await cart.captureGuestMergeNote()
      await auth.register({
        username: normalizeUsername(form.username),
        phone: normalizePhone(form.phone),
        password: form.password,
        agree: form.agree,
      })
      await cart.mergeGuestIfNeeded()
      const ret = route.query.returnUrl
      await router.replace(isSafeReturnUrl(ret) ? String(ret) : '/')
    })
  } catch (caught) {
    if (!(caught instanceof ApiError)) return
    requestAnimationFrame(() => {
      summary.value?.querySelector<HTMLElement>('[role="alert"]')?.focus()
    })
  }
}
</script>

<template>
  <form class="register-form" novalidate @submit.prevent="onSubmit">
    <div ref="summary">
      <FormErrorSummary
        v-if="formError"
        :errors="Object.keys(fieldErrors).length ? fieldErrors : { form: formError }"
        @focus-field="focusField"
      />
    </div>

    <div class="field" :class="{ 'has-error': fieldErrors.username }">
      <label for="register-username">用户名 <b>*</b></label>
      <input
        id="register-username"
        v-model="form.username"
        autocomplete="username"
        required
        minlength="3"
        maxlength="20"
        placeholder="3–20 位字母、数字或下划线"
      />
      <p class="hint">用户名将公开展示，注册后不可修改</p>
      <p v-if="fieldErrors.username" class="error-msg">{{ fieldErrors.username }}</p>
    </div>

    <div class="field" :class="{ 'has-error': fieldErrors.phone }">
      <label for="register-phone">手机号 <b>*</b></label>
      <div class="field-row">
        <input
          id="register-phone"
          v-model="form.phone"
          type="tel"
          inputmode="numeric"
          autocomplete="tel"
          required
          placeholder="11 位手机号"
        />
        <button class="btn btn--ghost" type="button" @click="plannedSms">获取验证码</button>
      </div>
      <p v-if="fieldErrors.phone" class="error-msg">{{ fieldErrors.phone }}</p>
    </div>

    <div class="field" :class="{ 'has-error': fieldErrors.password }">
      <label for="register-password">设置密码 <b>*</b></label>
      <input
        id="register-password"
        v-model="form.password"
        type="password"
        minlength="8"
        autocomplete="new-password"
        required
        placeholder="至少 8 位，建议包含字母和数字"
      />
      <div class="password-meter" aria-live="polite">
        <div class="password-meter__bar" aria-hidden="true">
          <i :class="{ 'is-on': strength.level >= 1, 'is-weak': strength.level === 1 }" />
          <i :class="{ 'is-on': strength.level >= 2 }" />
          <i :class="{ 'is-on': strength.level >= 3 }" />
        </div>
        <span class="hint">强度 {{ strength.label }}</span>
      </div>
      <p class="hint">密码使用服务端加密存储，平台无法查看明文</p>
      <p v-if="fieldErrors.password" class="error-msg">{{ fieldErrors.password }}</p>
    </div>

    <div class="field" :class="{ 'has-error': fieldErrors.confirmPassword }">
      <label for="register-confirmPassword">确认密码 <b>*</b></label>
      <input
        id="register-confirmPassword"
        v-model="form.confirmPassword"
        type="password"
        autocomplete="new-password"
        required
        placeholder="再次输入密码"
      />
      <p v-if="fieldErrors.confirmPassword" class="error-msg">{{ fieldErrors.confirmPassword }}</p>
    </div>

    <label class="auth-agree" :class="{ 'has-error': fieldErrors.agree }">
      <input id="register-agree" v-model="form.agree" type="checkbox" />
      <span>我已阅读并同意《用户协议》与《隐私政策》。短信验证码通道未接入前，以手机号唯一性校验为准。</span>
    </label>
    <p v-if="fieldErrors.agree" class="error-msg" style="margin: -10px 0 16px">{{ fieldErrors.agree }}</p>

    <AppButton class="btn--block" type="submit" size="large" :loading="submitting">注册并登录</AppButton>
  </form>

  <p class="auth-switch">
    已有账号？
    <RouterLink :to="{ path: '/login', query: route.query.returnUrl ? { returnUrl: String(route.query.returnUrl) } : undefined }">
      直接登录
    </RouterLink>
  </p>
</template>
