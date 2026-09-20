import { createRouter, createWebHistory } from 'vue-router';
import { routes } from './routes';
import { useUserStore } from '@/stores/user';
import type { UserInfo } from '@/stores/user';

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes
});

router.beforeEach(async (to, _from, next) => {
  const userStore = useUserStore();
  const requiresAuth = to.meta.requiresAuth;

  if (requiresAuth) {
    if (!userStore.isLoggedIn) {
      const token = localStorage.getItem('token');
      const userInfoStr = localStorage.getItem('userInfo');

      if (token) {
        try {
          userStore.setToken(token);
          if (userInfoStr) {
            userStore.setUserInfo(JSON.parse(userInfoStr) as UserInfo);
          }
          next();
        } catch (error) {
          console.error('恢复登录状态失败:', error);
          next({ name: 'Login' });
        }
      } else {
        next({ name: 'Login' });
      }
    } else {
      next();
    }
  } else {
    next();
  }
});

export default router;
