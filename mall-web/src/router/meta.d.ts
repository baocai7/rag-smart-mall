import type { AdminRole } from '@/types/auth'

export {}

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
