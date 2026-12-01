/// <reference types="vite/client" />

/** 手写的 Vite 公开配置类型；运行时字符串转换与约束由 app/runtime-config 负责，声明本身不校验。 */
interface ImportMetaEnv {
  readonly VITE_APP_TITLE: string
  readonly VITE_APP_ENV: 'development' | 'test' | 'staging' | 'production'
  readonly VITE_API_BASE_URL: string
  readonly VITE_REQUEST_TIMEOUT_MS: string
  readonly VITE_UPLOAD_TIMEOUT_MS: string
  readonly VITE_SSE_FIRST_EVENT_TIMEOUT_MS: string
  readonly VITE_SSE_HEARTBEAT_TIMEOUT_MS: string
  readonly VITE_ENABLE_MOCK: 'true' | 'false'
  /** When true with MSW on, auth / users/me / addresses bypass MSW to the Vite proxy. */
  readonly VITE_USE_REAL_ACCOUNT_API?: 'true' | 'false'
  /** When true with MSW on, GET /categories bypasses MSW to the Vite proxy. */
  readonly VITE_USE_REAL_CATEGORY_API?: 'true' | 'false'
  /** When true with MSW on, brands / products list+detail bypass MSW to the Vite proxy. */
  readonly VITE_USE_REAL_PRODUCT_API?: 'true' | 'false'
  /** When true with MSW on, cart CRUD bypasses MSW to the Vite proxy (login required). */
  readonly VITE_USE_REAL_CART_API?: 'true' | 'false'
  /** When true with MSW on, checkout-previews + POST /orders bypass MSW. */
  readonly VITE_USE_REAL_CHECKOUT_API?: 'true' | 'false'
  /** When true with MSW on, order list/detail + mock-pay + cancel/confirm bypass MSW (Day25–27). */
  readonly VITE_USE_REAL_ORDER_API?: 'true' | 'false'
  /** When true with MSW on, GET /search/products bypasses MSW to the Vite proxy (Day34D). */
  readonly VITE_USE_REAL_SEARCH_API?: 'true' | 'false'
  readonly VITE_ENABLE_DEVTOOLS: 'true' | 'false'
  readonly VITE_RELEASE: string
}

interface ImportMeta {
  readonly env: ImportMetaEnv
}

declare module '*.vue' {
  import type { DefineComponent } from 'vue'
  const component: DefineComponent<object, object, unknown>
  export default component
}
