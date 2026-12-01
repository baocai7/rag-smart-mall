/**
 * 通用工具的具名与默认聚合出口。
 * 导出权限指令不等于注册指令，导出缓存/性能工具也不会自动启动清理、监控或请求。
 */
import performanceUtils from './performance';
import { cacheManager, requestCache } from './cache';
import { validators, formRules, validateForm, resetForm, clearForm } from './validators';
import { errorHandler, withErrorHandling, withAsyncErrorHandling } from './errorHandler';
import { permissionUtils, permissionDirective, roleDirective } from './permissions';
import { logger } from './logger';
import { formatDateTime, formatDate, formatTime } from './timeUtils';

export {
  performanceUtils,
  cacheManager,
  requestCache,
  validators,
  formRules,
  validateForm,
  resetForm,
  clearForm,
  errorHandler,
  withErrorHandling,
  withAsyncErrorHandling,
  permissionUtils,
  permissionDirective,
  roleDirective,
  logger,
  formatDateTime,
  formatDate,
  formatTime
};

export default {
  performanceUtils,
  cacheManager,
  requestCache,
  validators,
  formRules,
  validateForm,
  resetForm,
  clearForm,
  errorHandler,
  withErrorHandling,
  withAsyncErrorHandling,
  permissionUtils,
  permissionDirective,
  roleDirective,
  logger,
  formatDateTime,
  formatDate,
  formatTime
};
