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
  <!-- 原型 admin-shell：232px 侧栏 + 主区自适应 -->
  <div
    class="admin-shell"
    :class="{
      'admin-shell--collapsed': showSidebar && settingsStore.sidebarCollapsed,
      'admin-shell--no-side': !showSidebar
    }"
  >
    <Sidebar v-if="showSidebar" />

    <div class="admin-main">
      <Navbar @open-settings="openSettings" />

      <TagsView v-if="showTags" />

      <div class="admin-content">
        <router-view v-slot="{ Component }">
          <transition name="page-fade" mode="out-in">
            <keep-alive :include="tagsViewStore.cachedViews">
              <component :is="Component" :key="route.fullPath" />
            </keep-alive>
          </transition>
        </router-view>
      </div>

      <Footer v-if="settingsStore.showFooter" />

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
