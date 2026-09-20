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
