/**
 * Element Plus 提示、错误分流与令牌预刷新工具；界面提示和本地过期判断不能代替服务端认证。
 */
import { ElMessage, ElMessageBox, ElNotification } from 'element-plus';
import apiClient from '../api/apiClient';
import { resolveApiErrorMessage } from '../api/error-messages';
import { AUTH_ENDPOINTS } from '../api/endpoints';
import type { ApiResponse } from '../api/apiClient';
import type { AuthSessionResponse } from '@/types/auth';

export interface ErrorHandlerOptions {
  showMessage?: boolean;
  showNotification?: boolean;
  logError?: boolean;
}

export interface HandlerMessageOptions {
  duration?: number;
  showNotification?: boolean;
}

export interface ConfirmDialogOptions {
  confirmButtonText?: string;
  cancelButtonText?: string;
  type?: 'success' | 'info' | 'warning' | 'error';
}

export interface PromptDialogOptions extends ConfirmDialogOptions {
  inputPattern?: RegExp | null;
  inputErrorMessage?: string;
  inputType?: string;
  inputPlaceholder?: string;
}

// 用于安全读取 axios 错误对象上的字段（保持与原 JS 实现一致的读取语义）
interface ApiErrorShape {
  response?: { status: number; data?: { message?: string } };
  request?: unknown;
  message?: string;
}

interface ValidationErrorItem {
  field?: string;
  message?: string;
}

type MessageType = 'success' | 'info' | 'warning' | 'error';

class ErrorHandler {
  private errorCodes: Record<number, string> = {
    400: '请求参数错误',
    401: '未授权，请重新登录',
    403: '拒绝访问',
    404: '请求资源不存在',
    405: '请求方法不允许',
    408: '请求超时',
    409: '资源冲突',
    422: '数据验证失败',
    429: '请求过于频繁',
    500: '服务器内部错误',
    502: '网关错误',
    503: '服务不可用',
    504: '网关超时'
  };
  private refreshTokenPromise: Promise<ApiResponse<AuthSessionResponse>> | null = null;
  private tokenRefreshThreshold = 300; // Token过期前5分钟自动刷新

  private isUnauthorizedHandling = false;

  // 仅解码 JWT 载荷中的 exp 用于本地提示，不验签，也不证明会话有效。
  parseTokenExpiration(token: string): number | null {
    try {
      const payload = token.split('.')[1];
      if (!payload) return null;
      // JWT使用Base64URL编码，需要转换为标准Base64
      const base64Payload = payload
        .replace(/-/g, '+')
        .replace(/_/g, '/');
      // 处理可能缺失的填充字符
      const paddedPayload = base64Payload.padEnd(base64Payload.length + (4 - base64Payload.length % 4) % 4, '=');
      const decoded = JSON.parse(atob(paddedPayload)) as { exp: number };
      return decoded.exp * 1000; // 返回毫秒时间戳
    } catch (error) {
      console.error('解析Token失败:', error);
      return null;
    }
  }

  // 检查Token是否即将过期（剩余时间少于阈值）
  isTokenExpiringSoon(token: string): boolean {
    const expTime = this.parseTokenExpiration(token);
    if (!expTime) return false;
    const now = Date.now();
    return (expTime - now) < (this.tokenRefreshThreshold * 1000);
  }

  // 获取Token剩余时间（秒）
  getTokenRemainingTime(token: string): number {
    const expTime = this.parseTokenExpiration(token);
    if (!expTime) return 0;
    return Math.max(0, Math.floor((expTime - Date.now()) / 1000));
  }

