/// <reference types="vite/client" />

/** 手写环境变量类型；只帮助编译检查，不注入默认值或验证构建时实际配置，数值配置仍以字符串读取。 */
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

/** SVG 导入在此声明为资源 URL 字符串，具体构建处理由 Vite 决定。 */
declare module '*.svg' {
  const src: string
  export default src
}

/** 为 Vue 单文件组件提供通用导入类型，不在此声明具体组件 props。 */
declare module '*.vue' {
  import type { DefineComponent } from 'vue'
  const component: DefineComponent<object, object, unknown>
  export default component
}
