import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { runtimeConfig } from '@/app/runtime-config'
import * as authApi from '@/api/domains/auth/auth.api'
import { getProfile } from '@/api/domains/account/account.api'
import type { AdminRole, AppRole, AuthUser } from '@/types/auth'
import type { AuthSession, LoginRequest, RegisterRequest } from '@/api/domains/auth/auth.types'
import { persistGuestMergeNote } from '@/utils/cart'

const PORTAL_USER_KEY = 'zg_portal_user'
const LEGACY_PORTAL_KEY = 'zg_portal_auth'
const ADMIN_KEY = 'zg_admin_auth'

type PersistedAdmin = {
  user: AuthUser
  accessToken: string
}

function readJson<T>(key: string): T | null {
  try {
    const raw = sessionStorage.getItem(key)
    if (!raw) return null
    return JSON.parse(raw) as T
  } catch {
    return null
  }
}

function writeJson(key: string, value: unknown | null) {
  if (value == null) sessionStorage.removeItem(key)
  else sessionStorage.setItem(key, JSON.stringify(value))
}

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

const ADMIN_ACCOUNTS: Record<string, { password: string; roles: AdminRole[]; name: string }> = {
  admin: { password: 'admin123', roles: ['ADMIN'], name: '平台管理员' },
  ops: { password: 'ops123', roles: ['OPS'], name: '商品运营' },
  warehouse: { password: 'wh123', roles: ['WAREHOUSE'], name: '仓储专员' },
  cs: { password: 'cs123', roles: ['CS'], name: '客服专员' },
  super: { password: 'super123', roles: ['ADMIN', 'OPS', 'WAREHOUSE', 'CS'], name: '全能演示' },
}

function mintPortalToken(account: string) {
  return `mock-portal-token-${account}`
}

function mintMockCsrf(account: string) {
  return `mock-csrf-${account}`
}

/** Offline MSW auth (no real account API). */
function useMockAccountApi() {
  return runtimeConfig.VITE_ENABLE_MOCK && !runtimeConfig.VITE_USE_REAL_ACCOUNT_API
}

export const useAuthStore = defineStore('auth', () => {
  const savedPortalUser = useMockAccountApi() ? readPortalUser() : null
  const admin = readJson<PersistedAdmin>(ADMIN_KEY)

  const user = ref<AuthUser | null>(savedPortalUser)
  const accessToken = ref<string | null>(
    savedPortalUser ? mintPortalToken(savedPortalUser.account) : null,
  )
  const csrfToken = ref<string | null>(
    savedPortalUser ? mintMockCsrf(savedPortalUser.account) : null,
  )
  const adminUser = ref<AuthUser | null>(admin?.user || null)
  const adminToken = ref<string | null>(admin?.accessToken || null)

  const isLoggedIn = computed(() => Boolean(user.value && accessToken.value))
  const isAdminLoggedIn = computed(() => Boolean(adminUser.value && adminToken.value))

  function persistPortalUser() {
    if (!useMockAccountApi()) {
      writeJson(PORTAL_USER_KEY, null)
      return
    }
    writeJson(PORTAL_USER_KEY, user.value)
  }

  function persistAdmin() {
    if (adminUser.value && adminToken.value) {
      writeJson(ADMIN_KEY, { user: adminUser.value, accessToken: adminToken.value })
    } else {
      writeJson(ADMIN_KEY, null)
    }
  }

  function applyPortalSession(session: AuthSession) {
    user.value = session.user
    accessToken.value = session.accessToken
    csrfToken.value = session.csrfToken
    persistPortalUser()
  }

  function clearPortalSession() {
    user.value = null
    accessToken.value = null
    csrfToken.value = null
    persistPortalUser()
    persistGuestMergeNote('')
  }

  function setDisplayName(displayName: string) {
    if (!user.value) return
    user.value = { ...user.value, displayName }
    persistPortalUser()
  }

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

  async function login(payload: LoginRequest) {
    const session = await authApi.login(payload)
    applyPortalSession(session)
    await enrichDisplayName()
    return session
  }

  async function register(payload: RegisterRequest) {
    const session = await authApi.register(payload)
    applyPortalSession(session)
    await enrichDisplayName()
    return session
  }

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

  async function logout() {
    try {
      await authApi.logout()
    } catch {
      // Best-effort revoke; always clear local session.
    }
    clearPortalSession()
  }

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

  function logoutAdmin() {
    adminUser.value = null
    adminToken.value = null
    persistAdmin()
  }

  function hasAdminRole(...roles: AdminRole[]) {
    const current = adminUser.value?.roles || []
    if (current.includes('ADMIN')) return true
    return roles.some((r) => current.includes(r))
  }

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
