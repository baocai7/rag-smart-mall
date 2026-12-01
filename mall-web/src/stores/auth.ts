/**
 * 身份认证与权限状态 Store
 * 同时管理商城前台消费者会话（真实后端 JWT/Refresh 或离线 MSW Mock）以及管理后台多角色演示登录态
 */
import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { runtimeConfig } from '@/app/runtime-config'
import * as authApi from '@/api/domains/auth/auth.api'
import { getProfile } from '@/api/domains/account/account.api'
import type { AdminRole, AppRole, AuthUser } from '@/types/auth'
import type { AuthSession, LoginRequest, RegisterRequest } from '@/api/domains/auth/auth.types'
import { persistGuestMergeNote } from '@/utils/cart'

/** 前台用户信息在 sessionStorage 中的存储键名 */
const PORTAL_USER_KEY = 'zg_portal_user'
/** 历史版本前台认证信息存储键名（用于兼容迁移） */
const LEGACY_PORTAL_KEY = 'zg_portal_auth'
/** 后台管理员认证信息在 sessionStorage 中的存储键名 */
const ADMIN_KEY = 'zg_admin_auth'

/** 持久化的后台登录态数据结构 */
type PersistedAdmin = {
  user: AuthUser
  accessToken: string
}

/**
 * 从 sessionStorage 安全读取并反序列化 JSON 数据
 * @param key 存储键名
 * @returns 解析后的对象，不存在或解析失败时返回 `null`
 */
function readJson<T>(key: string): T | null {
  try {
    const raw = sessionStorage.getItem(key)
    if (!raw) return null
    return JSON.parse(raw) as T
  } catch {
    return null
  }
}

/**
 * 向 sessionStorage 写入或移除 JSON 数据
 * @param key 存储键名
 * @param value 待写入的值；传入 `null` 或 `undefined` 时删除对应键
 */
function writeJson(key: string, value: unknown | null) {
  if (value == null) sessionStorage.removeItem(key)
  else sessionStorage.setItem(key, JSON.stringify(value))
}

/**
 * 读取前台登录用户信息，若存在旧版存储键则自动迁移到新版键名
 * @returns 前台用户信息或 `null`
 */
function readPortalUser(): AuthUser | null {
  const current = readJson<AuthUser>(PORTAL_USER_KEY)
  if (current) return current
  const legacy = readJson<{ user: AuthUser }>(LEGACY_PORTAL_KEY)
  if (legacy?.user) {
    sessionStorage.removeItem('zg_portal_auth')
    writeJson(PORTAL_USER_KEY, legacy.user)
    return legacy.user
  }
  return null
}

/** 管理后台内置演示账号与角色映射表 */
const ADMIN_ACCOUNTS: Record<string, { password: string; roles: AdminRole[]; name: string }> = {
  admin: { password: 'admin123', roles: ['ADMIN'], name: '平台管理员' },
  ops: { password: 'ops123', roles: ['OPS'], name: '商品运营' },
  warehouse: { password: 'wh123', roles: ['WAREHOUSE'], name: '仓储专员' },
  cs: { password: 'cs123', roles: ['CS'], name: '客服专员' },
  super: { password: 'super123', roles: ['ADMIN', 'OPS', 'WAREHOUSE', 'CS'], name: '全能演示' },
}

/**
 * 生成 Mock 模式下的前台访问令牌
 * @param account 用户账号
 */
function mintPortalToken(account: string) {
  return `mock-portal-token-${account}`
}

/**
 * 生成 Mock 模式下的 CSRF 防护令牌
 * @param account 用户账号
 */
function mintMockCsrf(account: string) {
  return `mock-csrf-${account}`
}

/**
 * 判断当前是否运行在离线 MSW 账号 Mock 模式（开启 Mock 且未开启真实账号接口）
 */
/** Offline MSW auth (no real account API). */
function useMockAccountApi() {
  return runtimeConfig.VITE_ENABLE_MOCK && !runtimeConfig.VITE_USE_REAL_ACCOUNT_API
}

