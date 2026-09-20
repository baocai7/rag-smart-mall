import axios from 'axios'
import { runtimeConfig } from '@/app/runtime-config'

export const httpClient = axios.create({
  baseURL: runtimeConfig.VITE_API_BASE_URL,
  timeout: runtimeConfig.VITE_REQUEST_TIMEOUT_MS,
  withCredentials: true,
})
