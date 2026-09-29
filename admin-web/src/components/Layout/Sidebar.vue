<script setup lang="ts">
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

const isCollapsed = computed<boolean>(() => settingsStore.sidebarCollapsed)

/**
 * 侧栏菜单**只来自权限 store** —— 即 `ADMIN_MENU` 按当前角色过滤后的结果。
 *
 * ⚠️ 原实现在 `menus` 为空时回落到一份**硬编码的框架菜单**（首页 / 工作台 / 示例页面 /
 * 个人中心 / 图标库）。那会产生两个问题：
 * 1. 把「菜单尚未加载」与「该角色没有任何管理菜单」混为一谈；
 * 2. 只有 `CUSTOMER` 之类**无管理权限**的账号登录时，会显示一份与当前 IA 完全不符、
 *    点进去也只是框架示例页的菜单 —— 属于"看起来能用"的假菜单。
 *
 * 现在如实处理：没有可显示的菜单就渲染空态说明（见模板 `.nav-empty`）。
 */
const menuList = computed<NavMenuItem[]>(() => permissionStore.menus)

/** 侧栏没有任何可显示的菜单项（账号无管理权限，或角色尚未加载到） */
const hasNoMenu = computed<boolean>(() => menuList.value.length === 0)

const activeMenu = computed<string>(() => route.path)

function visibleChildren(item: NavMenuItem): NavMenuItem[] {
  return (item.children ?? []).filter(child => !child.meta?.hidden && hasPermission(child))
}

/**
 * 重复 path 的「归属者」表：同一次只让**按渲染顺序第一个**出现的菜单项高亮。
 *
 * 背景：`平台治理 → 用户与角色` 与 `系统管理 → 用户角色` 都指向
 * `/system/user-roles`（原型 IA 与框架 IA 重叠，见 config/admin-menu.ts 注释），
 * 而菜单项只有 path 没有 name，无法靠路由名区分，导致 `activeMenu === child.path`
 * 让两条同时高亮。
 *
 * 取值：key = 子项 path，value = 该 path 第一个出现处所属**父级 path**
 * （顶级叶子项用 `''` 表示「自身」，与分组顶级的 path 天然不冲突）。
 * 非重复 path 的归属者恒为它唯一出现的那个父级，因此其它菜单项的高亮行为
 * 与改动前完全一致；只有重复 path 会被压到一条。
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

function hasPermission(item: NavMenuItem) {
  if (!item.permission) return true
  return permissionStore.hasPermission(item.permission)
}

function handleMenuClick(item: NavMenuItem) {
  if (item.path) {
    router.push(item.path)
  }
}
</script>

<template>
  <!-- 原型 .admin-side：深色侧栏，分组标题 + 扁平链接 -->
  <aside class="admin-side" :class="{ 'is-collapsed': isCollapsed }">
    <a
      class="logo"
      href="/home"
      :title="settingsStore.systemName"
      @click.prevent="handleMenuClick({ path: '/home', title: '首页' })"
    >
      <span v-show="!isCollapsed">{{ settingsStore.systemName }}</span>
      <span v-show="isCollapsed">智</span>
    </a>

    <nav>
      <!-- 无任何可显示菜单时的空态：如实说明，而不是回落一份与当前 IA 不符的框架菜单 -->
      <p v-if="hasNoMenu && !isCollapsed" class="nav-empty">
        当前账号没有可用的管理菜单
      </p>

      <template v-for="item in menuList" :key="item.path">
        <!-- 有子节点的顶级项 = 原型的 .nav-group 分组标题 + 扁平子链接 -->
        <template v-if="item.children && visibleChildren(item).length > 0">
          <p v-show="!isCollapsed" class="nav-group">{{ item.title }}</p>
          <a
            v-for="child in item.children"
            v-show="!child.meta?.hidden && hasPermission(child)"
            :key="child.path"
            :href="child.path"
            :class="{ active: activeMenu === child.path && pathOwner[child.path] === item.path }"
            :title="child.title"
            @click.prevent="handleMenuClick(child)"
          >
            <Icon v-if="child.icon" :icon="child.icon" width="18" class="nav-icon" />
            <span v-show="!isCollapsed">{{ child.title }}</span>
          </a>
        </template>

        <!-- 无子节点的顶级项 = 直接一条链接（原型里「工作台」即此形态） -->
        <a
          v-else-if="!item.meta?.hidden && !item.children && hasPermission(item)"
          :key="`${item.path}-leaf`"
          :href="item.path"
          :class="{ active: activeMenu === item.path && pathOwner[item.path] === '' }"
          :title="item.title"
          @click.prevent="handleMenuClick(item)"
        >
          <Icon v-if="item.icon" :icon="item.icon" width="18" class="nav-icon" />
          <span v-show="!isCollapsed">{{ item.title }}</span>
        </a>
      </template>
    </nav>
  </aside>
</template>
