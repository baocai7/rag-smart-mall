<script setup lang="ts">
/**
 * 左侧导航菜单栏组件（Sidebar）。
 * 展示系统 Logo、分组/独立权限菜单及折叠控制，支持折叠状态下悬浮 Tooltip 提示与同一路由仅高亮首个归属分组。
 */
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Icon } from '@iconify/vue'
import { useSettingsStore } from '@/stores/settings'
import { usePermissionStore } from '@/stores/permission'
import type { NavMenuItem } from '@/types/menu'

const route = useRoute()
const router = useRouter()
const settingsStore = useSettingsStore()
const permissionStore = usePermissionStore()

/** 侧边栏是否处于折叠状态 */
const isCollapsed = computed<boolean>(() => settingsStore.sidebarCollapsed)

/**
 * 侧栏菜单只来自权限 store —— 即 ADMIN_MENU 按当前角色过滤后的结果。
 */
const menuList = computed<NavMenuItem[]>(() => permissionStore.menus)

/** 侧栏没有任何可显示的菜单项（账号无管理权限，或角色尚未加载到） */
const hasNoMenu = computed<boolean>(() => menuList.value.length === 0)

/** 当前激活的路由路径 */
const activeMenu = computed<string>(() => route.path)

/**
 * 过滤出某个分组菜单下可见且当前账号有权限访问的子菜单列表。
 * @param item 分组菜单项
 */
function visibleChildren(item: NavMenuItem): NavMenuItem[] {
  return (item.children ?? []).filter(child => !child.meta?.hidden && hasPermission(child))
}

/**
 * 记录每个子菜单路径首次归属的父分组路径，避免同一路径在多分组下重复高亮。
 */
const pathOwner = computed<Record<string, string>>(() => {
  const owner: Record<string, string> = {}

  for (const item of menuList.value) {
    const children = visibleChildren(item)

    if (item.children && children.length > 0) {
      for (const child of children) {
        if (!(child.path in owner)) owner[child.path] = item.path
      }
    } else if (!item.meta?.hidden && !item.children && hasPermission(item)) {
      if (!(item.path in owner)) owner[item.path] = ''
    }
  }

  return owner
})

/**
 * 校验当前账号是否拥有指定菜单项所需权限。
 * @param item 菜单项配置
 */
function hasPermission(item: NavMenuItem) {
  if (!item.permission) return true
  return permissionStore.hasPermission(item.permission)
}

/**
 * 点击菜单项或 Logo 时跳转到对应路由。
 * @param item 目标菜单项
 */
function handleMenuClick(item: NavMenuItem) {
  if (item.path) {
    router.push(item.path)
  }
}
</script>

<template>
  <aside class="admin-side" :class="{ 'is-collapsed': isCollapsed }">
    <!-- 顶部 Logo 栏 -->
    <div class="logo-wrapper">
      <a
        class="logo"
        href="/home"
        :title="settingsStore.systemName"
        @click.prevent="handleMenuClick({ path: '/home', title: '首页' })"
      >
        <span class="logo-badge">智</span>
        <span v-show="!isCollapsed" class="logo-title">{{ settingsStore.systemName }}</span>
      </a>
      <div
        v-show="!isCollapsed"
        class="logo-collapse-btn"
        @click="settingsStore.toggleSidebar"
        title="收起侧边栏"
      >
        <Icon icon="mdi:menu-open" width="18" />
      </div>
    </div>

    <!-- 菜单主滚动区 -->
    <nav class="sidebar-nav">
      <p v-if="hasNoMenu && !isCollapsed" class="nav-empty">
        当前账号没有可用的管理菜单
      </p>

      <template v-for="item in menuList" :key="item.path">
        <!-- 分组标题（折叠时隐藏） -->
        <template v-if="item.children && visibleChildren(item).length > 0">
          <p v-show="!isCollapsed" class="nav-group">{{ item.title }}</p>
          <div v-show="isCollapsed" class="nav-group-divider" :title="item.title"></div>

          <el-tooltip
            v-for="child in item.children"
            :key="child.path"
            :content="child.title"
            placement="right"
            :disabled="!isCollapsed"
            :show-after="100"
          >
            <a
              v-show="!child.meta?.hidden && hasPermission(child)"
              :href="child.path"
              :class="{ active: activeMenu === child.path && pathOwner[child.path] === item.path }"
              @click.prevent="handleMenuClick(child)"
            >
              <Icon v-if="child.icon" :icon="child.icon" width="18" class="nav-icon" />
              <span v-show="!isCollapsed" class="nav-text">{{ child.title }}</span>
            </a>
          </el-tooltip>
        </template>

        <!-- 顶级独立链接（如工作台） -->
        <el-tooltip
          v-else-if="!item.meta?.hidden && !item.children && hasPermission(item)"
          :key="`${item.path}-leaf`"
          :content="item.title"
          placement="right"
          :disabled="!isCollapsed"
          :show-after="100"
        >
          <a
            :href="item.path"
            :class="{ active: activeMenu === item.path && pathOwner[item.path] === '' }"
            @click.prevent="handleMenuClick(item)"
          >
            <Icon v-if="item.icon" :icon="item.icon" width="18" class="nav-icon" />
            <span v-show="!isCollapsed" class="nav-text">{{ item.title }}</span>
          </a>
        </el-tooltip>
      </template>
    </nav>

    <!-- 底部固定折叠操作条 -->
    <div
      class="sidebar-collapse-bar"
      @click="settingsStore.toggleSidebar"
      :title="isCollapsed ? '展开侧边栏' : '收起侧边栏'"
    >
      <el-tooltip :content="isCollapsed ? '展开侧边栏' : '收起侧边栏'" placement="right" :disabled="!isCollapsed">
        <div class="collapse-inner">
          <Icon :icon="isCollapsed ? 'mdi:chevron-double-right' : 'mdi:chevron-double-left'" width="18" class="collapse-icon" />
          <span v-show="!isCollapsed" class="collapse-text">收起侧边栏</span>
        </div>
      </el-tooltip>
    </div>
  </aside>
