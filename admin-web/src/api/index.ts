/**
 * API 公共导出入口：默认对象仅聚合 auth，其他业务模块按各自文件导入。
 * 同时导出路径、信封与错误提示工具；导出工具不代表执行网络请求。
 */
import authApi from './auth';

const api = {
  auth: authApi
};

export default api;
export { authApi };

// 后端路径集中定义（唯一改动点）
export * from './endpoints';
// 响应信封解包（唯一适配点）
export { unwrapEnvelope } from './envelope';
export type { ApiEnvelope } from './envelope';
// 错误码 → 中文提示（唯一映射点）
export { resolveApiErrorMessage, API_ERROR_MESSAGES, HTTP_ERROR_MESSAGES } from './error-messages';
