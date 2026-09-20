<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Icon } from '@iconify/vue'
import { useUserStore } from '@/stores/user'
import { useSettingsStore } from '@/stores/settings'
import { usePermissionStore } from '@/stores/permission'
import Breadcrumb from './Breadcrumb.vue'
import type { NavMenuItem } from '@/types/menu'

const emit = defineEmits<{
  'open-settings': []
}>()

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const settingsStore = useSettingsStore()
const permissionStore = usePermissionStore()

const isFullscreen = ref<boolean>(false)

const defaultMenus: NavMenuItem[] = [
  {
    path: '/home',
    title: '首页',
    icon: 'mdi:home',
    meta: { affix: true }
  },
  {
    path: '/dashboard',
    title: '工作台',
    icon: 'mdi:view-dashboard',
    children: [
      { path: '/dashboard/analysis', title: '分析页', icon: 'mdi:chart-box' },
      { path: '/dashboard/monitor', title: '监控页', icon: 'mdi:monitor-dashboard' }
    ]
  },
  {
    path: '/system',
    title: '系统管理',
    icon: 'mdi:cog',
    children: [
      { path: '/system/user', title: '用户管理', icon: 'mdi:account-group', permission: 'system:user' },
      { path: '/system/role', title: '角色管理', icon: 'mdi:shield-account', permission: 'system:role' },
      { path: '/system/menu', title: '菜单管理', icon: 'mdi:menu', permission: 'system:menu' }
    ]
  },
  {
    path: '/demo',
    title: '示例页面',
    icon: 'mdi:application',
    children: [
      { path: '/demo/table', title: '表格示例', icon: 'mdi:table' },
      { path: '/demo/form', title: '表单示例', icon: 'mdi:form-select' }
    ]
  },
  {
    path: '/icons',
    title: '图标库',
    icon: 'mdi:emoticon-cool-outline'
  },
  {
    path: '/profile',
    title: '个人中心',
    icon: 'mdi:account',
    meta: { hidden: true }
  }
]

const menuList = computed<NavMenuItem[]>(() => permissionStore.menus.length > 0 ? permissionStore.menus : defaultMenus)

const isTopLayout = computed<boolean>(() => settingsStore.layoutMode === 'top')
const isSideLayout = computed<boolean>(() => settingsStore.layoutMode === 'side' || settingsStore.layoutMode === 'mix')

function hasPermission(item: NavMenuItem) {
  if (!item.permission) return true
  return permissionStore.hasPermission(item.permission)
}

function handleMenuClick(item: NavMenuItem) {
  if (item.path) {
    router.push(item.path)
  }
}

function isMenuActive(path: string) {
  return route.path === path || route.path.startsWith(path + '/')
}

function toggleFullscreen() {
  if (!document.fullscreenElement) {
    document.documentElement.requestFullscreen()
    isFullscreen.value = true
  } else {
    document.exitFullscreen()
    isFullscreen.value = false
  }
}

function handleLogout() {
  userStore.logout()
  router.push('/login')
}

function goProfile() {
  router.push('/profile')
}

function toggleSidebar() {
  settingsStore.toggleSidebar()
}

function toggleThemeMode() {
  const next = settingsStore.themeMode === 'dark' ? 'light' : 'dark'
  settingsStore.setThemeMode(next)
}

function toggleWatermark() {
  settingsStore.showWatermark = !settingsStore.showWatermark
}

function handleColorChange(color: string) {
  settingsStore.setThemeColor(color)
}

function openSettings() {
  emit('open-settings')
}

document.addEventListener('fullscreenchange', () => {
  isFullscreen.value = !!document.fullscreenElement
})
</script>

