import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import { authApi } from '@/api'
import { usePermissionStore } from './permission'
import type { AppRole, AuthSession, AuthUser } from '@/types/auth'

export type UserRole = string | number

/** 界面层使用的用户模型（由后端 AuthUser 转换而来） */
export interface UserInfo {
  id?: number | string
  username?: string
  realName?: string
  role?: UserRole
  /** 原始角色列表，来自 `/auth/me` */
  roles?: AppRole[]
  avatar?: string
  permissions?: string[]
}

/** 后端契约 → 界面模型 */
function toUserInfo(user: AuthUser): UserInfo {
  return {
    id: user.id,
    username: user.account,
    realName: user.displayName || user.account,
    role: user.roles?.[0],
    roles: user.roles ?? [],
    permissions: []
  }
}

export const useUserStore = defineStore('user', () => {
  const token = ref(localStorage.getItem('token') || '')
  const userInfo = ref<UserInfo | null>(JSON.parse(localStorage.getItem('userInfo') ?? 'null') as UserInfo | null)
  const loading = ref(false)

  const isLoggedIn = computed(() => !!token.value)
  const isAdmin = computed(() => {
    if (userInfo.value?.roles?.includes('ADMIN')) return true
    // 兼容来源仓库的历史写法
    return userInfo.value?.role === 'admin' || userInfo.value?.role === 1
  })
  const username = computed(() => userInfo.value?.username || '')
  const realName = computed(() => userInfo.value?.realName || userInfo.value?.username || '用户')
  const avatar = computed(() => userInfo.value?.avatar || '')

  function setToken(newToken: string) {
    token.value = newToken
    localStorage.setItem('token', newToken)
  }

  function setUserInfo(user: UserInfo | null) {
    userInfo.value = user
    localStorage.setItem('userInfo', JSON.stringify(user))
  }

  function clearAuth() {
    token.value = ''
    userInfo.value = null
    localStorage.removeItem('token')
    localStorage.removeItem('userInfo')
  }

  /**
   * 登录：POST /auth/login → AuthSession
   *
   * 成功后立即装载角色与菜单（`permission.loadFromServer()`），
   * 使侧边栏按角色渲染。装载失败不阻断登录流程 —— 后端接口开放前属预期分支，
   * 此时菜单回落到布局组件内置的 `defaultMenus`。
   */
  async function login(account: string, password: string): Promise<void> {
    loading.value = true
    let session: AuthSession | null = null

    try {
      session = await authApi.login({ account, password })
      if (!session?.accessToken) throw new Error('登录响应缺少 accessToken')
      setToken(session.accessToken)
      setUserInfo(toUserInfo(session.user))
    } finally {
      loading.value = false
    }

    await usePermissionStore().loadFromServer()
  }

  /**
   * 用本地 token 拉取当前用户（刷新页面恢复会话时使用）。
   * 失败返回 false，由调用方决定是否跳登录页。
   */
  async function fetchCurrentUser(): Promise<boolean> {
    try {
      const user = await authApi.getCurrentUser()
      setUserInfo(toUserInfo(user))
      return true
    } catch (error) {
      console.warn('[user] 拉取当前用户失败：', error)
      return false
    }
  }

  async function logout(): Promise<void> {
    loading.value = true
    try {
      await authApi.logout()
    } catch (error) {
      // 登出接口失败也必须清本地状态
      console.warn('[user] 登出接口调用失败：', error)
    } finally {
      clearAuth()
      usePermissionStore().clearPermissions()
      loading.value = false
    }
  }

  return {
    token, userInfo, loading, isLoggedIn, isAdmin,
    username, realName, avatar,
    setToken, setUserInfo, clearAuth, login, fetchCurrentUser, logout
  }
})
