/** 浏览器 MSW 入口：按业务域真实 API 开关排除对应处理器；未排除的推荐、助手等演示处理器仍会注册。 */
import { setupWorker } from 'msw/browser'
import { runtimeConfig } from '@/app/runtime-config'
import {
  accountHandlers,
  cartHandlers,
  catalogAndCommerceHandlers,
  categoryHandlers,
  checkoutPreviewHandlers,
  orderHandlers,
  productHandlers,
  searchHandlers,
} from './handlers'

const handlers = [
  ...(runtimeConfig.VITE_USE_REAL_ACCOUNT_API ? [] : accountHandlers),
  ...(runtimeConfig.VITE_USE_REAL_CATEGORY_API ? [] : categoryHandlers),
  ...(runtimeConfig.VITE_USE_REAL_PRODUCT_API ? [] : productHandlers),
  ...(runtimeConfig.VITE_USE_REAL_CART_API ? [] : cartHandlers),
  ...(runtimeConfig.VITE_USE_REAL_CHECKOUT_API ? [] : checkoutPreviewHandlers),
  ...(runtimeConfig.VITE_USE_REAL_ORDER_API ? [] : orderHandlers),
  ...(runtimeConfig.VITE_USE_REAL_SEARCH_API ? [] : searchHandlers),
  ...catalogAndCommerceHandlers,
]

export const worker = setupWorker(...handlers)
