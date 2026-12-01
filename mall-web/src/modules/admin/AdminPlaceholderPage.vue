<script setup lang="ts">
/**
 * 管理端通用占位页面组件
 * 用于尚未展开完整业务 UI 的路由菜单占位展示，接收页面标题、编号及说明文案。
 */

/** 组件入参定义：title 页面标题，pageId 页面编号，description 可选描述文案 */
defineProps<{
  title: string
  pageId: string
  description?: string
}>()
</script>

<template>
  <div class="admin-placeholder">
    <div class="head">
      <div>
        <p class="typo-caption eyebrow">{{ pageId }}</p>
        <h1 class="typo-h1">{{ title }}</h1>
        <p class="typo-caption">
          {{ description || '第二部分已打通后台壳层与 RBAC 菜单；本页业务 UI 在后续周次实现。' }}
        </p>
      </div>
    </div>
    <div class="box">
      <p class="typo-caption">路由与权限已生效。无权限角色不会在侧栏看到本入口。</p>
    </div>
  </div>
</template>

<style scoped>
.head {
  margin-bottom: 16px;
}

.eyebrow {
  margin: 0 0 6px;
  color: var(--brand);
  font-weight: 600;
}

h1 {
  margin: 0 0 6px;
}

.box {
  background: var(--bg-surface);
  border: 1px dashed var(--border-strong);
  border-radius: var(--radius-lg);
  padding: 20px;
}
</style>
