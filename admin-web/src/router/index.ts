import { createRouter, createWebHistory } from 'vue-router';
import { routes } from './routes';
import { useUserStore } from '@/stores/user';
import { usePermissionStore } from '@/stores/permission';
import type { UserInfo } from '@/stores/user';

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes
});

router.beforeEach(async (to, _from, next) => {
  const userStore = useUserStore();
  const requiresAuth = to.meta.requiresAuth;

  if (!requiresAuth) {
    next();
    return;
  }

  // 已登录（含本次会话内刚登录）：必要时补装菜单
  if (userStore.isLoggedIn) {
    const permissionStore = usePermissionStore();
    if (!permissionStore.loaded) {
      await permissionStore.loadFromServer();
    }
    next();
    return;
  }

  // 从 localStorage 恢复登录态（刷新页面的场景）
  const token = localStorage.getItem('token');
  const userInfoStr = localStorage.getItem('userInfo');

  if (!token) {
    next({ name: 'Login' });
    return;
  }

  try {
    userStore.setToken(token);
    if (userInfoStr) {
      userStore.setUserInfo(JSON.parse(userInfoStr) as UserInfo);
    }
    // 恢复会话后装载角色与菜单；失败时保留空菜单，UI 回落到 defaultMenus
    await usePermissionStore().loadFromServer();
    next();
  } catch (error) {
    console.error('恢复登录状态失败:', error);
    next({ name: 'Login' });
  }
});

export default router;
