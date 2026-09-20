<script setup lang="ts">
import { computed, watch, ref } from 'vue'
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

const sidebarWidth = computed<string>(() => settingsStore.sidebarCollapsed ? '64px' : '220px')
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
</script>

<template>
  <div class="main-layout" :class="[`layout-${settingsStore.layoutMode}`]">
    <div v-if="showSidebar" class="layout-sidebar" :style="{ width: sidebarWidth }">
      <Sidebar />
    </div>

    <div class="layout-main">
      <Navbar @open-settings="openSettings" />

      <TagsView v-if="showTags" />

      <div class="layout-content">
        <router-view v-slot="{ Component }">
          <transition name="page-fade" mode="out-in">
            <keep-alive :include="tagsViewStore.cachedViews">
              <component :is="Component" :key="route.fullPath" />
            </keep-alive>
          </transition>
        </router-view>
      </div>

      <Footer v-if="settingsStore.showFooter" />
    </div>

    <SettingsPanel ref="settingsPanelRef" />
    <Watermark v-if="settingsStore.showWatermark" />
  </div>
</template>

<style scoped>
.main-layout {
  display: flex;
  height: 100vh;
  overflow: hidden;
}

.layout-sidebar {
  flex-shrink: 0;
  transition: width 0.3s ease;
  overflow: hidden;
}

.layout-main {
  flex: 1;
  display: flex;
  flex-direction: column;
  min-width: 0;
  background: #f5f5f5;
  transition: background 0.3s;
}

html.dark .layout-main {
  background: #171717;
}

.layout-content {
  flex: 1;
  padding: 16px;
  overflow-y: auto;
}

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
