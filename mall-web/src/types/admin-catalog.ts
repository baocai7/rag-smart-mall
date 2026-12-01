/** 商城内保留的后台商品演示模型；mysqlVersion/esVersion 是展示字段，不由类型声明执行索引同步。 */
export type ProductAdminStatus = 'DRAFT' | 'PENDING_REVIEW' | 'ON_SALE' | 'OFF_SALE'

export type AdminBrand = {
  id: string
  name: string
  sort: number
  enabled: boolean
}

export type AdminCategory = {
  id: string
  name: string
  parentId?: string
  sort: number
  enabled: boolean
  productCount: number
}

export type AdminProductRow = {
  id: string
  title: string
  brand: string
  cover: string
  categoryId: string
  categoryName: string
  skuCount: number
  status: ProductAdminStatus
  mysqlVersion: number
  esVersion: number
  updatedAt: string
  price: string
}

export type AdminSkuDraft = {
  id: string
  code: string
  specs: Record<string, string>
  price: string
  stockHint: number
  onSale: boolean
}

export type AdminProductDetail = {
  id: string
  title: string
  brand: string
  categoryId: string
  categoryName: string
  cover: string
  images: string[]
  sellingPoints: string[]
  description: string
  usageSummary: string
  status: ProductAdminStatus
  mysqlVersion: number
  esVersion: number
  updatedAt: string
  skus: AdminSkuDraft[]
  specAxes: Array<{ name: string; values: string[] }>
}

export type AdminProductQuery = {
  q?: string
  categoryId?: string
  status?: ProductAdminStatus | ''
  page?: number
  size?: number
}

export type IndexJobStatus = 'IDLE' | 'RUNNING' | 'SUCCESS' | 'FAILED'

export type IndexSyncRow = {
  productId: string
  title: string
  mysqlVersion: number
  esVersion: number
  lastSyncedAt: string | null
  jobStatus: IndexJobStatus
  lastError?: string
}

export const PRODUCT_STATUS_LABEL: Record<ProductAdminStatus, string> = {
  DRAFT: '草稿',
  PENDING_REVIEW: '待审核',
  ON_SALE: '在售',
  OFF_SALE: '下架',
}

export const INDEX_JOB_LABEL: Record<IndexJobStatus, string> = {
  IDLE: '空闲',
  RUNNING: '同步中',
  SUCCESS: '已同步',
  FAILED: '失败',
}
