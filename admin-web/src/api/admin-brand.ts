import apiClient from './apiClient'
import { ADMIN_BRAND_ENDPOINTS } from './endpoints'
import { unwrapEnvelope } from './envelope'

/**
 * 管理端 —— 品牌接口。
 *
 * 路径全部取自 `./endpoints.ts`，响应统一用 `unwrapEnvelope` 解一层信封。
 * 后端方法标注 `@PreAuthorize("hasAuthority('catalog:manage')")`。
 *
 * 与分类接口同构：提供列表 / 新增 / 编辑 / 启停 / 删除。
 *
 * 乐观锁：编辑 / 启停 / 删除都必须带上目标行的 `version`，版本不一致时后端返回 `ERR-006`。
 * 业务规则：**必须先停用才能删除**；停用时尚有在售商品会被拒绝，均返回 `ERR-007`。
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

/**
 * 新增品牌请求体（编码由前端提交，创建后不可修改）。
 *
 * ⚠️ 实测：后端会把 `code` **规范化为大写**（提交 `nike_cn` → 返回 `NIKE_CN`），
 * 表单侧已加提示，新增后以列表返回值为准。
 */
export interface CreateBrandPayload {
  code: string
  name: string
  description?: string | null
  sort?: number
}

/**
 * 编辑品牌请求体（部分更新，只传要改的字段）。
 *
 * 后端 `description` 用 `JsonNode` 区分「未传」与「传 null」：
 * **不传该键 = 不修改**，**传 `null` = 清空**，传字符串 = 覆盖。
 * 因此省略 `description` 与传 `null` 语义不同，调用方需明确意图。
 * `code` 不在契约内（后端 PATCH 不接受 code）。
 */
export interface UpdateBrandPayload {
  name?: string
  description?: string | null
  sort?: number
  /** 乐观锁版本号 */
  version?: number
}

/** 启用 / 停用请求体 */
export interface UpdateBrandStatusPayload {
  enabled: boolean
  version: number
}

/** 管理端品牌管理接口集合 */
export const adminBrandApi = {
  /** 品牌列表：GET /admin/brands */
  async listBrands(): Promise<AdminBrandResponse[]> {
    const raw = await apiClient.get<unknown>(ADMIN_BRAND_ENDPOINTS.list)
    // `data` 为 null 时兜底为空数组
    const data = unwrapEnvelope<AdminBrandResponse[] | null>(raw)
    return data ?? []
  },

  /** 新增品牌：POST /admin/brands */
  async createBrand(payload: CreateBrandPayload): Promise<AdminBrandResponse> {
    const raw = await apiClient.post<unknown>(ADMIN_BRAND_ENDPOINTS.create, payload)
    return unwrapEnvelope<AdminBrandResponse>(raw)
  },

  /** 编辑品牌：PATCH /admin/brands/{brandId} */
  async updateBrand(
    brandId: string,
    payload: UpdateBrandPayload,
  ): Promise<AdminBrandResponse> {
    const raw = await apiClient.patch<unknown>(ADMIN_BRAND_ENDPOINTS.update(brandId), payload)
    return unwrapEnvelope<AdminBrandResponse>(raw)
  },

  /** 启用 / 停用：PATCH /admin/brands/{brandId}/status */
  async updateBrandStatus(
    brandId: string,
    payload: UpdateBrandStatusPayload,
  ): Promise<AdminBrandResponse> {
    const raw = await apiClient.patch<unknown>(
      ADMIN_BRAND_ENDPOINTS.updateStatus(brandId),
      payload,
    )
    return unwrapEnvelope<AdminBrandResponse>(raw)
  },

  /**
   * 删除品牌：DELETE /admin/brands/{brandId}?version=N（成功 204 无响应体）。
   *
   * ⚠️ 业务规则：**必须先停用才能删除**；停用态若仍被商品引用同样会被拒绝。
   * 两者都返回 `ERR-007`，页面侧已据此禁用启用态行的删除按钮。
   */
  async deleteBrand(brandId: string, version: number): Promise<void> {
    await apiClient.delete<unknown>(ADMIN_BRAND_ENDPOINTS.remove(brandId, version))
  },
}

export default adminBrandApi
