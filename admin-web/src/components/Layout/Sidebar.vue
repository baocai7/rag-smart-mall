<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Icon } from '@iconify/vue'
import { useSettingsStore } from '@/stores/settings'
import { usePermissionStore } from '@/stores/permission'
import type { NavMenuItem } from '@/types/menu'

const route = useRoute()
const router = useRouter()
const settingsStore = useSettingsStore()
const permissionStore = usePermissionStore()

const isCollapsed = computed<boolean>(() => settingsStore.sidebarCollapsed)

const expandedMenus = ref<Set<string>>(new Set(
  JSON.parse(localStorage.getItem('expanded-menus') || '[]') as string[]
))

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
      { path: '/demo/form', title: '基础表单', icon: 'mdi:form-select' },
      { path: '/demo/advanced-form', title: '高级表单', icon: 'mdi:form-dropdown' }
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

const activeMenu = computed<string>(() => route.path)

function hasChildrenVisible(children: NavMenuItem[]) {
  return children.some(child => !child.meta?.hidden && hasPermission(child))
}

function hasPermission(item: NavMenuItem) {
  if (!item.permission) return true
  return permissionStore.hasPermission(item.permission)
}

function isExpanded(path: string) {
  return expandedMenus.value.has(path)
}

function isParentActive(item: NavMenuItem) {
  if (!item.children) return false
  return item.children.some(child => activeMenu.value === child.path)
}

function handleParentClick(item: NavMenuItem) {
  if (isCollapsed.value) return
  const set = new Set(expandedMenus.value)
  if (set.has(item.path)) {
    set.delete(item.path)
  } else {
    set.add(item.path)
  }
  expandedMenus.value = set
  localStorage.setItem('expanded-menus', JSON.stringify([...set]))
}

function handleMenuClick(item: NavMenuItem) {
  if (item.path) {
    router.push(item.path)
  }
}

watch(() => route.path, (path) => {
  const set = new Set(expandedMenus.value)
  let changed = false
  for (const item of menuList.value) {
    if (item.children) {
      const hasActive = item.children.some(c => c.path === path)
      if (hasActive && !set.has(item.path)) {
        set.add(item.path)
        changed = true
      }
    }
  }
  if (changed) {
    expandedMenus.value = set
    localStorage.setItem('expanded-menus', JSON.stringify([...set]))
  }
}, { immediate: true })
</script>

<template>
  <div
    class="sidebar"
    :class="{
      'sidebar-collapsed': isCollapsed,
      'sidebar-light': settingsStore.menuStyle === 'light',
      'sidebar-dark': settingsStore.menuStyle === 'dark'
    }"
  >
    <div class="sidebar-logo">
      <div class="logo-icon">
        <svg viewBox="0 0 24 24" width="24" height="24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round">
          <polyline points="16 18 22 12 16 6" />
          <polyline points="8 6 2 12 8 18" />
        </svg>
      </div>
      <span v-show="!isCollapsed" class="logo-text">{{ settingsStore.systemName }}</span>
    </div>

    <div class="sidebar-menu">
      <template v-for="item in menuList" :key="item.path">
        <template v-if="item.children && hasChildrenVisible(item.children)">
          <div
            class="menu-submenu-title"
            :class="{
              'is-expanded': isExpanded(item.path),
              'is-parent-active': isParentActive(item)
            }"
            @click="handleParentClick(item)"
            :title="isCollapsed ? item.title : ''"
          >
            <Icon :icon="item.icon ?? ''" width="18" class="menu-icon" />
            <span v-show="!isCollapsed" class="menu-title">{{ item.title }}</span>
            <Icon
              v-show="!isCollapsed"
              icon="mdi:chevron-down"
              width="14"
              class="menu-arrow"
              :class="{ rotated: isExpanded(item.path) }"
            />
          </div>

          <div
            v-show="!isCollapsed && isExpanded(item.path)"
            class="menu-children"
          >
            <div
              v-for="child in item.children"
              :key="child.path"
              v-show="!child.meta?.hidden && hasPermission(child)"
              class="menu-item"
              :class="{ 'is-active': activeMenu === child.path }"
              @click="handleMenuClick(child)"
            >
              <span class="menu-child-dot"></span>
              <span class="menu-title">{{ child.title }}</span>
            </div>
          </div>
        </template>

        <div
          v-else-if="!item.meta?.hidden && !item.children && hasPermission(item)"
          class="menu-item menu-item-single"
          :class="{ 'is-active': activeMenu === item.path }"
          @click="handleMenuClick(item)"
          :title="isCollapsed ? item.title : ''"
        >
          <Icon :icon="item.icon ?? ''" width="18" class="menu-icon" />
          <span v-show="!isCollapsed" class="menu-title">{{ item.title }}</span>
        </div>
      </template>
    </div>
  </div>
