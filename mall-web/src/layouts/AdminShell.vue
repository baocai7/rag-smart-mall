<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  Fold,
  Expand,
  SwitchButton,
  Monitor,
} from '@element-plus/icons-vue'
import { useAuthStore } from '@/stores/auth'
import { adminMenu } from '@/config/admin-menu'
import type { AdminRole, MenuItem } from '@/types/auth'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const collapsed = ref(false)

function allowed(item: MenuItem) {
  return auth.hasAdminRole(...(item.roles as AdminRole[]))
}

const menus = computed(() =>
  adminMenu
    .filter(allowed)
    .map((m) => ({
      ...m,
      children: m.children?.filter(allowed),
    })),
)

const health = [
  { name: 'MySQL', ok: true },
  { name: 'ES', ok: true },
  { name: 'Model API', ok: true },
  { name: 'MCP', ok: false },
]

const active = computed(() => route.path)

function logout() {
  auth.logoutAdmin()
  router.replace('/admin/login')
}

function goPortal() {
  window.open('/', '_blank')
}
</script>

<template>
  <div class="admin-shell" :class="{ 'admin-shell--collapsed': collapsed }">
    <aside class="admin-side">
      <div class="admin-side__brand">
        <span class="admin-side__mark" aria-hidden="true" />
        <strong>智购</strong>
        <span v-if="!collapsed">运营台</span>
      </div>
      <el-menu
        :default-active="active"
        :collapse="collapsed"
        router
        class="admin-side__menu"
      >
        <template v-for="item in menus" :key="item.path">
          <el-sub-menu v-if="item.children?.length" :index="item.path">
            <template #title>
              <span>{{ item.title }}</span>
            </template>
            <el-menu-item
              v-for="child in item.children"
              :key="child.path"
              :index="child.path"
            >
              {{ child.title }}
            </el-menu-item>
          </el-sub-menu>
          <el-menu-item v-else :index="item.path">{{ item.title }}</el-menu-item>
        </template>
      </el-menu>
    </aside>

    <div class="admin-main">
      <header class="admin-top">
        <div class="admin-top__left">
          <el-button
            text
            :icon="collapsed ? Expand : Fold"
            aria-label="折叠侧栏"
            title="折叠侧栏"
            @click="collapsed = !collapsed"
          />
          <el-breadcrumb separator="/">
            <el-breadcrumb-item :to="{ path: '/admin' }">工作台</el-breadcrumb-item>
            <el-breadcrumb-item v-if="route.meta.pageTitle">
              {{ route.meta.pageTitle }}
            </el-breadcrumb-item>
          </el-breadcrumb>
        </div>
        <div class="admin-top__right">
          <div class="health" title="依赖健康（演示）">
            <span
              v-for="h in health"
              :key="h.name"
              class="health__dot"
              :class="h.ok ? 'is-ok' : 'is-bad'"
            >
              {{ h.name }}
            </span>
          </div>
          <el-button text :icon="Monitor" @click="goPortal">前台</el-button>
          <span class="typo-caption user">{{ auth.adminUser?.displayName }}</span>
          <el-button text type="danger" :icon="SwitchButton" @click="logout">退出</el-button>
        </div>
      </header>

      <section class="admin-content">
        <RouterView />
      </section>
    </div>
  </div>
</template>

<style scoped>
.admin-shell {
  --side-w: 240px;
  min-height: 100vh;
  display: grid;
  grid-template-columns: var(--side-w) 1fr;
  background: var(--bg-page);
}

.admin-shell--collapsed {
  --side-w: 64px;
}

.admin-side {
  background: var(--brand-deep);
  color: #fff;
  min-height: 100vh;
  border-right: 1px solid rgba(255, 255, 255, 0.08);
  position: relative;
  z-index: 2;
}

.admin-side__brand {
  height: 56px;
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 0 16px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.12);
}

.admin-side__mark {
  width: 4px;
  height: 22px;
  background: var(--action);
  border-radius: 3px;
}

.admin-side__brand strong {
  font-family: var(--font-display);
  color: #fff;
  font-size: 20px;
  font-weight: 800;
}

.admin-side__brand span {
  color: rgba(255, 255, 255, 0.55);
  font-family: var(--font-sans);
  font-size: 11px;
  font-weight: 700;
}

.admin-side__menu {
  border-right: 0;
  background: transparent;
}

.admin-side__menu:not(.el-menu--collapse) {
  width: 240px;
}

.admin-side :deep(.el-menu) {
  background: transparent;
  border-right: 0;
}

.admin-side :deep(.el-menu-item),
.admin-side :deep(.el-sub-menu__title) {
  color: rgba(255, 255, 255, 0.72);
  border-radius: 6px;
  margin: 2px 8px;
}

.admin-side :deep(.el-menu-item:hover),
.admin-side :deep(.el-sub-menu__title:hover) {
  background: rgba(255, 255, 255, 0.06) !important;
  color: #fff;
}

.admin-side :deep(.el-menu-item.is-active) {
  background: rgba(255, 255, 255, 0.1) !important;
  color: #fff;
  box-shadow: inset 3px 0 0 var(--action);
}

.admin-top {
  min-height: 62px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 24px;
  background: var(--bg-surface);
  border-bottom: 1px solid var(--border);
  box-shadow: var(--shadow-sm);
}

.admin-top__left,
.admin-top__right {
  display: flex;
  align-items: center;
  gap: 12px;
}

.health {
  display: flex;
  gap: 8px;
}

.health__dot {
  font-size: 11px;
  font-family: var(--font-sans);
  font-weight: 700;
  padding: 2px 8px;
  border-radius: var(--radius-md);
  border: 1px solid var(--border);
  background: var(--bg-muted);
}

.health__dot.is-ok {
  color: var(--success);
  border-color: var(--success);
  background: #e5f6ec;
}

.health__dot.is-bad {
  color: var(--warning);
  border-color: var(--warning);
  background: #fff3d6;
}

.user {
  color: var(--ink-secondary);
  font-family: var(--font-sans);
  font-size: 12px;
}

.admin-content {
  padding: 24px 28px 48px;
}

@media (max-width: 900px) {
  .admin-shell {
    display: block;
  }

  .admin-side {
    min-height: auto;
    position: sticky;
    top: 0;
  }

  .admin-side__brand {
    height: 48px;
  }

  .admin-side__menu:not(.el-menu--collapse) {
    width: 100%;
  }

  .admin-side :deep(.el-menu) {
    display: flex;
    width: 100%;
    overflow-x: auto;
  }

  .admin-side :deep(.el-menu-item),
  .admin-side :deep(.el-sub-menu__title) {
    flex: 0 0 auto;
    white-space: nowrap;
  }

  .admin-side :deep(.el-sub-menu) {
    flex: 0 0 auto;
  }

  .admin-top {
    min-height: 58px;
    padding: 8px 14px;
    flex-wrap: wrap;
    gap: 8px;
  }

  .admin-top__right {
    margin-left: auto;
  }

  .health,
  .admin-top .user {
    display: none;
  }

  .admin-content {
    padding: 18px 16px 36px;
  }
}
</style>
