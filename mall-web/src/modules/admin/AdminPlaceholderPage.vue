<script setup lang="ts">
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
