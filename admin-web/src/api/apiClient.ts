import axios from 'axios';
import type { AxiosInstance, AxiosRequestConfig } from 'axios';
import { errorHandler } from '../utils/errorHandler';

// 使用环境变量配置 API 基础 URL
const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || '/api/v1';

// 后端统一响应结构
export interface ApiResponse<T = unknown> {
  code: number;
  message?: string;
  data?: T;
}

// 响应拦截器最终返回 response.data，因此调用方拿到的是业务数据而非 AxiosResponse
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
  timeout: 30000, // 添加超时设置
  withCredentials: true // 根据需要设置
});

// 生成UUID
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

// 请求拦截器 - 添加token和其他必要头信息
service.interceptors.request.use(async config => {
  const token = localStorage.getItem('token');

  // 检查Token是否即将过期，如果是则先刷新
  if (token && errorHandler.isTokenExpiringSoon(token)) {
    // 避免在刷新接口上触发刷新，防止无限循环
    if (!config.url?.includes('refresh')) {
      await errorHandler.autoRefreshToken();
      // 刷新成功后获取新token
      const newToken = localStorage.getItem('token');
      if (newToken) {
        config.headers.Authorization = `Bearer ${newToken}`;
      }
    }
  }

  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }

  // 添加Idempotent-Key（所有写操作都需要）
  if (['POST', 'PUT', 'DELETE', 'PATCH'].includes(config.method?.toUpperCase() ?? '')) {
    const idempotentKey = generateUUID();
    config.headers['Idempotent-Key'] = idempotentKey;
    // 生产环境中应该使用专业的日志系统
    if (import.meta.env.DEV) {
      console.log('添加Idempotent-Key:', idempotentKey, '请求URL:', config.url, '方法:', config.method);
    }
  }

  // 添加Trace-Id
  const traceId = generateTraceId();
  config.headers['Trace-Id'] = traceId;
  // 生产环境中应该使用专业的日志系统
  if (import.meta.env.DEV) {
    console.log('添加Trace-Id:', traceId);
  }

  return config;
}, error => {
  return Promise.reject(error);
});

// 响应拦截器 - 统一错误处理
service.interceptors.response.use(response => {
  // 直接返回完整的响应对象，让调用方处理
  return response.data;
}, error => {
  // 使用 errorHandler 处理错误
  errorHandler.handleError(error);
  return Promise.reject(error);
});

const apiClient = service as unknown as ApiClient;

export default apiClient;
