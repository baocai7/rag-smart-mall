/**
 * 管理端 History 路由与会话恢复守卫。
 * 菜单可见性和路由放行均是前端交互控制，服务端接口仍需独立认证与授权。
 */
import { createRouter, createWebHistory } from 'vue-router';
import { routes } from './routes';
import { useUserStore } from '@/stores/user';
import { usePermissionStore } from '@/stores/permission';
import type { UserInfo } from '@/stores/user';

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes
});

/** 路由守卫仅根据 requiresAuth 与本地 token 放行，并补装角色菜单；不校验 token 签名或逐页权限。 */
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
    // 尝试装载权限；失败可由 permission store 恢复持久化角色菜单，返回 false 也不会阻止此处放行。
    await usePermissionStore().loadFromServer();
    next();
  } catch (error) {
    console.error('恢复登录状态失败:', error);
    next({ name: 'Login' });
  }
});

export default router;
