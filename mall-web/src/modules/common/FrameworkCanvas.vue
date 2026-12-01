<script setup lang="ts">
/** 框架占位画布，展示路由元信息、Mock 开关和后端健康摘要；每 15 秒刷新，离开时清理轮询定时器。 */
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { RouterLink, useRoute } from 'vue-router'
import { fetchBackendHealth, type BackendHealth } from '@/api/http/backend-health'
import { runtimeConfig } from '@/app/runtime-config'

const route = useRoute()
const backend = ref<BackendHealth | null>(null)
let timer: number | undefined

const pageId = computed(() => (typeof route.meta.pageId === 'string' ? route.meta.pageId : '—'))
const pageTitle = computed(() =>
  typeof route.meta.pageTitle === 'string' ? route.meta.pageTitle : '页面未实现',
)
const prototypeFile = computed(() =>
  typeof route.meta.prototypeFile === 'string' ? route.meta.prototypeFile : 'mall-ui-prototype/',
)
const isHome = computed(() => route.name === 'home')
const isAuth = computed(() => route.name === 'login' || route.name === 'register')
const isAccount = computed(() => route.path.startsWith('/account'))
const useWrap = computed(() => !isAuth.value && !isAccount.value)
const mockLabel = computed(() =>
  runtimeConfig.VITE_ENABLE_MOCK ? 'MSW Mock 开（业务 /api/v1）' : 'MSW Mock 关（直连后端 /api/v1）',
)

async function refreshBackend() {
  backend.value = await fetchBackendHealth()
}

onMounted(() => {
  void refreshBackend()
  timer = window.setInterval(() => {
    void refreshBackend()
  }, 15000)
})

onUnmounted(() => {
  if (timer) window.clearInterval(timer)
})
</script>

<template>
  <section :class="isHome ? 'store-intro' : 'framework-canvas framework-canvas--inner'">
    <div :class="useWrap ? 'wrap' : undefined">
      <h1 v-if="isHome">
        <strong>智购商店。</strong>
        <span>框架已就位，页面尚未实现。</span>
      </h1>
      <template v-else>
        <h1>{{ pageTitle }}</h1>
        <p>对照 UI 设计实现业务页之前，这里只挂路由与壳，不复刻旧 Vue 页面。</p>
      </template>

      <div class="framework-canvas__meta">
        <span>页面编号 <code>{{ pageId }}</code></span>
        <span>设计稿 <code>mall-ui-prototype/{{ prototypeFile }}</code></span>
        <span>{{ mockLabel }}</span>
        <span>{{ backend?.message || '正在探测后端…' }}</span>
      </div>

      <nav v-if="isHome" class="framework-canvas__links" aria-label="已挂载的 C 端路由">
        <RouterLink to="/category">分类 C02</RouterLink>
        <RouterLink to="/search">搜索 C03</RouterLink>
        <RouterLink to="/cart">购物车 C05</RouterLink>
        <RouterLink to="/assistant">AI 导购 C11</RouterLink>
        <RouterLink to="/orders">订单 C08</RouterLink>
        <RouterLink to="/account">个人中心 C13</RouterLink>
        <RouterLink to="/login">登录 A01</RouterLink>
      </nav>
    </div>
  </section>
</template>
