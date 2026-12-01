/**
 * 管理端共享 Axios 客户端：附加会话与追踪头、检查业务码并返回响应体。
 * 不在本层生成业务演示数据；HTTP 成功也不代表信封业务码成功。
 */
import axios from 'axios';
import type { AxiosInstance, AxiosRequestConfig } from 'axios';
import { errorHandler } from '../utils/errorHandler';

// 使用环境变量配置 API 基础 URL
const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || '/api/v1';

/**
 * 后端统一响应信封。
 *
 * 真实契约：`{ code, message, data, traceId, timestamp }`。
 * ⚠️ **成功码是字符串 `'0'`**，既不是 HTTP 状态码 200，也不是数字 0。
 *
 * 例外：`DELETE /admin/categories/{id}` 成功返回 **204 且无响应体**，不走本信封
 * （由响应拦截器放过，调用方拿到空字符串）。
 */
export interface ApiResponse<T = unknown> {
  code: string;
  message: string;
  data: T;
  traceId: string;
  timestamp: string;
}

// 拦截器返回 HTTP 响应体（通常仍是信封），业务模块再用 unwrapEnvelope 取得 data。
export interface ApiClient {
  get<T = unknown>(url: string, config?: AxiosRequestConfig): Promise<T>;
  delete<T = unknown>(url: string, config?: AxiosRequestConfig): Promise<T>;
  head<T = unknown>(url: string, config?: AxiosRequestConfig): Promise<T>;
  options<T = unknown>(url: string, config?: AxiosRequestConfig): Promise<T>;
  post<T = unknown>(url: string, data?: unknown, config?: AxiosRequestConfig): Promise<T>;
  put<T = unknown>(url: string, data?: unknown, config?: AxiosRequestConfig): Promise<T>;
  patch<T = unknown>(url: string, data?: unknown, config?: AxiosRequestConfig): Promise<T>;
  request<T = unknown>(config: AxiosRequestConfig): Promise<T>;
  interceptors: AxiosInstance['interceptors'];
  defaults: AxiosInstance['defaults'];
}

const service: AxiosInstance = axios.create({
  baseURL: API_BASE_URL,
  headers: {
    'Content-Type': 'application/json'
  },
  timeout: 30000, // 默认请求超时 30 秒，上传等调用可单独覆盖
  withCredentials: true // 浏览器请求允许携带 Cookie，跨域是否接受还取决于服务端配置
});

// 生成请求关联用的随机标识；基于 Math.random，不作为密码学令牌。
function generateUUID(): string {
  return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, function(c) {
    const r = Math.random() * 16 | 0, v = c === 'x' ? r : (r & 0x3 | 0x8);
    return v.toString(16);
  });
}

// 生成TraceId
function generateTraceId(): string {
  return 'trace_' + generateUUID();
}

/**
 * 业务码判定：HTTP 2xx 但信封 `code !== '0'` 时抛错。
 *
 * 仅检查**顶层**是否含 `code` 字段（即信封本身）；信封内部的 `data`
 * 即使自带 `code` 字段（如分类编码）也不会被误判。
 * 错误信息优先取信封 `message`，并把 `code` / `traceId` 挂在 Error 上便于排查。
 *
 * 这里**不弹提示**：提示由调用方（页面）按需处理，避免与 HTTP 错误提示重复。
 */
function assertBusinessSuccess(payload: unknown): void {
  if (typeof payload !== 'object' || payload === null) return;
  if (!('code' in payload)) return;

  const { code, message, traceId } = payload as {
    code?: unknown;
    message?: unknown;
    traceId?: unknown;
  };
  if (code === '0') return;

  const error = new Error(
    typeof message === 'string' && message ? message : '请求失败'
  );
  error.name = 'BusinessError';
  (error as Error & { code?: unknown; traceId?: unknown }).code = code;
  (error as Error & { code?: unknown; traceId?: unknown }).traceId = traceId;
  throw error;
}

