<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import type { FormInstance, FormRules } from 'element-plus'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import { useCartStore } from '@/stores/cart'

const router = useRouter()
const route = useRoute()
const auth = useAuthStore()
const cart = useCartStore()

const formRef = ref<FormInstance>()
const loading = ref(false)

const form = reactive({
  username: '',
  phone: '',
  password: '',
  confirmPassword: '',
  agree: false,
})

const validateConfirm = (_rule: unknown, value: string, callback: (err?: Error) => void) => {
  if (!value) {
    callback(new Error('请再次输入密码'))
  } else if (value !== form.password) {
    callback(new Error('两次输入的密码不一致'))
  } else {
    callback()
  }
}

const rules: FormRules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { min: 3, max: 20, message: '用户名 3–20 个字符', trigger: 'blur' },
  ],
  phone: [
    { required: true, message: '请输入手机号', trigger: 'blur' },
    { pattern: /^1\d{10}$/, message: '请输入有效的手机号', trigger: 'blur' },
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, message: '密码至少 6 位', trigger: 'blur' },
  ],
  confirmPassword: [{ validator: validateConfirm, trigger: 'blur' }],
  agree: [
    {
      validator: (_r, v, cb) => (v ? cb() : cb(new Error('请先阅读并同意协议'))),
      trigger: 'change',
    },
  ],
}

function passwordStrength(pwd: string) {
  if (!pwd) return { label: '未输入', level: 0 }
  let score = 0
  if (pwd.length >= 6) score++
  if (/[A-Za-z]/.test(pwd) && /\d/.test(pwd)) score++
  if (/[^A-Za-z0-9]/.test(pwd) || pwd.length >= 10) score++
  const map = ['弱', '中', '较强', '强']
  return { label: map[score] || '弱', level: score }
}

const strength = () => passwordStrength(form.password)

function safeReturnUrl(raw: unknown) {
  if (typeof raw !== 'string' || !raw.startsWith('/') || raw.startsWith('//')) {
    return '/'
  }
  return raw
}

async function onSubmit() {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  loading.value = true
  try {
    auth.loginMock(form.username, form.username)
    await cart.mergeGuestIfNeeded()
    ElMessage.success('注册成功，已自动登录')
    await router.replace(safeReturnUrl(route.query.returnUrl))
  } finally {
    loading.value = false
  }
}

function goLogin() {
  router.push({
    path: '/login',
    query: route.query.returnUrl ? { returnUrl: String(route.query.returnUrl) } : undefined,
  })
}
</script>

<template>
  <div class="register-page">
    <p class="typo-micro eyebrow">注册智购会员</p>
    <h1 class="typo-h1">创建账号</h1>
    <p class="typo-caption intro">注册后可保留回跳地址，继续购物或继续提问。</p>

    <el-form
      ref="formRef"
      :model="form"
      :rules="rules"
      label-position="top"
      size="large"
      @submit.prevent
    >
      <el-form-item label="用户名" prop="username">
        <el-input v-model="form.username" placeholder="3–20 个字符" clearable />
      </el-form-item>
      <el-form-item label="手机号" prop="phone">
        <el-input v-model="form.phone" placeholder="11 位手机号" clearable />
      </el-form-item>
      <el-form-item label="密码" prop="password">
        <el-input
          v-model="form.password"
          type="password"
          show-password
          placeholder="至少 6 位"
        />
        <p class="typo-caption strength">
          密码强度：
          <span :data-level="strength().level">{{ strength().label }}</span>
        </p>
      </el-form-item>
      <el-form-item label="确认密码" prop="confirmPassword">
        <el-input
          v-model="form.confirmPassword"
          type="password"
          show-password
          placeholder="再次输入密码"
        />
      </el-form-item>
      <el-form-item prop="agree">
        <el-checkbox v-model="form.agree">
          我已阅读并同意《用户协议》与《隐私说明》（演示文案）
        </el-checkbox>
      </el-form-item>
      <el-button class="btn-brand register-page__submit" :loading="loading" @click="onSubmit">
        注册并登录
      </el-button>
    </el-form>

    <p class="register-page__foot typo-caption">
      已有账号？
      <el-button text type="primary" @click="goLogin">去登录</el-button>
    </p>
  </div>
</template>

<style scoped>
.register-page .eyebrow {
  margin: 0 0 8px;
  color: var(--ai);
}

.register-page h1 {
  margin: 0 0 8px;
}

.intro {
  margin: 0 0 20px;
}

.strength {
  margin: 6px 0 0;
}

.strength span[data-level='0'],
.strength span[data-level='1'] {
  color: var(--danger);
}

.strength span[data-level='2'] {
  color: var(--warning);
}

.strength span[data-level='3'] {
  color: var(--success);
}

.register-page__submit {
  width: 100%;
  height: var(--control-h);
}

.register-page__foot {
  margin: 20px 0 0;
  text-align: center;
}
</style>
