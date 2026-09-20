/// <reference types="vite/client" />

interface ImportMetaEnv {
  readonly VITE_APP_TITLE: string
  readonly VITE_APP_ENV: 'development' | 'test' | 'staging' | 'production'
  readonly VITE_API_BASE_URL: string
  readonly VITE_REQUEST_TIMEOUT_MS: string
  readonly VITE_UPLOAD_TIMEOUT_MS: string
  readonly VITE_ENABLE_MOCK: 'true' | 'false'
  readonly VITE_ENABLE_DEVTOOLS: 'true' | 'false'
  readonly VITE_RELEASE: string
}

interface ImportMeta {
  readonly env: ImportMetaEnv
}

declare module '*.svg' {
  const src: string
  export default src
}

declare module '*.vue' {
  import type { DefineComponent } from 'vue'
  const component: DefineComponent<object, object, unknown>
  export default component
}