<template>
  <div class="navbar">
    <div class="navbar-left">
      <div
        v-if="isSideLayout"
        class="collapse-trigger"
        @click="toggleSidebar"
        :title="settingsStore.sidebarCollapsed ? '展开菜单' : '折叠菜单'"
      >
        <Icon :icon="settingsStore.sidebarCollapsed ? 'mdi:menu' : 'mdi:menu-open'" width="20" />
      </div>
      <div class="navbar-brand">
        <span class="brand-name">{{ settingsStore.systemName }}</span>
      </div>
      <Breadcrumb v-if="settingsStore.showBreadcrumb && !isTopLayout" />

      <div v-if="isTopLayout" class="navbar-top-menu">
        <template v-for="item in menuList" :key="item.path">
          <template v-if="item.children && item.children.length">
            <el-popover
              trigger="hover"
              :width="160"
              placement="bottom-start"
              :show-after="100"
              :hide-after="200"
            >
              <template #reference>
                <div
                  class="top-menu-item"
                  :class="{ 'is-active': isMenuActive(item.path) }"
                >
                  <span>{{ item.title }}</span>
                  <svg viewBox="0 0 24 24" width="12" height="12" fill="none" stroke="currentColor" stroke-width="2" class="arrow-icon">
                    <path d="M6 9l6 6 6-6" />
                  </svg>
                </div>
              </template>
              <div class="top-submenu">
                <div
                  v-for="child in item.children"
                  :key="child.path"
                  v-show="!child.meta?.hidden && hasPermission(child)"
                  class="top-submenu-item"
                  :class="{ 'is-active': route.path === child.path }"
                  @click="handleMenuClick(child)"
                >
                  {{ child.title }}
                </div>
              </div>
            </el-popover>
          </template>
          <div
            v-else-if="!item.meta?.hidden && hasPermission(item)"
            class="top-menu-item"
            :class="{ 'is-active': route.path === item.path }"
            @click="handleMenuClick(item)"
          >
            <span>{{ item.title }}</span>
          </div>
        </template>
      </div>
    </div>

    <div class="navbar-right">
      <el-popover placement="bottom" :width="260" trigger="click" :offset="8">
        <template #reference>
          <div class="navbar-action" title="主题色">
            <Icon icon="mdi:palette-swatch" width="18" />
          </div>
        </template>
        <div class="color-grid-popover">
          <div class="color-grid-title">主题色</div>
          <div class="color-grid">
            <div
              v-for="color in settingsStore.presetColors"
              :key="color"
              class="color-dot"
              :class="{ 'is-active': settingsStore.themeColor === color }"
              :style="{ background: color }"
              @click="handleColorChange(color)"
            >
              <svg v-if="settingsStore.themeColor === color" viewBox="0 0 24 24" width="12" height="12" fill="none" stroke="#fff" stroke-width="3"><path d="M20 6L9 17l-5-5"/></svg>
            </div>
          </div>
          <div class="custom-color-row">
            <span class="custom-label">自定义</span>
            <input
              type="color"
              :value="settingsStore.themeColor"
              class="custom-picker"
              @change="handleColorChange(($event.target as HTMLInputElement).value)"
            />
          </div>
        </div>
      </el-popover>

      <div class="navbar-action" @click="toggleThemeMode" :title="settingsStore.themeMode === 'dark' ? '切换浅色模式' : '切换暗黑模式'">
        <Icon :icon="settingsStore.themeMode === 'dark' ? 'mdi:white-balance-sunny' : 'mdi:moon-waning-crescent'" width="18" />
      </div>

      <div
        class="navbar-action"
        :class="{ 'is-toggled': settingsStore.showWatermark }"
        @click="toggleWatermark"
        :title="settingsStore.showWatermark ? '关闭水印' : '开启水印'"
      >
        <Icon icon="mdi:watermark" width="18" />
      </div>

      <div class="navbar-action" @click="toggleFullscreen" :title="isFullscreen ? '退出全屏' : '全屏'">
        <Icon :icon="isFullscreen ? 'mdi:fullscreen-exit' : 'mdi:fullscreen'" width="18" />
      </div>

      <div class="navbar-action" @click="openSettings" title="主题设置">
        <Icon icon="mdi:tune" width="18" />
      </div>

      <div class="navbar-user" @click="goProfile" title="个人中心">
        <div class="user-avatar">
          {{ userStore.realName.charAt(0) }}
        </div>
        <span class="user-name">{{ userStore.realName }}</span>
      </div>

      <div class="navbar-action logout-action" @click="handleLogout" title="退出登录">
        <Icon icon="mdi:logout" width="18" />
      </div>
    </div>
  </div>
</template>

<style scoped>
.navbar {
  height: 50px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 16px;
  background: #fff;
  border-bottom: 1px solid #e5e7eb;
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.04);
  transition: background-color 0.3s, border-color 0.3s;
  flex-shrink: 0;
  z-index: 100;
}

html.dark .navbar {
  background: #1f1f1f;
  border-color: #333;
}

.navbar-left {
  display: flex;
  align-items: center;
  gap: 4px;
  flex: 1;
  min-width: 0;
}

.navbar-right {
  display: flex;
  align-items: center;
  gap: 2px;
  flex-shrink: 0;
}

.navbar-brand {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-right: 8px;
  white-space: nowrap;
}