  // 合并同时发起的刷新请求；成功只写 localStorage，不同步 Pinia 的 token ref，也不重放原请求。
  async autoRefreshToken(): Promise<string | null> {
    const token = localStorage.getItem('token');
    if (!token) return null;

    // 如果正在刷新，等待同一个 promise 并解出 token
    if (this.refreshTokenPromise) {
      const pending = await this.refreshTokenPromise;
      return pending && pending.code === '0' && pending.data ? pending.data.accessToken : null;
    }

    try {
      // 契约：POST /auth/refresh 无请求体，返回 AuthSessionResponse（业务码为字符串 '0'）
      this.refreshTokenPromise = apiClient.post<ApiResponse<AuthSessionResponse>>(
        AUTH_ENDPOINTS.refresh
      );
      const response = await this.refreshTokenPromise;

      if (response.code === '0' && response.data?.accessToken) {
        // 刷新成功，更新token和csrfToken
        localStorage.setItem('token', response.data.accessToken);
        if (response.data.csrfToken) {
          localStorage.setItem('csrfToken', response.data.csrfToken);
        }
        ElMessage.success('登录状态已刷新');
        return response.data.accessToken;
      } else {
        throw new Error('Token刷新失败');
      }
    } catch (error) {
      console.warn('Token刷新未能成功:', error);
      // 仅当本地 Token 确实已超时失效时才强制退出，避免预刷新偶发异常误踢用户登录态
      if (this.getTokenRemainingTime(token) <= 0) {
        this.handleUnauthorized();
      }
      return null;
    } finally {
      this.refreshTokenPromise = null;
    }
  }

  /** 将 HTTP/网络/普通错误转为提示；401 进入统一过期对话框，403/429 使用警告；返回文案供调用方复用。 */
  handleError(error: unknown, options: ErrorHandlerOptions = {}): string | undefined {
    const { showMessage = true, showNotification = false, logError = true } = options;

    if (logError) {
      console.error('Error occurred:', error);
    }

    let message = '操作失败';
    let type: MessageType = 'error';

    const err = error as ApiErrorShape;

    if (err.response) {
      const { status } = err.response;
      // 错误码 → 中文（含 ERR-xxx 业务码与 401/403 等 HTTP 状态），未命中回退 status 文案
      message = resolveApiErrorMessage(error, this.errorCodes[status] || `请求失败 (${status})`);

      if (status === 401) {
        this.handleUnauthorized();
        return;
      }

      if (status === 403) {
        // 403 表示无权访问特定资源或功能尚未开放，会话依然有效，绝不清除 Token 或强制登出
        message = resolveApiErrorMessage(error, '拒绝访问：您没有该操作权限或功能尚未开放');
        type = 'warning';
      }

      if (status === 429) {
        message = '操作过于频繁，请稍后再试';
        type = 'warning';
      }
    } else if (err.request) {
      message = '网络连接失败，请检查网络设置';
    } else if (err.message) {
      message = err.message;
    }

    if (showNotification) {
      ElNotification({
        title: '操作失败',
        message,
        type,
        duration: 5000
      });
    } else if (showMessage) {
      ElMessage({
        message,
        type,
        duration: 3000
      });
    }

    return message;
  }

  /** 防止重复弹窗；确认回调中清本地 token/userInfo 并整页跳转登录，不调用服务端 logout。 */
  handleUnauthorized(): void {
    if (this.isUnauthorizedHandling) return;
    this.isUnauthorizedHandling = true;
    ElMessageBox.alert('您的登录已过期，请重新登录', '提示', {
      confirmButtonText: '确定',
      type: 'warning',
      callback: () => {
        this.isUnauthorizedHandling = false;
        localStorage.removeItem('token');
        localStorage.removeItem('userInfo');
        window.location.href = '/login';
      }
    });
  }

  handleNetworkError(): void {
    ElMessage({
      message: '网络连接失败，请检查网络设置',
      type: 'error',
      duration: 5000
    });
  }

  handleTimeout(): void {
    ElMessage({
      message: '请求超时，请稍后重试',
      type: 'warning',
      duration: 3000
    });
  }

  /** 整理数组或字段对象的错误消息；当前使用 HTML 模式展示，输入内容是否可信需由调用方保证。 */
  handleValidationError(errors: unknown): void {
    const messages: string[] = [];

    if (Array.isArray(errors)) {
      errors.forEach(error => {
        const item = error as ValidationErrorItem;
        if (item.field && item.message) {
          messages.push(`${item.field}: ${item.message}`);
        } else {
          messages.push(item.message || String(error));
        }
      });
    } else if (typeof errors === 'object') {
      const record = errors as Record<string, unknown>;
      Object.keys(record).forEach(field => {
        messages.push(`${field}: ${record[field]}`);
      });
    }

    if (messages.length > 0) {
      ElMessage({
        message: messages.join('\n'),
        type: 'error',
        duration: 5000,
        dangerouslyUseHTMLString: true
      });
    }
  }

