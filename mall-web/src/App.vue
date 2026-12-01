<!--
  应用根组件
  负责包裹 Element Plus 的全局中文语言环境配置，并挂载 Vue Router 的顶层视图出口
-->
<script setup lang="ts">
import { RouterView } from 'vue-router'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
</script>

<template>
  <!-- 配置 Element Plus 全局使用简体中文语言包 -->
  <el-config-provider :locale="zhCn">
    <RouterView />
  </el-config-provider>
</template>
