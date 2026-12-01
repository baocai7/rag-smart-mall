<script setup lang="ts">
/**
 * 运营台后台演示登录页
 * 表单校验后调用本地 auth.loginAdmin；成功后跳转到来源管理路由或运营台首页，不代表服务端管理员认证。
 */
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import type { FormInstance, FormRules } from 'element-plus'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const router = useRouter()
const route = useRoute()
const formRef = ref<FormInstance>()
const loading = ref(false)

/** 登录表单数据（默认填充管理员演示账号） */
const form = reactive({
  account: 'admin',
  password: 'admin123',
})

/** 表单字段校验规则 */
const rules: FormRules = {
  account: [{ required: true, message: '请输入后台账号', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }],
}

/**
 * 提交登录表单并执行后台登录逻辑
 * 校验表单后调用 auth.loginAdmin 进行本地演示账号判断；失败提示错误，成功跳转到目标管理路由。
 */
async function onSubmit() {
  if (!formRef.value) return
  const ok = await formRef.value.validate().catch(() => false)
  if (!ok) return
  loading.value = true
  try {
    const result = auth.loginAdmin(form.account, form.password)
    if (!result.ok) {
      ElMessage.error(result.message)
      return
    }
    ElMessage.success('登录成功')
    const redirect =
      typeof route.query.returnUrl === 'string' && route.query.returnUrl.startsWith('/admin')
        ? route.query.returnUrl
        : '/admin'
    await router.replace(redirect)
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="admin-login">
    <div class="admin-login__card">
      <p class="typo-micro eyebrow">运营台登录</p>
      <h1 class="typo-h1">智购运营台</h1>
      <p class="typo-caption intro">按角色裁剪菜单。演示账号见下方提示。</p>

      <el-form ref="formRef" :model="form" :rules="rules" label-position="top" @submit.prevent>
        <el-form-item label="账号" prop="account">
          <el-input v-model="form.account" autocomplete="username" />
        </el-form-item>
        <el-form-item label="密码" prop="password">
          <el-input
            v-model="form.password"
            type="password"
            show-password
            autocomplete="current-password"
            @keyup.enter="onSubmit"
          />
        </el-form-item>
        <el-button type="primary" class="btn-brand submit" :loading="loading" @click="onSubmit">
          进入运营台
        </el-button>
      </el-form>

      <div class="hint typo-caption">
        <p>admin / admin123 → 管理员</p>
        <p>ops / ops123 → 商品运营</p>
        <p>warehouse / wh123 → 仓储</p>
        <p>cs / cs123 → 客服</p>
        <p>super / super123 → 全能演示</p>
      </div>
    </div>
  </div>
</template>

<style scoped>
.admin-login {
  min-height: 100vh;
  display: grid;
  place-items: center;
  background-color: var(--bg-page);
  background-image: none;
}

.admin-login__card {
  width: min(100% - 32px, 400px);
  background: var(--bg-surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-xl);
  padding: 36px 32px;
  box-shadow: var(--shadow-md);
}

.eyebrow {
  margin: 0 0 8px;
  color: var(--brand);
  font-family: var(--font-mono);
}

h1 {
  margin: 0 0 8px;
}

.intro {
  margin: 0 0 20px;
}

.submit {
  width: 100%;
  height: var(--control-h);
}

.hint {
  margin-top: 20px;
  padding-top: 16px;
  border-top: 1px solid var(--border);
  color: var(--ink-secondary);
}

.hint p {
  margin: 4px 0;
  font-family: var(--font-mono);
}
</style>
