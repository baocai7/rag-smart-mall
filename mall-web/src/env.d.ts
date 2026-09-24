/// <reference types="vite/client" />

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
