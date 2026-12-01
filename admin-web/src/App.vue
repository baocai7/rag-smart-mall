<!--
  根组件（App.vue）
  负责注入 Element Plus 中文语言环境并承载全局路由视图容器
-->
<script setup lang="ts">
import { ElConfigProvider } from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
</script>

<template>
  <!-- 全局配置中文 locale，内部渲染当前匹配的路由组件 -->
  <el-config-provider :locale="zhCn">
    <router-view />
  </el-config-provider>
</template>

<style>
/* 全局基础配置 */
</style>