/** 存储不可访问或非浏览器环境时返回 null；这里只读取本地令牌，不验证其有效性。 */
function getLocalToken(): string | null {
  try {
    return typeof localStorage !== 'undefined' && localStorage ? localStorage.getItem('token') : null;
  } catch {
    return null;
  }
}

/** 读取双提交校验使用的 Cookie；缺失、解码异常或无 document 时返回 null。 */
function readCsrfCookie(): string | null {
  try {
    if (typeof document === 'undefined') return null;
    const match = document.cookie
      .split(';')
      .map((c) => c.trim())
      .find((c) => c.startsWith('smart_mall_csrf='));
    return match ? decodeURIComponent(match.slice('smart_mall_csrf='.length)) : null;
  } catch {
    return null;
  }
}

/** 优先使用 Cookie 中的 CSRF 值，再兼容本地存储；是否校验由服务端决定。 */
function getCsrfToken(): string | null {
  const fromCookie = readCsrfCookie();
  if (fromCookie) return fromCookie;
  try {
    return typeof localStorage !== 'undefined' && localStorage ? localStorage.getItem('csrfToken') : null;
  } catch {
    return null;
  }
}

// 请求拦截器 - 添加token和其他必要头信息
service.interceptors.request.use(async config => {
  const token = getLocalToken();

  // 检查Token是否即将过期，如果是则先刷新
  if (token && errorHandler.isTokenExpiringSoon(token)) {
    // 避免在刷新接口上触发刷新，防止无限循环
    if (!config.url?.includes('refresh')) {
      await errorHandler.autoRefreshToken();
      // 刷新成功后获取新token
      const newToken = getLocalToken();
      if (newToken) {
        config.headers.Authorization = `Bearer ${newToken}`;
      }
    }
  }

  // 此处仍使用进入拦截器时的 token，会覆盖上方刷新分支写入的新值；当前行为待另行修复。
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }

  // 携带 CSRF Token 头（支持双提交校验）
  const csrfToken = getCsrfToken();
  if (csrfToken) {
    config.headers['X-CSRF-Token'] = csrfToken;
  }

  // 每次写请求生成新键，且会覆盖调用方传入的键；本层不保留重试键，也不保证服务端支持幂等。
  if (['POST', 'PUT', 'DELETE', 'PATCH'].includes(config.method?.toUpperCase() ?? '')) {
    const idempotencyKey = generateUUID();
    config.headers['Idempotency-Key'] = idempotencyKey;
    // 生产环境中应该使用专业的日志系统
    if (import.meta.env.DEV) {
      console.log('添加Idempotency-Key:', idempotencyKey, '请求URL:', config.url, '方法:', config.method);
    }
  }

  // 添加链路头 X-Trace-Id
  const traceId = generateTraceId();
  config.headers['X-Trace-Id'] = traceId;
  // 生产环境中应该使用专业的日志系统
  if (import.meta.env.DEV) {
    console.log('添加X-Trace-Id:', traceId);
  }

  return config;
}, error => {
  return Promise.reject(error);
});

// HTTP 失败交给统一提示处理；本拦截器不重发请求，错误继续交给调用方。
service.interceptors.response.use(response => {
  // 204 无响应体（如 DELETE 成功）时 axios 会把 data 置为空字符串/空值，直接放过
  if (
    response.status === 204 ||
    response.data === '' ||
    response.data === null ||
    response.data === undefined
  ) {
    return response.data;
  }

  // 业务码判定（code 为字符串，'0' 才是成功）
  assertBusinessSuccess(response.data);

  // 返回**信封本身**，业务层再用 unwrapEnvelope 解一层
  return response.data;
}, error => {
  // 支持在请求配置中声明 silent / skipErrorHandler，静默处理不打扰用户
  const config = error?.config as (AxiosRequestConfig & { silent?: boolean; skipErrorHandler?: boolean }) | undefined;
  if (!config?.silent && !config?.skipErrorHandler) {
    errorHandler.handleError(error);
  }
  return Promise.reject(error);
});

const apiClient = service as unknown as ApiClient;

export default apiClient;
