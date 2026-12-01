<!--
  认证页面布局壳组件
  用于登录、注册等身份认证页面，居中渲染品牌标识、场景引导文案以及子路由表单卡片
-->
<script setup lang="ts">
import { computed } from 'vue'
import { RouterLink, useRoute } from 'vue-router'

/** 品牌 Logo 图标资源路径 */
const brandMark = '/branding/zhigou-selection-loop-v1.svg'
const route = useRoute()

/** 当前是否为注册页面（用于控制认证卡片加宽样式） */
const isRegister = computed(() => route.name === 'register')

/** 认证卡片副标题说明文案（优先读取路由元信息 authCaption，否则使用默认提示） */
const caption = computed(() =>
  typeof route.meta.authCaption === 'string'
    ? route.meta.authCaption
    : '登录后可同步购物车、查看订单、使用完整 AI 功能',
)
</script>

<template>
  <div class="auth-page">
    <a class="skip-link" href="#auth-main">跳到登录区域</a>
    <main id="auth-main">
      <div class="auth-card" :class="{ 'auth-card--wide': isRegister }">
        <RouterLink class="logo" to="/" aria-label="返回首页">
          <img class="logo__icon" :src="brandMark" alt="" aria-hidden="true" />
          <span>智购<small>AI SHOPPING</small></span>
        </RouterLink>
        <p class="caption">{{ caption }}</p>
        <RouterView />
      </div>
    </main>
  </div>
</template>