</template>

<style scoped>
.logo-wrapper {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 4px 6px 16px;
  border-bottom: 1px solid var(--admin-side-border);
  margin-bottom: 12px;
  flex-shrink: 0;
}

.logo {
  display: flex;
  align-items: center;
  gap: 10px;
  text-decoration: none;
  color: var(--admin-side-ink-strong);
  font-size: 16px;
  font-weight: 650;
  white-space: nowrap;
  overflow: hidden;
  transition: color 0.2s ease;
}

.logo-badge {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  background: var(--cta, #0071e3);
  color: #ffffff;
  font-weight: 700;
  font-size: 15px;
  border-radius: 8px;
  flex-shrink: 0;
  box-shadow: 0 2px 6px rgba(var(--el-color-primary-rgb, 0, 113, 227), 0.25);
  transition: background-color 0.2s ease, box-shadow 0.2s ease;
}

.logo-title {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.logo-collapse-btn {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  border-radius: 6px;
  color: var(--admin-side-group);
  cursor: pointer;
  transition: all 0.15s ease;
}

.logo-collapse-btn:hover {
  color: var(--admin-side-hover-ink, var(--admin-side-ink-strong));
  background: var(--admin-side-hover-bg);
}

.sidebar-nav {
  flex: 1;
  overflow-y: auto;
  overflow-x: hidden;
  padding-right: 2px;
}

.sidebar-nav::-webkit-scrollbar {
  width: 4px;
}

.sidebar-nav::-webkit-scrollbar-thumb {
  background: transparent;
  border-radius: 4px;
}

.sidebar-nav:hover::-webkit-scrollbar-thumb {
  background: var(--admin-side-border);
}

.nav-group-divider {
  height: 1px;
  background: var(--admin-side-border);
  margin: 10px 4px;
  opacity: 0.6;
}

.nav-text {
  flex: 1;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.sidebar-collapse-bar {
  display: flex;
  align-items: center;
  padding: 10px 8px;
  margin-top: 8px;
  border-top: 1px solid var(--admin-side-border);
  cursor: pointer;
  border-radius: 6px;
  color: var(--admin-side-group);
  transition: all 0.15s ease;
  flex-shrink: 0;
}

.sidebar-collapse-bar:hover {
  color: var(--admin-side-hover-ink, var(--admin-side-ink-strong));
  background: var(--admin-side-hover-bg);
}

.collapse-inner {
  display: flex;
  align-items: center;
  gap: 10px;
  width: 100%;
}

.collapse-icon {
  flex-shrink: 0;
}

.collapse-text {
  font-size: 13px;
  font-weight: 500;
  white-space: nowrap;
}

.admin-side.is-collapsed .logo-wrapper {
  justify-content: center;
  padding: 4px 0 16px;
}

.admin-side.is-collapsed .collapse-inner {
  justify-content: center;
}
</style>
