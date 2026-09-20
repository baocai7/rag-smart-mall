import axios from 'axios'
import { runtimeConfig } from '@/app/runtime-config'
import { unwrapEnvelope } from './error'

export const refreshClient = axios.create({
  baseURL: runtimeConfig.VITE_API_BASE_URL,
  timeout: runtimeConfig.VITE_REQUEST_TIMEOUT_MS,
  withCredentials: true,
})

refreshClient.interceptors.response.use(
  (res) => unwrapEnvelope(res.data),
  (error) => Promise.reject(error),
)
