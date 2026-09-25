import apiClient from './apiClient'
import { ADMIN_BRAND_ENDPOINTS } from './endpoints'
import { unwrapEnvelope } from './envelope'

/**
 * 管理端 —— 品牌接口。
 *
 * 路径取自 `./endpoints.ts`，响应统一用 `unwrapEnvelope` 解一层信封。
 * 当前仅提供列表：GET /admin/brands（品牌的新增 / 编辑后端尚未开放）。
 */

/**
 * 后端品牌 DTO（`GET /admin/brands` 的元素）。
 *
 * ⚠️ 实测（2026-09-24 联调）：Jackson 默认**省略值为 null 的字段**，
 * `logoFileId` / `description` 为 null 时响应里不带该键，故声明为可选。
 */
export interface AdminBrandResponse {
  id: string
  code: string
  name: string
  logoFileId?: string | null
  description?: string | null
  sort: number
  enabled: boolean
  productCount: number
  version: number
}

export const adminBrandApi = {
  /** 品牌列表：GET /admin/brands */
  async listBrands(): Promise<AdminBrandResponse[]> {
    const raw = await apiClient.get<unknown>(ADMIN_BRAND_ENDPOINTS.list)
    // `data` 为 null 时兜底为空数组
    const data = unwrapEnvelope<AdminBrandResponse[] | null>(raw)
    return data ?? []
  },
}

export default adminBrandApi
