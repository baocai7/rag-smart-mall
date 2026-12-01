import { defineStore } from 'pinia'
import { ref } from 'vue'
import type { RouteRecordRaw } from 'vue-router'
import type { NavMenuItem } from '@/types/menu'
import type { AppRole } from '@/types/auth'
import { isAdminRole } from '@/types/auth'
import { authApi } from '@/api'
import { ADMIN_MENU, filterMenuByRoles, toNavMenuItems } from '@/config/admin-menu'

/**
 * 权限 / 菜单 store。
 *
 * 注意：本 store **不依赖 `stores/user`**（避免与 user store 形成循环引用）。
 * 角色判定统一走本 store 自己的 `roles`，由 `loadFromServer()` 从 `/auth/me` 写入。
 */
export const usePermissionStore = defineStore('permission', () => {
  const routes = ref<RouteRecordRaw[]>([])
  const menus = ref<NavMenuItem[]>([])
  const permissions = ref<string[]>([])
  const roles = ref<AppRole[]>([])
  /** 已生成过菜单（含本地 applyRoles/恢复）；不一定代表本次会话已成功读取服务端权限。 */
  const loaded = ref(false)

  /**
   * 是否管理端角色：命中 `ADMIN_ROLES`（4 个非 CUSTOMER 码）中任意一个即为真。
   * 注意管理端账号可能同时带 `CUSTOMER`（实测），故不能用单一 `=== 'ADMIN'`。
   */
  const isAdmin = (): boolean => isAdminRole(roles.value)

  /** 本 store 的展示判定会放行任一管理端角色；不表示该角色拥有全部服务端权限。 */
  const hasPermission = (perm?: string): boolean => {
    if (!perm) return true
    if (isAdmin()) return true
    return permissions.value.includes(perm)
  }

  const hasRole = (role?: string): boolean => {
    if (!role) return true
    return (roles.value as string[]).includes(role)
  }

  const hasAnyPermission = (perms?: string[]): boolean => {
    if (!perms || perms.length === 0) return true
    return perms.some(p => hasPermission(p))
  }

  const hasAllPermissions = (perms?: string[]): boolean => {
    if (!perms || perms.length === 0) return true
    return perms.every(p => hasPermission(p))
  }

  function setPermissions(perms: string[] | null | undefined) {
    permissions.value = perms || []
  }

  function setRoles(r: AppRole[] | null | undefined) {
    roles.value = r || []
  }

  function setMenus(m: NavMenuItem[] | null | undefined) {
    menus.value = m || []
  }

  function setRoutes(r: RouteRecordRaw[] | null | undefined) {
    routes.value = r || []
  }

  function clearPermissions() {
    permissions.value = []
    roles.value = []
    menus.value = []
    routes.value = []
    loaded.value = false
    try {
      localStorage.removeItem(ROLES_STORAGE_KEY)
    } catch {
      // 忽略存储不可用
    }
  }

  /** 角色持久化键：用于后端不可达时仍能还原上次的角色与菜单 */
  const ROLES_STORAGE_KEY = 'permission.roles'

  /**
   * **仅用本地角色**生成菜单，不请求后端。
   * 供 Mock 登录、离线演示与单元测试使用；真实链路见 `loadFromServer()`。
   * 角色同时写入 localStorage，使整页刷新后仍能还原菜单（见 `loadFromServer` 的降级分支）。
   */
  function applyRoles(userRoles: AppRole[]): void {
    setRoles(userRoles)
    setMenus(toNavMenuItems(filterMenuByRoles(ADMIN_MENU, userRoles)))
    loaded.value = true
    try {
      localStorage.setItem(ROLES_STORAGE_KEY, JSON.stringify(userRoles))
    } catch {
      // 隐私模式等写入失败场景：不影响内存中的状态
    }
  }

  /**
   * 从后端装载角色并按角色生成菜单。
   *
   * 链路：`GET /auth/me` → 角色 → `filterMenuByRoles(ADMIN_MENU, roles)` → `setMenus()`
   *
   * 角色与权限优先取 `/auth/me`；登录响应中的权限不在此假定为完整列表。
   *
   * **失败时的降级**：尝试用持久化角色还原菜单，不能恢复时返回 false。
   * 这里不主动清空已有状态；没有菜单时布局可使用默认菜单，两种恢复结果都不抛错。
   *
   * 后端若改为直接下发菜单树，只把 `applyRoles(...)` 换成「请求菜单接口 → toNavMenuItems(结果)」即可。
   */
  async function loadFromServer(): Promise<boolean> {
    try {
      const user = await authApi.getCurrentUser()
      // 后端下发的权限码（如 catalog:manage）用于 hasPermission 判定
      setPermissions(user?.permissions ?? [])
      applyRoles((user?.roles ?? []) as AppRole[])
      return true
    } catch (error) {
      console.warn('[permission] 装载菜单失败，尝试用上次的角色还原：', error)
      return restoreRolesFromStorage()
    }
  }

  /** 只验证非空数组后恢复本地角色和菜单，不恢复 permissions；失败返回 false 且不清空已有状态。 */
  function restoreRolesFromStorage(): boolean {
    try {
      const raw = localStorage.getItem(ROLES_STORAGE_KEY)
      if (!raw) return false
      const parsed: unknown = JSON.parse(raw)
      if (!Array.isArray(parsed) || parsed.length === 0) return false
      setMenus(toNavMenuItems(filterMenuByRoles(ADMIN_MENU, parsed as AppRole[])))
      setRoles(parsed as AppRole[])
      loaded.value = true
      return true
    } catch {
      return false
    }
  }

  return {
    routes, menus, permissions, roles, loaded,
    isAdmin,
    hasPermission, hasRole, hasAnyPermission, hasAllPermissions,
    setPermissions, setRoles, setMenus, setRoutes, clearPermissions,
    applyRoles, loadFromServer
  }
})
