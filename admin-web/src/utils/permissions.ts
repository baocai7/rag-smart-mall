import { useUserStore } from '@/stores/user';
import type { UserRole } from '@/stores/user';
import type { ObjectDirective } from 'vue';

// 延迟获取 store：避免模块顶层调用 useUserStore()，否则在 app.use(pinia) 之前
// 被求值会抛 "getActivePinia() was called but there was no active Pinia"。
const getUserStore = () => useUserStore();
const currentUserInfo = () => getUserStore().userInfo;

interface RouteWithMeta {
  meta?: { roles?: UserRole[] };
}

export const permissionUtils = {
  hasPermission(permission: string): boolean {
    const userInfo = currentUserInfo();
    if (!userInfo) return false;
    if (userInfo.role === 'admin') return true;

    const userPermissions = userInfo.permissions || [];
    return userPermissions.includes(permission);
  },

  hasAnyPermission(permissions: string[]): boolean {
    return permissions.some(permission => this.hasPermission(permission));
  },

  hasAllPermissions(permissions: string[]): boolean {
    return permissions.every(permission => this.hasPermission(permission));
  },

  hasRole(role: UserRole): boolean {
    const userInfo = currentUserInfo();
    if (!userInfo) return false;
    return userInfo.role === role;
  },

  hasAnyRole(roles: UserRole[]): boolean {
    const userInfo = currentUserInfo();
    if (!userInfo) return false;
    return roles.includes(userInfo.role as UserRole);
  },

  isAdmin(): boolean {
    return this.hasRole('admin');
  },

  isTeacher(): boolean {
    return this.hasRole('teacher');
  },

  isStudent(): boolean {
    return this.hasRole('student');
  },

  canAccessRoute(route: RouteWithMeta): boolean {
    if (!route.meta || !route.meta.roles) return true;
    return this.hasAnyRole(route.meta.roles);
  },

  checkPermission(permission: string): void {
    if (!this.hasPermission(permission)) {
      throw new Error('没有权限执行此操作');
    }
  },

  checkRole(role: UserRole): void {
    if (!this.hasRole(role)) {
      throw new Error('没有权限访问此资源');
    }
  },

  getPermissions(): string[] {
    const userInfo = currentUserInfo();
    if (!userInfo) return [];
    return userInfo.permissions || [];
  },

  getRoles(): UserRole[] {
    const userInfo = currentUserInfo();
    if (!userInfo) return [];
    return [userInfo.role as UserRole];
  }
};

export const permissionDirective: ObjectDirective<HTMLElement, string> = {
  mounted(el, binding) {
    const { value } = binding;
    if (!permissionUtils.hasPermission(value)) {
      el.parentNode && el.parentNode.removeChild(el);
    }
  }
};

export const roleDirective: ObjectDirective<HTMLElement, UserRole> = {
  mounted(el, binding) {
    const { value } = binding;
    if (!permissionUtils.hasRole(value)) {
      el.parentNode && el.parentNode.removeChild(el);
    }
  }
};

export default {
  permissionUtils,
  permissionDirective,
  roleDirective
};
