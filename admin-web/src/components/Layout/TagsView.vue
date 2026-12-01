<script setup lang="ts">
/**
 * 顶部多页签导航栏组件（TagsView）。
 * 展示已访问页面标签，支持点击切换、关闭标签后的路由选择、清除全部以及右键快捷操作菜单。
 */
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

/** 已打开的页签列表（来自 tagsView Store） */
const visitedTags = computed<TagView[]>(() => tagsViewStore.visitedTags)

/**
 * 判断页签是否为当前激活路由。
 * @param tag 页签对象
 */
function isActive(tag: TagView) {
  return tag.path === route.path
}

/**
 * 点击页签跳转到对应路由与查询参数。
 * @param tag 被点击的页签对象
 */
function handleClick(tag: TagView) {
  router.push({ path: tag.path, query: tag.query as LocationQueryRaw })
}

/**
 * 关闭指定页签后，从 Store 的剩余列表寻找跳转项；找不到候选时回首页。
 * 注意索引是在移除后计算，不能据此保证跳到关闭前的相邻页签。
 * @param tag 待关闭页签
 * @param e 鼠标事件（用于阻止冒泡触发页签切换）
 */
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

/**
 * 清除所有可关闭的页签（保留 affix 固定页签）。
 */
function handleClearAll() {
  tagsViewStore.removeAllTags()
}

/**
 * 在鼠标右键位置动态创建并弹出页签上下文菜单（刷新、关闭当前、关闭其他、关闭右侧、关闭全部）。
 * @param e 右键鼠标事件
 * @param tag 触发右键菜单的页签对象
 */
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
  /** 点击页面其他区域时自动销毁浮层菜单 */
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
  display: flex;
  align-items: center;
  gap: 8px;
  min-height: 34px;
  margin-bottom: 14px;
  flex-shrink: 0;
}

.tags-scroll {
  display: flex;
  align-items: center;
  flex: 1;
  min-width: 0;
  gap: 4px;
  overflow-x: auto;
  scrollbar-width: none;
}

.tags-scroll::-webkit-scrollbar {
  height: 0;
}

.tag-item {
  display: flex;
  align-items: center;
  gap: 5px;
  height: 30px;
  padding: 0 12px;
  border-radius: var(--r-pill);
  font-size: var(--fs-small);
  font-weight: 500;
  color: var(--muted);
  white-space: nowrap;
  cursor: pointer;
  user-select: none;
  transition: background-color 0.15s ease, color 0.15s ease;
}

.tag-item:hover {
  color: var(--ink);
  background: var(--primary-soft);
}

.tag-item.is-active {
  color: var(--ink);
  font-weight: 700;
  background: var(--surface);
}

.tag-dot {
  width: 5px;
  height: 5px;
  flex-shrink: 0;
  border-radius: 50%;
  background: currentColor;
  opacity: 0.45;
}

.tag-item.is-active .tag-dot {
  background: var(--cta);
  opacity: 1;
}

.tag-close {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 16px;
  height: 16px;
  border-radius: 50%;
  transition: background-color 0.15s ease;
}

.tag-close:hover {
  background: var(--primary-soft);
}

.tags-actions {
  display: flex;
  align-items: center;
  flex-shrink: 0;
}

.tags-clear-btn {
  display: flex;
  align-items: center;
  gap: 5px;
  height: 30px;
  padding: 0 12px;
  border-radius: var(--r-pill);
  font-size: var(--fs-small);
  color: var(--muted);
  white-space: nowrap;
  cursor: pointer;
  transition: background-color 0.15s ease, color 0.15s ease;
}

.tags-clear-btn:hover {
  color: var(--danger);
  background: var(--danger-soft);
}
</style>

<style>
.context-menu {
  position: fixed;
  z-index: 3000;
  min-width: 132px;
  padding: 6px;
  background: var(--surface);
  border: 1px solid var(--line);
  border-radius: var(--r-md);
  box-shadow: var(--shadow-3);
}

.context-menu-item {
  padding: 8px 12px;
  border-radius: var(--r-sm);
  font-size: var(--fs-small);
  color: var(--ink-2);
  cursor: pointer;
  transition: background-color 0.15s ease, color 0.15s ease;
}

.context-menu-item:hover {
  color: var(--cta-dark);
  background: var(--primary-softer);
}
</style>
