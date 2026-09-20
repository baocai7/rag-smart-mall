<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useTagsViewStore } from '@/stores/tagsView'
import type { TagView } from '@/stores/tagsView'
import type { LocationQueryRaw } from 'vue-router'

interface ContextMenuItem {
  label: string
  action: () => void
}

const route = useRoute()
const router = useRouter()
const tagsViewStore = useTagsViewStore()

const visitedTags = computed<TagView[]>(() => tagsViewStore.visitedTags)

function isActive(tag: TagView) {
  return tag.path === route.path
}

function handleClick(tag: TagView) {
  router.push({ path: tag.path, query: tag.query as LocationQueryRaw })
}

function handleClose(tag: TagView, e: MouseEvent) {
  e.stopPropagation()
  tagsViewStore.removeTag(tag)
  if (isActive(tag)) {
    const tags = visitedTags.value
    const index = tags.findIndex(t => t.path === tag.path)
    const nextTag = tags[index + 1] || tags[index - 1]
    if (nextTag) {
      router.push({ path: nextTag.path, query: nextTag.query as LocationQueryRaw })
    } else {
      router.push('/home')
    }
  }
}

function handleClearAll() {
  tagsViewStore.removeAllTags()
}

function handleContextMenu(e: MouseEvent, tag: TagView) {
  e.preventDefault()
  const menuItems: ContextMenuItem[] = [
    { label: '刷新页面', action: () => tagsViewStore.refreshTag(tag) },
    { label: '关闭当前', action: () => handleClose(tag, e) },
    { label: '关闭其他', action: () => tagsViewStore.removeOtherTags(tag) },
    { label: '关闭右侧', action: () => tagsViewStore.closeRightTags(tag) },
    { label: '关闭全部', action: () => tagsViewStore.removeAllTags() }
  ]

  const menu = document.createElement('div')
  menu.className = 'context-menu'
  menu.style.left = e.clientX + 'px'
  menu.style.top = e.clientY + 'px'
  menuItems.forEach(item => {
    const el = document.createElement('div')
    el.className = 'context-menu-item'
    el.textContent = item.label
    el.onclick = () => {
      item.action()
      document.body.removeChild(menu)
    }
    menu.appendChild(el)
  })
  document.body.appendChild(menu)
  const closeMenu = () => { document.body.contains(menu) && document.body.removeChild(menu) }
  setTimeout(() => document.addEventListener('click', closeMenu, { once: true }), 0)
}
</script>

<template>
  <div class="tags-view" v-if="visitedTags.length > 0">
    <div class="tags-scroll">
      <div
        v-for="tag in visitedTags"
        :key="tag.path"
        class="tag-item"
        :class="{ 'is-active': isActive(tag) }"
        @click="handleClick(tag)"
        @contextmenu="handleContextMenu($event, tag)"
      >
        <span class="tag-dot"></span>
        <span class="tag-title">{{ tag.title }}</span>
        <span v-if="!tag.meta?.affix" class="tag-close" @click="handleClose(tag, $event)">
          <svg viewBox="0 0 24 24" width="12" height="12" fill="none" stroke="currentColor" stroke-width="2">
            <path d="M18 6L6 18M6 6l12 12" />
          </svg>
        </span>
      </div>
    </div>

    <div class="tags-actions">
      <div class="tags-clear-btn" @click="handleClearAll" title="清除全部标签">
        <svg viewBox="0 0 24 24" width="14" height="14" fill="none" stroke="currentColor" stroke-width="2">
          <path d="M3 6h18M8 6V4a2 2 0 012-2h4a2 2 0 012 2v2m3 0v14a2 2 0 01-2 2H7a2 2 0 01-2-2V6h14"/>
        </svg>
        <span>清除全部</span>
      </div>
    </div>
  </div>
</template>

<style scoped>
.tags-view {
  height: 36px;
  background: #fff;
  border-bottom: 1px solid #e5e7eb;
  display: flex;
  align-items: center;
  transition: background 0.3s, border-color 0.3s;
}

html.dark .tags-view {
  background: #1f1f1f;
  border-color: #333;
}

.tags-scroll {
  display: flex;
  align-items: center;
  padding: 0 8px;
  overflow-x: auto;
  gap: 2px;
  height: 100%;
  flex: 1;
  min-width: 0;
}

.tags-scroll::-webkit-scrollbar {
  height: 2px;
}

.tag-item {
  display: flex;
  align-items: center;
  gap: 4px;
  height: 26px;
  padding: 0 10px;
  border-radius: 4px;
  font-size: 12px;
  cursor: pointer;
  white-space: nowrap;
  color: #6b7280;
  border: 1px solid transparent;
  transition: all 0.2s;
  user-select: none;
}

.tag-item:hover {
  background: #f3f4f6;
  color: #374151;
}

html.dark .tag-item {
  color: #9ca3af;
}

html.dark .tag-item:hover {
  background: #374151;
  color: #e5e5e5;
}

.tag-item.is-active {
  color: var(--el-color-primary);
  background: rgba(var(--el-color-primary-rgb), 0.1);
  border-color: rgba(var(--el-color-primary-rgb), 0.3);
}

.tag-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #d1d5db;
  flex-shrink: 0;
}

.tag-item.is-active .tag-dot {
  background: var(--el-color-primary);
}

.tag-close {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 14px;
  height: 14px;
  border-radius: 50%;
  transition: all 0.2s;
}

.tag-close:hover {
  background: rgba(0, 0, 0, 0.1);
}

html.dark .tag-close:hover {
  background: rgba(255, 255, 255, 0.1);
}

.tags-actions {
  display: flex;
  align-items: center;
  flex-shrink: 0;
  padding-right: 8px;
  border-left: 1px solid #e5e7eb;
  padding-left: 8px;
  height: 100%;
}

html.dark .tags-actions {
  border-color: #333;
}

.tags-clear-btn {
  display: flex;
  align-items: center;
  gap: 4px;
  height: 26px;
  padding: 0 10px;
  border-radius: 4px;
  font-size: 12px;
  color: #6b7280;
  cursor: pointer;
  white-space: nowrap;
  transition: all 0.2s;
  border: 1px solid transparent;
}

.tags-clear-btn:hover {
  background: #fef2f2;
  color: #ef4444;
  border-color: #fecaca;
}

html.dark .tags-clear-btn {
  color: #9ca3af;
}

html.dark .tags-clear-btn:hover {
  background: rgba(239, 68, 68, 0.1);
  color: #f87171;
  border-color: rgba(239, 68, 68, 0.3);
}
</style>

<style>
.context-menu {
  position: fixed;
  z-index: 3000;
  background: #fff;
  border-radius: 8px;
  box-shadow: 0 10px 40px rgba(0, 0, 0, 0.12);
  padding: 4px 0;
  min-width: 120px;
}

html.dark .context-menu {
  background: #2d2d2d;
  box-shadow: 0 10px 40px rgba(0, 0, 0, 0.4);
}

.context-menu-item {
  padding: 8px 16px;
  font-size: 13px;
  cursor: pointer;
  color: #374151;
  transition: all 0.15s;
}

html.dark .context-menu-item {
  color: #d1d5db;
}

.context-menu-item:hover {
  background: #f3f4f6;
  color: var(--el-color-primary);
}

html.dark .context-menu-item:hover {
  background: #374151;
}
</style>
