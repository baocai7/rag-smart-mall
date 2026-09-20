<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Expand, Fold, Monitor, SwitchButton } from '@element-plus/icons-vue'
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
    .map((item) => ({
      ...item,
      children: item.children?.filter(allowed),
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
  <div class="admin-shell" :class="{ 'is-collapsed': collapsed }">
    <a class="skip-link" href="#admin-content">跳到工作台内容</a>
    <aside class="admin-side">
      <div class="admin-side__brand">
        <strong>智购</strong>
        <span v-if="!collapsed">运营台</span>
      </div>
      <el-menu :default-active="active" :collapse="collapsed" router class="admin-side__menu">
        <template v-for="item in menus" :key="item.path">
          <el-sub-menu v-if="item.children?.length" :index="item.path">
            <template #title>
              <span>{{ item.title }}</span>
            </template>
            <el-menu-item v-for="child in item.children" :key="child.path" :index="child.path">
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
            <span v-for="item in health" :key="item.name" class="health__dot" :class="item.ok ? 'is-ok' : 'is-bad'">
              {{ item.name }}
            </span>
          </div>
          <el-button text @click="goPortal">
            <el-icon><Monitor /></el-icon>
            前台
          </el-button>
          <span class="user">{{ auth.adminUser?.displayName }}</span>
          <el-button text @click="logout">
            <el-icon><SwitchButton /></el-icon>
            退出
          </el-button>
        </div>
      </header>
      <section id="admin-content" class="admin-content">
        <RouterView />
      </section>
    </div>
  </div>
</template>

<style scoped>
.admin-shell {
  --side-w: var(--admin-side-w);
  min-height: 100vh;
  display: grid;
  grid-template-columns: var(--side-w) 1fr;
  background: var(--bg);
}

.admin-shell.is-collapsed {
  --side-w: 64px;
}

.admin-side {
  min-height: 100vh;
  background: #1d1d1f;
  color: #a1a1a6;
}

.admin-side__brand {
  display: flex;
  height: var(--admin-top-h);
  align-items: center;
  gap: 8px;
  padding: 0 16px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.08);
}

.admin-side__brand strong {
  color: #fff;
  font-size: 15px;
  font-weight: 650;
}

.admin-side__brand span {
  color: #86868b;
  font-size: 12px;
}

.admin-side__menu {
  border-right: 0;
  background: transparent;
}

.admin-side__menu:not(.el-menu--collapse) {
  width: var(--admin-side-w);
}

.admin-side :deep(.el-menu) {
  background: transparent;
  border-right: 0;
}

.admin-side :deep(.el-menu-item),
.admin-side :deep(.el-sub-menu__title) {
  height: 44px;
  margin: 2px 8px;
  border-radius: 8px;
  color: #d2d2d7;
}

.admin-side :deep(.el-menu-item:hover),
.admin-side :deep(.el-sub-menu__title:hover) {
  background: rgba(255, 255, 255, 0.06) !important;
  color: #fff;
}

.admin-side :deep(.el-menu-item.is-active) {
  background: rgba(0, 113, 227, 0.18) !important;
  color: #fff;
  box-shadow: inset 3px 0 0 var(--cta);
}

.admin-top {
  display: flex;
  min-height: var(--admin-top-h);
  align-items: center;
  justify-content: space-between;
  padding: 0 20px;
  background: var(--surface);
  border-bottom: 1px solid var(--line);
}

.admin-top__left,
.admin-top__right {
  display: flex;
  align-items: center;
  gap: 12px;
}

.admin-top :deep(.el-button) {
  min-height: var(--tap-size);
}

.health {
  display: flex;
  gap: 8px;
}

.health__dot {
  padding: 2px 8px;
  border-radius: 980px;
  background: var(--bg);
  color: var(--ink-2);
  font-size: 11px;
  font-weight: 600;
}

.health__dot.is-ok {
  color: var(--success);
  background: var(--success-soft);
}

.health__dot.is-bad {
  color: var(--warning);
  background: var(--warning-soft);
}

.user {
  color: var(--ink-2);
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
    z-index: 4;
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

  .health,
  .user {
    display: none;
  }

  .admin-content {
    padding: 18px 16px 36px;
  }
}
</style>
