<script setup lang="ts">
/**
 * 顶部导航工具栏组件（Navbar）。
 * 左侧根据布局模式渲染折叠按钮与面包屑或顶部横向菜单；右侧提供主题色切换、暗黑模式、水印、全屏、设置抽屉、个人中心与退出登录操作。
 */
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

/** 权限菜单为空时的兜底默认菜单配置 */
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

/** 顶部菜单列表：优先取权限 Store 过滤结果，否则回退到 defaultMenus */
const menuList = computed<NavMenuItem[]>(() => permissionStore.menus.length > 0 ? permissionStore.menus : defaultMenus)

/** 是否为顶部横向菜单布局 */
const isTopLayout = computed<boolean>(() => settingsStore.layoutMode === 'top')
/** 是否为包含侧栏的布局（side 或 mix） */
const isSideLayout = computed<boolean>(() => settingsStore.layoutMode === 'side' || settingsStore.layoutMode === 'mix')

/**
 * 判断当前用户是否具备该菜单项所需权限。
 * @param item 菜单项配置
 */
function hasPermission(item: NavMenuItem) {
  if (!item.permission) return true
  return permissionStore.hasPermission(item.permission)
}

/**
 * 点击顶部菜单项或子菜单项，跳转到目标路径。
 * @param item 菜单项配置
 */
function handleMenuClick(item: NavMenuItem) {
  if (item.path) {
    router.push(item.path)
  }
}

/**
 * 判断指定路径是否为当前激活路由或其父级前缀。
 * @param path 菜单路径
 */
function isMenuActive(path: string) {
  return route.path === path || route.path.startsWith(path + '/')
}

/**
 * 发起浏览器全屏切换并先更新本地标志；此处未等待请求成功，最终状态由 fullscreenchange 同步。
 */
function toggleFullscreen() {
  if (!document.fullscreenElement) {
    document.documentElement.requestFullscreen()
    isFullscreen.value = true
  } else {
    document.exitFullscreen()
    isFullscreen.value = false
  }
}

/**
 * 退出登录：清理用户 Store 会话状态并跳转到登录页。
 */
function handleLogout() {
  userStore.logout()
  router.push('/login')
}

/**
 * 跳转到个人中心页面。
 */
function goProfile() {
  router.push('/profile')
}

/**
 * 切换侧边栏展开/折叠状态。
 */
function toggleSidebar() {
  settingsStore.toggleSidebar()
}

/**
 * 在浅色模式与暗黑模式之间切换并写入设置 Store。
 */
function toggleThemeMode() {
  const next = settingsStore.themeMode === 'dark' ? 'light' : 'dark'
  settingsStore.setThemeMode(next)
}

/**
 * 开关全局页面水印展示状态。
 */
function toggleWatermark() {
  settingsStore.showWatermark = !settingsStore.showWatermark
}

/**
 * 切换系统主题色并应用到设置 Store。
 * @param color 十六进制颜色值
 */
function handleColorChange(color: string) {
  settingsStore.setThemeColor(color)
}

/**
 * 派发 `open-settings` 事件，通知父布局打开系统设置抽屉。
 */
function openSettings() {
  emit('open-settings')
}

// 同步 ESC 等方式引起的全屏变化；该匿名监听当前未配套卸载清理。
document.addEventListener('fullscreenchange', () => {
  isFullscreen.value = !!document.fullscreenElement
})
</script>

<template>
  <!--
    全局工具条：左侧面包屑（顶部菜单布局时改为横向菜单），右侧全局操作。
    原型的页面标题由各页自己的 .admin-top 承担，此处不重复渲染标题。
  -->
  <div class="navbar">
    <div class="navbar-left">
      <el-tooltip
        v-if="isSideLayout"
        :content="settingsStore.sidebarCollapsed ? '展开菜单' : '折叠菜单'"
        placement="bottom"
        :show-after="200"
      >
        <div
          class="navbar-action"
          @click="toggleSidebar"
        >
          <Icon :icon="settingsStore.sidebarCollapsed ? 'mdi:menu' : 'mdi:menu-open'" width="18" />
        </div>
      </el-tooltip>

      <span v-if="isTopLayout" class="navbar-wordmark">{{ settingsStore.systemName }}</span>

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
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  min-height: var(--header-h);
  margin-bottom: 14px;
  flex-shrink: 0;
}

