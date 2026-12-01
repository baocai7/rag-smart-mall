import type { AdminRole } from '@/types/auth'

export {}

/** 手写路由元信息扩展；页面标识供壳层展示，鉴权字段的实际作用以 guards 实现为准。 */
declare module 'vue-router' {
  interface RouteMeta {
    title?: string
    pageId?: string
    pageTitle?: string
    prototypeFile?: string
    authCaption?: string
    requiresAuth?: boolean
    requiresAdminAuth?: boolean
    roles?: AdminRole[]
  }
}
