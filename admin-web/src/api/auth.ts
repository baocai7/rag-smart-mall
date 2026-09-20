import apiClient from './apiClient';
import type { ApiResponse } from './apiClient';
import { withErrorHandling } from '../utils/errorHandler';

// 登录接口返回的业务数据
export interface LoginData {
  token: string;
  userId: number | string;
  username: string;
  realName?: string;
  role?: string | number;
}

export const authApi = {
  // 用户登录
  login: withErrorHandling((username: string, password: string) => {
    // 添加参数验证
    if (!username) throw new Error('用户名不能为空');
    if (!password) throw new Error('密码不能为空');
    // 创建URLSearchParams对象来格式化参数
    const params = new URLSearchParams();
    params.append('username', username);
    params.append('password', password);
    return apiClient.post<ApiResponse<LoginData>>('/users/login', params, {
      headers: {
        'Content-Type': 'application/x-www-form-urlencoded'
      }
    });
  }),

  // 用户登出
  logout: withErrorHandling((token: string) => {
    // 创建URLSearchParams对象来格式化参数
    const params = new URLSearchParams();
    params.append('token', token);
    return apiClient.post<ApiResponse<null>>('/users/logout', params, {
      headers: {
        'Content-Type': 'application/x-www-form-urlencoded'
      }
    });
  }),

  // 刷新token
  refreshToken: withErrorHandling((oldToken: string) => {
    if (!oldToken) throw new Error('旧token不能为空');
    return apiClient.post<ApiResponse<{ token: string }>>('/auth/refresh', { token: oldToken });
  })
};

export default authApi;
