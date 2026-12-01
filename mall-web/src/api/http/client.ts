/**
 * 主业务 Axios HTTP 客户端实例。
 * 统一配置基础路径、请求超时时间与跨域凭证（Cookie），由拦截器模块增强鉴权、重试与解包能力。
 */
import axios from 'axios'
import { runtimeConfig } from '@/app/runtime-config'

/** 全局主业务 HTTP 请求实例 */
export const httpClient = axios.create({
  baseURL: runtimeConfig.VITE_API_BASE_URL,
  timeout: runtimeConfig.VITE_REQUEST_TIMEOUT_MS,
  withCredentials: true,
})
