import type { Router } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { isSafeReturnUrl } from '@/utils/safe-url'

/** 导航守卫负责登录跳转与本地角色过滤；管理端会话来自演示 store，不能替代服务端权限校验。 */
export function installGuards(router: Router) {
  router.beforeEach((to) => {
    const auth = useAuthStore()

    if (to.meta.requiresAuth && !auth.isLoggedIn) {
      return {
        path: '/login',
        query: { returnUrl: to.fullPath },
      }
    }

    if ((to.name === 'login' || to.name === 'register') && auth.isLoggedIn) {
      const ret = to.query.returnUrl
      return isSafeReturnUrl(ret) ? String(ret) : '/'
    }

    // 管理路由按路径前缀识别并读取 roles；requiresAdminAuth 元信息本身不是这里的判断条件。
    if (to.path.startsWith('/admin') && to.name !== 'admin-login') {
      if (!auth.isAdminLoggedIn) {
        return {
          path: '/admin/login',
          query: { returnUrl: to.fullPath },
        }
      }
      const roles = to.meta.roles
      if (roles?.length && !auth.hasAdminRole(...roles)) {
        return { path: '/admin' }
      }
    }

    if (to.name === 'admin-login' && auth.isAdminLoggedIn) {
      const ret = to.query.returnUrl
      return isSafeReturnUrl(ret, '/admin') ? String(ret) : '/admin'
    }

    return true
  })

  router.afterEach((to) => {
    document.title = typeof to.meta.title === 'string' ? to.meta.title : '智购'
  })
}
