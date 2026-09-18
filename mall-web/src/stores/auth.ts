import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import type { AdminRole, AppRole, AuthUser } from '@/types/auth'

const PORTAL_KEY = 'zg_portal_auth'
const ADMIN_KEY = 'zg_admin_auth'

type Persisted = {
  user: AuthUser
  accessToken: string
}

function readPersisted(key: string): Persisted | null {
  try {
    const raw = sessionStorage.getItem(key)
    if (!raw) return null
    return JSON.parse(raw) as Persisted
  } catch {
    return null
  }
}

function writePersisted(key: string, value: Persisted | null) {
  if (!value) sessionStorage.removeItem(key)
  else sessionStorage.setItem(key, JSON.stringify(value))
}

/** Demo admin accounts for Part 2 RBAC menu clipping */
const ADMIN_ACCOUNTS: Record<string, { password: string; roles: AdminRole[]; name: string }> = {
  admin: { password: 'admin123', roles: ['ADMIN'], name: '平台管理员' },
  ops: { password: 'ops123', roles: ['OPS'], name: '商品运营' },
  warehouse: { password: 'wh123', roles: ['WAREHOUSE'], name: '仓储专员' },
  cs: { password: 'cs123', roles: ['CS'], name: '客服专员' },
  super: { password: 'super123', roles: ['ADMIN', 'OPS', 'WAREHOUSE', 'CS'], name: '全能演示' },
}

export const useAuthStore = defineStore('auth', () => {
  const portal = readPersisted(PORTAL_KEY)
  const admin = readPersisted(ADMIN_KEY)

  const user = ref<AuthUser | null>(portal?.user || null)
  const accessToken = ref<string | null>(portal?.accessToken || null)
  const adminUser = ref<AuthUser | null>(admin?.user || null)
  const adminToken = ref<string | null>(admin?.accessToken || null)

  const isLoggedIn = computed(() => Boolean(user.value && accessToken.value))
  const isAdminLoggedIn = computed(() => Boolean(adminUser.value && adminToken.value))

  function persistPortal() {
    if (user.value && accessToken.value) {
      writePersisted(PORTAL_KEY, { user: user.value, accessToken: accessToken.value })
    } else {
      writePersisted(PORTAL_KEY, null)
    }
  }

  function persistAdmin() {
    if (adminUser.value && adminToken.value) {
      writePersisted(ADMIN_KEY, { user: adminUser.value, accessToken: adminToken.value })
    } else {
      writePersisted(ADMIN_KEY, null)
    }
  }

  function loginMock(account: string, displayName?: string) {
    const normalized = account.trim().toLowerCase() || 'guest'
    user.value = {
      // Per-account id so cart/orders do not leak across demo users
      id: `u-${normalized}`,
      account: normalized,
      displayName: displayName || account,
      roles: ['CONSUMER'],
      realm: 'portal',
    }
    accessToken.value = `mock-portal-token-${normalized}`
    persistPortal()
  }

  function logout() {
    user.value = null
    accessToken.value = null
    persistPortal()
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
    adminUser,
    adminToken,
    isLoggedIn,
    isAdminLoggedIn,
    loginMock,
    logout,
    loginAdmin,
    logoutAdmin,
    hasAdminRole,
    hasAnyRole,
    ADMIN_ACCOUNTS,
  }
})
