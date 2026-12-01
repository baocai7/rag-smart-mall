import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import { authApi } from '@/api'
import { usePermissionStore } from './permission'
import { toAuthUser } from '@/types/auth'
import { isAdminRole } from '@/types/auth'
import type { AppRole, AuthUser } from '@/types/auth'

export type UserRole = string | number

/**
 * 界面层使用的用户模型（由后端 `AuthUserResponse` 经 `toAuthUser()` 转换而来）。
 *
 * 字段名保持历史命名（`username` / `realName` / `avatar` / `isAdmin`），
 * 以免破坏现有组件；其中 `realName` / `avatar` 在后端未提供对应字段时由
 * `username` / 空串兜底。
 */
export interface UserInfo {
  id?: number | string
  username?: string
  realName?: string
  role?: UserRole
  /** 原始角色列表，来自 `/auth/me`（或登录响应里的 user） */
  roles?: AppRole[]
  avatar?: string
  /** 权限码列表，来自 `/auth/me` 的 `permissions` */
  permissions?: string[]
}

/** 界面模型 → 组件使用的 UserInfo */
function toUserInfo(user: AuthUser): UserInfo {
  return {
    id: user.id,
    username: user.username,
    // 后端 DTO 未下发昵称，界面以 username 兜底
    realName: user.username,
    role: user.roles[0],
    roles: user.roles,
    // 后端 DTO 未下发头像
    avatar: '',
    permissions: user.permissions,
  }
}

/** 会话状态与本地持久化；初始化直接读取并解析 localStorage，存储异常或损坏 JSON 会向外抛出。 */
export const useUserStore = defineStore('user', () => {
  const token = ref(localStorage.getItem('token') || '')
  const userInfo = ref<UserInfo | null>(JSON.parse(localStorage.getItem('userInfo') ?? 'null') as UserInfo | null)
  const loading = ref(false)

  // 仅表示内存中有 token，不验证到期、签名或服务端会话状态。
  const isLoggedIn = computed(() => !!token.value)
  const isAdmin = computed(() => {
    // 管理端账号可能同时带 CUSTOMER，故用 ADMIN_ROLES 做 some 判定，而非单一 'ADMIN'
    if (isAdminRole(userInfo.value?.roles ?? [])) return true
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

  /** 仅清用户会话数据；权限菜单需调用 permission.clearPermissions，不能把本地清除当作服务端登出成功。 */
  function clearAuth() {
    token.value = ''
    userInfo.value = null
    localStorage.removeItem('token')
    localStorage.removeItem('csrfToken')
    localStorage.removeItem('userInfo')
  }

  /**
   * 登录：POST /auth/login（请求体 `{ account, password }`）→ AuthSessionResponse
   *
   * token 取真实字段 `accessToken`；用户信息由响应里的 `user` 映射。
   * 成功后立即装载角色、权限与菜单（`permission.loadFromServer()`），使侧边栏按角色渲染。
   * 权限装载失败不阻断登录，可恢复旧角色菜单或由布局使用默认菜单。
   * loading 在登录请求与会话写入结束后清除，不覆盖后续权限装载等待。
   */
  async function login(account: string, password: string): Promise<void> {
    loading.value = true

    try {
      const session = await authApi.login({ account, password })
      if (!session?.accessToken) throw new Error('登录响应缺少 accessToken')
      setToken(session.accessToken)
      if (session.csrfToken) {
        localStorage.setItem('csrfToken', session.csrfToken)
      }
      setUserInfo(toUserInfo(toAuthUser(session.user)))
    } finally {
      loading.value = false
    }

    await usePermissionStore().loadFromServer()
  }

  /**
   * 用本地 token 拉取当前用户：GET /auth/me → AuthUserResponse。
   * 失败返回 false，由调用方决定是否跳登录页。
   */
  async function fetchCurrentUser(): Promise<boolean> {
    try {
      const dto = await authApi.getCurrentUser()
      setUserInfo(toUserInfo(toAuthUser(dto)))
      return true
    } catch (error) {
      console.warn('[user] 拉取当前用户失败：', error)
      return false
    }
  }

  /** 先请求服务端登出，再在 finally 清本地会话和权限；接口失败仍执行本地清理。 */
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