.navbar-left {
  display: flex;
  align-items: center;
  gap: 8px;
  flex: 1;
  min-width: 0;
}

.navbar-right {
  display: flex;
  align-items: center;
  gap: 2px;
  flex-shrink: 0;
}

.navbar-wordmark {
  font-size: var(--fs-small);
  font-weight: 700;
  color: var(--ink);
  white-space: nowrap;
}

.navbar-action {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 34px;
  height: 34px;
  border-radius: var(--r-sm);
  color: var(--muted);
  cursor: pointer;
  transition: background-color 0.15s ease, color 0.15s ease;
}

.navbar-action:hover {
  background: var(--primary-soft);
  color: var(--ink);
}

.navbar-action.is-toggled {
  color: var(--cta);
}

.logout-action:hover {
  background: var(--danger-soft) !important;
  color: var(--danger) !important;
}

.navbar-user {
  display: flex;
  align-items: center;
  gap: 8px;
  height: 34px;
  padding: 0 10px 0 4px;
  margin-left: 4px;
  border-radius: var(--r-pill);
  cursor: pointer;
  white-space: nowrap;
  transition: background-color 0.15s ease;
}

.navbar-user:hover {
  background: var(--primary-soft);
}

.user-avatar {
  width: 26px;
  height: 26px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  background: var(--primary);
  color: var(--on-accent-ink);
  border-radius: 50%;
  font-size: var(--fs-micro);
  font-weight: 700;
}

.user-name {
  font-size: var(--fs-small);
  font-weight: 500;
  color: var(--ink-2);
}

.color-grid-popover {
  padding: 4px;
}

.color-grid-title {
  margin-bottom: 10px;
  font-size: var(--fs-small);
  font-weight: 700;
  color: var(--ink-2);
}

.color-grid {
  display: grid;
  grid-template-columns: repeat(8, 1fr);
  gap: 8px;
  margin-bottom: 10px;
}

.color-dot {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  aspect-ratio: 1;
  border-radius: var(--r-sm);
  cursor: pointer;
  transition: transform 0.15s;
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
  font-size: var(--fs-small);
  color: var(--muted);
}

.custom-picker {
  width: 32px;
  height: 24px;
  padding: 0;
  border: 1px solid var(--line);
  border-radius: var(--r-sm);
  cursor: pointer;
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
  min-height: var(--header-h);
  padding: 0 14px;
  font-size: var(--fs-small);
  font-weight: 500;
  color: var(--ink-2);
  border-bottom: 2px solid transparent;
  cursor: pointer;
  white-space: nowrap;
  transition: color 0.15s ease, border-color 0.15s ease;
}

.top-menu-item:hover {
  color: var(--cta-dark);
}

.top-menu-item.is-active {
  color: var(--ink);
  font-weight: 700;
  border-bottom-color: var(--ink);
}

.arrow-icon {
  opacity: 0.5;
}

.top-submenu {
  padding: 4px 0;
}

.top-submenu-item {
  padding: 8px 12px;
  margin: 2px 4px;
  border-radius: var(--r-sm);
  font-size: var(--fs-small);
  color: var(--ink-2);
  cursor: pointer;
  transition: background-color 0.15s ease, color 0.15s ease;
}

.top-submenu-item:hover {
  background: var(--primary-softer);
  color: var(--cta-dark);
}

.top-submenu-item.is-active {
  color: var(--cta-dark);
  font-weight: 700;
}
</style>
