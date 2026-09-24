import { setupWorker } from 'msw/browser'
import { runtimeConfig } from '@/app/runtime-config'
import { accountHandlers, catalogAndCommerceHandlers } from './handlers'

const handlers = runtimeConfig.VITE_USE_REAL_ACCOUNT_API
  ? catalogAndCommerceHandlers
  : [...accountHandlers, ...catalogAndCommerceHandlers]

export const worker = setupWorker(...handlers)