/** 认证状态管理 Store */
export const useAuthStore = defineStore('auth', () => {
  const savedPortalUser = useMockAccountApi() ? readPortalUser() : null
  const admin = readJson<PersistedAdmin>(ADMIN_KEY)

  /** 当前前台登录用户信息 */
  const user = ref<AuthUser | null>(savedPortalUser)
  /** 当前前台访问令牌（Access Token） */
  const accessToken = ref<string | null>(
    savedPortalUser ? mintPortalToken(savedPortalUser.account) : null,
  )
  /** 当前前台 CSRF 令牌 */
  const csrfToken = ref<string | null>(
    savedPortalUser ? mintMockCsrf(savedPortalUser.account) : null,
  )
  /** 当前管理后台登录用户信息 */
  const adminUser = ref<AuthUser | null>(admin?.user || null)
  /** 当前管理后台访问令牌 */
  const adminToken = ref<string | null>(admin?.accessToken || null)

  /** 前台用户是否已登录 */
  const isLoggedIn = computed(() => Boolean(user.value && accessToken.value))
  /** 后台管理员是否已登录 */
  const isAdminLoggedIn = computed(() => Boolean(adminUser.value && adminToken.value))

  /**
   * 根据运行模式持久化或清理前台用户信息
   * 仅离线 Mock 模式会将用户信息写入 sessionStorage；真实接口模式依赖服务端会话 Cookie 恢复
   */
  function persistPortalUser() {
    if (!useMockAccountApi()) {
      writeJson(PORTAL_USER_KEY, null)
      return
    }
    writeJson(PORTAL_USER_KEY, user.value)
  }

  /**
   * 持久化或清理后台管理员会话状态到 sessionStorage
   */
  function persistAdmin() {
    if (adminUser.value && adminToken.value) {
      writeJson(ADMIN_KEY, { user: adminUser.value, accessToken: adminToken.value })
    } else {
      writeJson(ADMIN_KEY, null)
    }
  }

  /**
   * 将后端/Mock 返回的会话凭证应用到本地 Store 并持久化
   * @param session 登录或刷新接口返回的会话对象
   */
  function applyPortalSession(session: AuthSession) {
    user.value = session.user
    accessToken.value = session.accessToken
    csrfToken.value = session.csrfToken
    persistPortalUser()
  }

  /**
   * 清空前台用户内存态及本地持久化的会话与游客购物车合并提示
   */
  function clearPortalSession() {
    user.value = null
    accessToken.value = null
    csrfToken.value = null
    persistPortalUser()
    persistGuestMergeNote('')
  }

  /**
   * 更新当前登录用户的显示昵称并同步持久化
   * @param displayName 新的显示昵称
   */
  function setDisplayName(displayName: string) {
    if (!user.value) return
    user.value = { ...user.value, displayName }
    persistPortalUser()
  }

  /**
   * 登录后异步拉取个人资料中的昵称以补充完善用户显示名称
   * 若接口失败则静默忽略，不影响登录主流程
   */
  async function enrichDisplayName() {
    if (!user.value || !accessToken.value) return
    try {
      const profile = await getProfile()
      if (profile.nickname && user.value) {
        user.value = { ...user.value, displayName: profile.nickname }
        persistPortalUser()
      }
    } catch {
      // Profile is optional after login; account pages will load it explicitly.
    }
  }

  /**
   * 执行前台账号密码登录，保存会话并补充用户昵称
   * @param payload 登录请求参数
   * @returns 会话信息
   */
  async function login(payload: LoginRequest) {
    const session = await authApi.login(payload)
    applyPortalSession(session)
    await enrichDisplayName()
    return session
  }

  /**
   * 执行前台新用户注册，自动登录并保存会话
   * @param payload 注册请求参数
   * @returns 会话信息
   */
  async function register(payload: RegisterRequest) {
    const session = await authApi.register(payload)
    applyPortalSession(session)
    await enrichDisplayName()
    return session
  }

  /**
   * 直接签发本地 Mock 前台会话（用于无后端演示或测试快捷登录）
   * @param account 账号标识
   * @param displayName 可选显示名称
   */
  function loginMock(account: string, displayName?: string) {
    const normalized = account.trim().toLowerCase() || 'guest'
    applyPortalSession({
      user: {
        id: `u-${normalized}`,
        account: normalized,
        displayName: displayName || account,
        roles: ['CONSUMER'],
        realm: 'portal',
      },
      accessToken: mintPortalToken(normalized),
      csrfToken: mintMockCsrf(normalized),
    })
  }

  /**
   * 退出前台登录：尽力通知服务端吊销会话，并始终清空本地前台登录态
   */
  async function logout() {
    try {
      await authApi.logout()
    } catch {
      // Best-effort revoke; always clear local session.
    }
    clearPortalSession()
  }

  /**
   * 刷新前台访问令牌（Access Token）
   * Mock 模式下直接重新签发本地令牌；真实接口模式下调用刷新接口并更新昵称
   */
  async function refreshSession() {
    if (useMockAccountApi()) {
      if (!user.value) throw new Error('AUTH_SESSION_EXPIRED')
      accessToken.value = mintPortalToken(user.value.account)
      csrfToken.value = mintMockCsrf(user.value.account)
      return
    }
    const session = await authApi.refreshSession()
    applyPortalSession(session)
    await enrichDisplayName()
  }

  /**
   * 应用启动时恢复前台登录会话
   * Mock 模式依据本地缓存恢复令牌；真实接口模式尝试调用 refreshSession 静默续期，失败则清除会话
   */
  async function restoreSession() {
    if (useMockAccountApi()) {
      if (user.value) {
        accessToken.value = mintPortalToken(user.value.account)
        csrfToken.value = mintMockCsrf(user.value.account)
      }
      return
    }
    try {
      const session = await authApi.refreshSession()
      applyPortalSession(session)
      await enrichDisplayName()
    } catch {
      clearPortalSession()
    }
  }

  /**
   * 校验管理后台演示账号密码并签发后台登录态
   * @param account 后台账号
   * @param password 密码
   * @returns 登录结果（成功或附带错误提示）
   */
  function loginAdmin(account: string, password: string): { ok: true } | { ok: false; message: string } {
    const profile = ADMIN_ACCOUNTS[account.trim().toLowerCase()]
    if (!profile || profile.password !== password) {
      return { ok: false, message: '账号或密码错误' }
    }
    adminUser.value = {
      id: `admin-${account}`,
      account,
      displayName: profile.name,
      roles: profile.roles,
      realm: 'admin',
    }
    adminToken.value = `mock-admin-token-${account}`
    persistAdmin()
    return { ok: true }
  }

  /**
   * 退出管理后台登录并清除本地持久化凭证
   */
  function logoutAdmin() {
    adminUser.value = null
    adminToken.value = null
    persistAdmin()
  }

  /**
   * 判断当前后台管理员是否具备任意一个指定后台角色（超级管理员 `ADMIN` 默认拥有全部权限）
   * @param roles 允许访问的后台角色列表
   */
  function hasAdminRole(...roles: AdminRole[]) {
    const current = adminUser.value?.roles || []
    if (current.includes('ADMIN')) return true
    return roles.some((r) => current.includes(r))
  }

  /**
   * 判断当前后台管理员是否具备给定应用角色集合中的任意角色
   * @param roles 角色列表
   */
  function hasAnyRole(roles: AppRole[]) {
    const current = adminUser.value?.roles || []
    return roles.some((r) => current.includes(r) || (r !== 'CONSUMER' && current.includes('ADMIN')))
  }

  return {
    user,
    accessToken,
    csrfToken,
    adminUser,
    adminToken,
    isLoggedIn,
    isAdminLoggedIn,
    login,
    register,
    loginMock,
    logout,
    restoreSession,
    refreshSession,
    setDisplayName,
    loginAdmin,
    logoutAdmin,
    hasAdminRole,
    hasAnyRole,
    ADMIN_ACCOUNTS,
  }
})
