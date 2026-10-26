<script setup lang="ts">
import { computed, watch, ref, onMounted, onBeforeUnmount } from 'vue'
import { useRoute } from 'vue-router'
import { useSettingsStore } from '@/stores/settings'
import { useTagsViewStore } from '@/stores/tagsView'
import Navbar from './Navbar.vue'
import Sidebar from './Sidebar.vue'
import TagsView from './TagsView.vue'
import Footer from './Footer.vue'
import SettingsPanel from '@/components/Settings/SettingsPanel.vue'
import Watermark from '@/components/Watermark/index.vue'
import type { RouteMeta } from 'vue-router'

const route = useRoute()
const settingsStore = useSettingsStore()
const tagsViewStore = useTagsViewStore()
// SettingsPanel 通过 defineExpose 暴露的方法
interface SettingsPanelExposed {
  open: () => void
  close: () => void
}

const settingsPanelRef = ref<SettingsPanelExposed | null>(null)

const showSidebar = computed<boolean>(() => settingsStore.layoutMode === 'side' || settingsStore.layoutMode === 'mix')
const showTags = computed<boolean>(() => settingsStore.showTagsView)

watch(() => route.path, () => {
  const meta: RouteMeta = route.meta || {}
  if (!meta.hidden) {
    tagsViewStore.addTag({
      path: route.path,
      name: route.name as string,
      title: (meta.title as string) || (route.name as string),
      query: route.query,
      meta
    })
  }
}, { immediate: true })

function openSettings() {
  settingsPanelRef.value?.open()
}

/**
 * 屏幕自适应断点：
 * 笔记本常见分辨率（1280x800, 1366x768 缩放, Windows 1080p 125%/150% 缩放，有效视口宽度 < 1200px 时），
 * 自动折叠侧边栏为 64px 图标轨，使表格和复杂表单拥有更多呼吸空间；
 * 当窗口重新放大到标准桌面（>= 1200px）时，若此前是系统自适应折叠的，则自动还原用户原本的侧栏偏好设置。
 */
const BREAKPOINT_LAPTOP = 1200
let wasAutoCollapsed = false
let userManualOverride = false

watch(() => settingsStore.sidebarCollapsed, (val) => {
  if (typeof window !== 'undefined' && window.innerWidth < BREAKPOINT_LAPTOP) {
    if (!val) {
      // 用户在窄屏下主动手动展开侧栏，记录用户意图，不再强制覆盖
      userManualOverride = true
      wasAutoCollapsed = false
    }
  }
})

function handleWindowResize() {
  if (typeof window === 'undefined') return
  const width = window.innerWidth
  if (width < BREAKPOINT_LAPTOP) {
    if (!settingsStore.sidebarCollapsed && !userManualOverride) {
      settingsStore.setSidebarCollapsed(true, false)
      wasAutoCollapsed = true
    }
  } else {
    if (wasAutoCollapsed) {
      const savedCollapsed = localStorage.getItem('sidebar-collapsed') === 'true'
      settingsStore.setSidebarCollapsed(savedCollapsed, false)
      wasAutoCollapsed = false
      userManualOverride = false
    }
  }
}

const contentRef = ref<HTMLElement | null>(null)

watch(() => route.path, () => {
  // 切换页面时内容区平滑回滚至顶部
  if (contentRef.value) {
    contentRef.value.scrollTop = 0
  }
})

onMounted(() => {
  handleWindowResize()
  window.addEventListener('resize', handleWindowResize, { passive: true })
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', handleWindowResize)
})
</script>

<template>
  <!-- 原型 admin-shell：232px 侧栏 + 主区自适应 + 页面内独立滚动 -->
  <div
    class="admin-shell"
    :class="{
      'admin-shell--collapsed': showSidebar && settingsStore.sidebarCollapsed,
      'admin-shell--no-side': !showSidebar
    }"
  >
    <Sidebar v-if="showSidebar" />

    <div class="admin-main">
      <header class="admin-header">
        <Navbar @open-settings="openSettings" />
        <TagsView v-if="showTags" />
      </header>

      <!-- 仅功能页面内容区在内部滑动，页头与侧栏常驻固钉 -->
      <main class="admin-content" ref="contentRef">
        <div class="admin-content__inner">
          <router-view v-slot="{ Component }">
            <transition name="page-fade" mode="out-in">
              <keep-alive :include="tagsViewStore.cachedViews">
                <component :is="Component" :key="route.fullPath" />
              </keep-alive>
            </transition>
          </router-view>

          <Footer v-if="settingsStore.showFooter" />
        </div>
      </main>

      <SettingsPanel ref="settingsPanelRef" />
      <Watermark v-if="settingsStore.showWatermark" />
    </div>
  </div>
</template>

<style scoped>
.page-fade-enter-active,
.page-fade-leave-active {
  transition: opacity 0.2s ease, transform 0.2s ease;
}

.page-fade-enter-from {
  opacity: 0;
  transform: translateY(6px);
}

.page-fade-leave-to {
  opacity: 0;
  transform: translateY(-6px);
}
</style>