.brand-name {
  font-size: 16px;
  font-weight: 600;
  color: #1f2937;
  letter-spacing: 0.5px;
}

html.dark .brand-name {
  color: #e5e5e5;
}

.collapse-trigger {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 36px;
  height: 36px;
  border-radius: 6px;
  cursor: pointer;
  color: #6b7280;
  transition: all 0.2s;
  flex-shrink: 0;
}

.collapse-trigger:hover {
  background: #f3f4f6;
  color: var(--el-color-primary);
}

html.dark .collapse-trigger {
  color: #9ca3af;
}

html.dark .collapse-trigger:hover {
  background: #374151;
}

.navbar-action {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 36px;
  height: 36px;
  border-radius: 6px;
  cursor: pointer;
  color: #6b7280;
  transition: all 0.2s;
}

.navbar-action:hover {
  background: #f3f4f6;
  color: var(--el-color-primary);
}

.navbar-action.is-toggled {
  color: var(--el-color-primary);
}

html.dark .navbar-action {
  color: #9ca3af;
}

html.dark .navbar-action:hover {
  background: #374151;
}

html.dark .navbar-action.is-toggled {
  color: var(--el-color-primary);
}

.logout-action:hover {
  color: #ef4444 !important;
}

.navbar-user {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 4px 10px 4px 4px;
  border-radius: 8px;
  cursor: pointer;
  transition: all 0.2s;
  margin-right: 4px;
  white-space: nowrap;
}

.navbar-user:hover {
  background: #f3f4f6;
}

html.dark .navbar-user:hover {
  background: #374151;
}

.user-avatar {
  width: 32px;
  height: 32px;
  border-radius: 50%;
  background: linear-gradient(135deg, var(--el-color-primary), var(--el-color-primary));
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 14px;
  font-weight: 600;
  flex-shrink: 0;
}

.user-name {
  font-size: 13px;
  color: #374151;
  font-weight: 500;
}

html.dark .user-name {
  color: #d1d5db;
}

.color-grid-popover {
  padding: 8px;
}

.color-grid-title {
  font-size: 13px;
  font-weight: 600;
  color: #374151;
  margin-bottom: 10px;
}

html.dark .color-grid-title {
  color: #d1d5db;
}

.color-grid {
  display: grid;
  grid-template-columns: repeat(8, 1fr);
  gap: 8px;
  margin-bottom: 10px;
}

.color-dot {
  aspect-ratio: 1;
  width: 100%;
  border-radius: 6px;
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  transition: transform 0.15s;
  border: 2px solid transparent;
  box-sizing: border-box;
}

.color-dot:hover {
  transform: scale(1.15);
}

.color-dot.is-active {
  outline: 2px solid currentColor;
  outline-offset: 2px;
}

.custom-color-row {
  display: flex;
  align-items: center;
  gap: 8px;
}

.custom-label {
  font-size: 12px;
  color: #6b7280;
}

.custom-picker {
  width: 32px;
  height: 24px;
  border: 1px solid #d1d5db;
  border-radius: 4px;
  cursor: pointer;
  padding: 0;
}

.navbar-top-menu {
  display: flex;
  align-items: center;
  gap: 2px;
  margin-left: 8px;
}

.top-menu-item {
  display: flex;
  align-items: center;
  gap: 4px;
  height: 50px;
  padding: 0 14px;
  font-size: 13px;
  font-weight: 500;
  color: #4b5563;
  cursor: pointer;
  transition: all 0.2s;
  border-bottom: 2px solid transparent;
  white-space: nowrap;
}

html.dark .top-menu-item {
  color: #d1d5db;
}

.top-menu-item:hover {
  color: var(--el-color-primary);
}

.top-menu-item.is-active {
  color: var(--el-color-primary);
  border-bottom-color: var(--el-color-primary);
}

.arrow-icon {
  opacity: 0.5;
  transition: transform 0.2s;
}

.top-submenu {
  padding: 4px 0;
}

.top-submenu-item {
  padding: 8px 16px;
  font-size: 13px;
  color: #4b5563;
  cursor: pointer;
  transition: all 0.15s;
  border-radius: 4px;
  margin: 2px 4px;
}

html.dark .top-submenu-item {
  color: #d1d5db;
}

.top-submenu-item:hover {
  background: #f3f4f6;
  color: var(--el-color-primary);
}

html.dark .top-submenu-item:hover {
  background: #374151;
}

.top-submenu-item.is-active {
  color: var(--el-color-primary);
  font-weight: 600;
}
</style>