  handleSuccess(message: string, options: HandlerMessageOptions = {}): void {
    const { duration = 3000, showNotification = false } = options;

    if (showNotification) {
      ElNotification({
        title: '操作成功',
        message,
        type: 'success',
        duration
      });
    } else {
      ElMessage({
        message,
        type: 'success',
        duration
      });
    }
  }

  handleWarning(message: string, options: HandlerMessageOptions = {}): void {
    const { duration = 3000, showNotification = false } = options;

    if (showNotification) {
      ElNotification({
        title: '提示',
        message,
        type: 'warning',
        duration
      });
    } else {
      ElMessage({
        message,
        type: 'warning',
        duration
      });
    }
  }

  handleInfo(message: string, options: HandlerMessageOptions = {}): void {
    const { duration = 3000, showNotification = false } = options;

    if (showNotification) {
      ElNotification({
        title: '提示',
        message,
        type: 'info',
        duration
      });
    } else {
      ElMessage({
        message,
        type: 'info',
        duration
      });
    }
  }

  /** 透传确认弹窗 Promise，用户取消会拒绝；调用方应区分取消与业务失败。 */
  confirm(message: string, title = '确认', options: ConfirmDialogOptions = {}): ReturnType<typeof ElMessageBox.confirm> {
    const {
      confirmButtonText = '确定',
      cancelButtonText = '取消',
      type = 'warning'
    } = options;

    return ElMessageBox.confirm(message, title, {
      confirmButtonText,
      cancelButtonText,
      type
    });
  }

  alert(message: string, title = '提示', options: ConfirmDialogOptions = {}): ReturnType<typeof ElMessageBox.alert> {
    const {
      confirmButtonText = '确定',
      type = 'info'
    } = options;

    return ElMessageBox.alert(message, title, {
      confirmButtonText,
      type
    });
  }

  /** 透传输入弹窗配置及 Promise；本方法不提交输入内容到业务接口。 */
  prompt(message: string, title = '输入', options: PromptDialogOptions = {}): ReturnType<typeof ElMessageBox.prompt> {
    const {
      confirmButtonText = '确定',
      cancelButtonText = '取消',
      inputPattern = null,
      inputErrorMessage = '输入格式不正确',
      inputType = 'text',
      inputPlaceholder = ''
    } = options;

    return ElMessageBox.prompt(message, title, {
      confirmButtonText,
      cancelButtonText,
      inputPattern: inputPattern ?? undefined,
      inputErrorMessage,
      inputType,
      inputPlaceholder
    });
  }
}

export const errorHandler = new ErrorHandler();

/** 捕获异步函数中的同步抛错/Promise 拒绝，显示提示后继续抛出，不吞掉业务失败。 */
export const withErrorHandling = <TArgs extends unknown[], TResult>(
  fn: (...args: TArgs) => Promise<TResult>,
  options: ErrorHandlerOptions = {}
) => {
  return async (...args: TArgs): Promise<TResult> => {
    try {
      return await fn(...args);
    } catch (error) {
      errorHandler.handleError(error, options);
      throw error;
    }
  };
};

/** 仅在 fn 返回的 Promise 上挂 catch；fn 若同步抛错，不会进入此 catch。 */
export const withAsyncErrorHandling = <TArgs extends unknown[], TResult>(
  fn: (...args: TArgs) => Promise<TResult>,
  options: ErrorHandlerOptions = {}
) => {
  return (...args: TArgs): Promise<TResult> => {
    return fn(...args).catch(error => {
      errorHandler.handleError(error, options);
      throw error;
    });
  };
};

export default {
  ErrorHandler,
  errorHandler,
  withErrorHandling,
  withAsyncErrorHandling
};