</template>

<style scoped>
.sidebar {
  width: 220px;
  height: 100%;
  display: flex;
  flex-direction: column;
  transition: width 0.3s ease;
  overflow: hidden;
  border-right: 1px solid #e5e7eb;
}

.sidebar-dark {
  background: #111827;
  border-color: #1f2937;
}

.sidebar-light {
  background: #fff;
  border-color: #e5e7eb;
}

.sidebar-collapsed {
  width: 64px;
}

.sidebar-logo {
  height: 50px;
  display: flex;
  align-items: center;
  padding: 0 16px;
  gap: 10px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.08);
}

.sidebar-light .sidebar-logo {
  border-color: #f3f4f6;
}

.sidebar-collapsed .sidebar-logo {
  justify-content: center;
  padding: 0;
}

.logo-icon {
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.sidebar-dark .logo-icon {
  color: var(--el-color-primary);
}

.sidebar-light .logo-icon {
  color: var(--el-color-primary);
}

.logo-text {
  font-size: 16px;
  font-weight: 700;
  white-space: nowrap;
  letter-spacing: 0.5px;
}

.sidebar-dark .logo-text {
  color: #fff;
}

.sidebar-light .logo-text {
  color: #1f2937;
}

.sidebar-menu {
  flex: 1;
  overflow-y: auto;
  padding: 8px 0;
}

.sidebar-menu::-webkit-scrollbar {
  width: 4px;
}

.sidebar-menu::-webkit-scrollbar-thumb {
  background: rgba(255, 255, 255, 0.1);
  border-radius: 2px;
}

.menu-submenu-title {
  display: flex;
  align-items: center;
  height: 40px;
  padding: 0 16px;
  margin: 2px 8px;
  border-radius: 6px;
  cursor: pointer;
  transition: all 0.2s;
  gap: 10px;
  user-select: none;
}

.sidebar-dark .menu-submenu-title {
  color: rgba(255, 255, 255, 0.65);
}

.sidebar-light .menu-submenu-title {
  color: #4b5563;
}

.sidebar-dark .menu-submenu-title:hover {
  background: rgba(255, 255, 255, 0.08);
  color: #fff;
}

.sidebar-light .menu-submenu-title:hover {
  background: #f3f4f6;
  color: #1f2937;
}

.menu-submenu-title.is-parent-active {
  color: var(--el-color-primary);
}

.sidebar-dark .menu-submenu-title.is-parent-active {
  color: var(--el-color-primary);
}

.sidebar-collapsed .menu-submenu-title {
  justify-content: center;
  padding: 0;
}

.menu-icon {
  flex-shrink: 0;
}

.menu-title {
  font-size: 13px;
  font-weight: 500;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  flex: 1;
}

.menu-arrow {
  flex-shrink: 0;
  transition: transform 0.25s ease;
  opacity: 0.4;
}

.menu-arrow.rotated {
  transform: rotate(180deg);
}

.menu-children {
  overflow: hidden;
  padding: 0;
}

.menu-item {
  display: flex;
  align-items: center;
  height: 36px;
  padding: 0 20px 0 48px;
  margin: 1px 8px;
  border-radius: 6px;
  cursor: pointer;
  transition: all 0.2s;
  gap: 10px;
}

.sidebar-dark .menu-item {
  color: rgba(255, 255, 255, 0.55);
}

.sidebar-light .menu-item {
  color: #6b7280;
}

.sidebar-dark .menu-item:hover {
  background: rgba(255, 255, 255, 0.06);
  color: #fff;
}

.sidebar-light .menu-item:hover {
  background: #f3f4f6;
  color: #1f2937;
}

.menu-item.is-active {
  background: rgba(var(--el-color-primary-rgb), 0.1) !important;
  color: var(--el-color-primary) !important;
  font-weight: 600;
}

.menu-child-dot {
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: currentColor;
  opacity: 0.3;
  flex-shrink: 0;
  transition: all 0.2s;
}

.menu-item.is-active .menu-child-dot {
  opacity: 1;
  background: var(--el-color-primary);
  width: 6px;
  height: 6px;
}

.menu-item-single {
  padding: 0 20px;
}

.sidebar-collapsed .menu-item-single {
  justify-content: center;
  padding: 0;
}
</style>
