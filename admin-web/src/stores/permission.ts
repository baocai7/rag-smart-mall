import { defineStore } from 'pinia'
import { ref } from 'vue'
import { useUserStore } from './user'
import type { RouteRecordRaw } from 'vue-router'
import type { NavMenuItem } from '@/types/menu'

export const usePermissionStore = defineStore('permission', () => {
  const routes = ref<RouteRecordRaw[]>([])
  const menus = ref<NavMenuItem[]>([])
  const permissions = ref<string[]>([])
  const roles = ref<string[]>([])

  const hasPermission = (perm?: string): boolean => {
    if (!perm) return true
    const userStore = useUserStore()
    if (userStore.isAdmin) return true
    return permissions.value.includes(perm)
  }

  const hasRole = (role?: string): boolean => {
    if (!role) return true
    return roles.value.includes(role)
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

  function setRoles(r: string[] | null | undefined) {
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
  }

  return {
    routes, menus, permissions, roles,
    hasPermission, hasRole, hasAnyPermission, hasAllPermissions,
    setPermissions, setRoles, setMenus, setRoutes, clearPermissions
  }
})
