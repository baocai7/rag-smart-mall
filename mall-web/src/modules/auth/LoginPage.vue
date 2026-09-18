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
const rateLimited = ref(false)

const form = reactive({
  account: '',
  password: '',
  remember: false,
})

const rules: FormRules = {
  account: [{ required: true, message: '请输入用户名或手机号', trigger: 'blur' }],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, message: '密码至少 6 位', trigger: 'blur' },
  ],
}

function safeReturnUrl(raw: unknown) {
  if (typeof raw !== 'string' || !raw.startsWith('/') || raw.startsWith('//')) {
    return '/'
  }
  return raw
}

async function onSubmit() {
  if (!formRef.value || rateLimited.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  loading.value = true
  try {
    // Part 1: mock login — real JWT refresh lands with FE-FND-008
    if (form.account === 'blocked') {
      rateLimited.value = true
      ElMessage.warning('登录失败次数过多，请稍后再试')
      return
    }
    auth.loginMock(form.account)
    await cart.mergeGuestIfNeeded()
    ElMessage.success('登录成功')
    await router.replace(safeReturnUrl(route.query.returnUrl))
  } finally {
    loading.value = false
  }
}

function goRegister() {
  router.push({
    path: '/register',
    query: route.query.returnUrl ? { returnUrl: String(route.query.returnUrl) } : undefined,
  })
}
</script>

<template>
  <div class="login-page">
    <p class="typo-micro eyebrow">会员登录</p>
    <h1 class="typo-h1">登录智购</h1>
    <p class="typo-caption intro">登录后可合并购物车、下单，并查询实时库存与订单状态。</p>

    <el-alert
      v-if="rateLimited"
      type="warning"
      :closable="false"
      show-icon
      title="已触发限流，请稍后重试（演示账号 blocked 可复现）"
      class="login-page__alert"
    />

    <el-form
      ref="formRef"
      :model="form"
      :rules="rules"
      label-position="top"
      size="large"
      @submit.prevent
    >
      <el-form-item label="账号" prop="account">
        <el-input
          v-model="form.account"
          placeholder="用户名 / 手机号"
          clearable
          autocomplete="username"
        />
      </el-form-item>
      <el-form-item label="密码" prop="password">
        <el-input
          v-model="form.password"
          type="password"
          placeholder="请输入密码"
          show-password
          autocomplete="current-password"
          @keyup.enter="onSubmit"
        />
      </el-form-item>
      <div class="login-page__row">
        <el-checkbox v-model="form.remember">记住我</el-checkbox>
        <el-button text disabled type="info">忘记密码（占位）</el-button>
      </div>
      <el-button
        class="btn-brand login-page__submit"
        :loading="loading"
        :disabled="rateLimited"
        @click="onSubmit"
      >
        登录
      </el-button>
    </el-form>

    <p class="login-page__foot typo-caption">
      还没有账号？
      <el-button text type="primary" @click="goRegister">去注册</el-button>
    </p>
  </div>
</template>

<style scoped>
.login-page .eyebrow {
  margin: 0 0 8px;
  color: var(--ai);
}

.login-page h1 {
  margin: 0 0 8px;
}

.intro {
  margin: 0 0 24px;
}

.login-page__alert {
  margin-bottom: 16px;
}

.login-page__row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;
}

.login-page__submit {
  width: 100%;
  height: var(--control-h);
}

.login-page__foot {
  margin: 20px 0 0;
  text-align: center;
}
</style>
