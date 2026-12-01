/**
 * 历史权限辅助函数与 DOM 指令；teacher/student 等兼容角色不是当前商城管理端角色契约。
 */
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

/** 历史单角色工具读取 userInfo.role，仅字符串 admin 特判；与 permission store 的多角色宽放规则不同。 */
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

  /** 仅检查 meta.roles；没有角色限制则放行，本函数未自动接入 router.beforeEach。 */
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

  /** 返回历史 role 字段组成的单元素数组，不返回 userInfo.roles 多角色列表。 */
  getRoles(): UserRole[] {
    const userInfo = currentUserInfo();
    if (!userInfo) return [];
    return [userInfo.role as UserRole];
  }
};

/** 仅挂载时判定权限并移除 DOM；不随角色变化恢复，也不构成服务端授权。 */
export const permissionDirective: ObjectDirective<HTMLElement, string> = {
  mounted(el, binding) {
    const { value } = binding;
    if (!permissionUtils.hasPermission(value)) {
      el.parentNode && el.parentNode.removeChild(el);
    }
  }
};

/** 仅挂载时按单个历史 role 判定；导出后仍需应用显式注册，不能代替多角色菜单过滤。 */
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
