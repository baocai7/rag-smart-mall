/**
 * @module api/platform
 * 平台运维与系统管理 API 入口。
 * 当前统一转发自演示数据库层（`@/mocks/platform-db`），涵盖用户权限、系统配置、健康监控、缓存清理与审计日志。
 */
export {
  listPlatformUsers,
  setUserStatus,
  resetUserCredential,
  assignUserRoles,
  listConfigs,
  updateConfig,
  getHealthSnapshot,
  retryFailedTask,
  clearPlatformCache,
  listAuditLogs,
  resetPlatformDemo,
} from '@/mocks/platform-db'
