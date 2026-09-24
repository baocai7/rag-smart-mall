import apiClient from './apiClient'
import { ADMIN_CATEGORY_ENDPOINTS } from './endpoints'
import { unwrapEnvelope } from './envelope'

/**
 * 管理端 —— 商品分类接口。
 *
 * 路径全部取自 `./endpoints.ts`，响应统一用 `unwrapEnvelope` 解一层信封。
 * 后端方法标注 `@PreAuthorize("hasAuthority('catalog:manage')")`。
 *
 * 乐观锁：编辑 / 上下架 / 删除都必须带上目标行的 `version`，
 * 版本不一致时后端会拒绝（调用方按失败处理即可）。
 */

/** 后端分类 DTO（`GET /admin/categories` 的元素） */
export interface AdminCategoryResponse {
  id: string
  parentId: string | null
  code: string
  name: string
  level: number
  sort: number
  enabled: boolean
  productCount: number
  version: number
}

/** 新增分类请求体（编码由前端提交，创建后不可修改） */
export interface CreateCategoryPayload {
  code: string
  name: string
  parentId?: string
  sort?: number
}

/** 编辑分类请求体；`parentId` 传 `null` 表示移动为顶级分类 */
export interface UpdateCategoryPayload {
  name?: string
  parentId?: string | null
  sort?: number
  /** 乐观锁版本号 */
  version?: number
}

/** 启用 / 停用请求体 */
export interface UpdateCategoryStatusPayload {
  enabled: boolean
  version: number
}

export const adminCategoryApi = {
  /** 分类列表：GET /admin/categories */
  async listCategories(): Promise<AdminCategoryResponse[]> {
    const raw = await apiClient.get<unknown>(ADMIN_CATEGORY_ENDPOINTS.list)
    // 后端理论上返回数组；`data` 为 null 时兜底为空数组，页面展示空态
    const data = unwrapEnvelope<AdminCategoryResponse[] | null>(raw)
    return data ?? []
  },

  /** 新增分类：POST /admin/categories */
  async createCategory(payload: CreateCategoryPayload): Promise<AdminCategoryResponse> {
    const raw = await apiClient.post<unknown>(ADMIN_CATEGORY_ENDPOINTS.create, payload)
    return unwrapEnvelope<AdminCategoryResponse>(raw)
  },

  /** 编辑分类：PATCH /admin/categories/{id} */
  async updateCategory(
    id: string,
    payload: UpdateCategoryPayload,
  ): Promise<AdminCategoryResponse> {
    const raw = await apiClient.patch<unknown>(ADMIN_CATEGORY_ENDPOINTS.update(id), payload)
    return unwrapEnvelope<AdminCategoryResponse>(raw)
  },

  /** 启用 / 停用：PATCH /admin/categories/{id}/status */
  async updateCategoryStatus(
    id: string,
    payload: UpdateCategoryStatusPayload,
  ): Promise<AdminCategoryResponse> {
    const raw = await apiClient.patch<unknown>(ADMIN_CATEGORY_ENDPOINTS.updateStatus(id), payload)
    return unwrapEnvelope<AdminCategoryResponse>(raw)
  },

  /** 删除分类：DELETE /admin/categories/{id}?version=N（成功 204 无响应体） */
  async deleteCategory(id: string, version: number): Promise<void> {
    await apiClient.delete<unknown>(ADMIN_CATEGORY_ENDPOINTS.remove(id, version))
  },
}

export default adminCategoryApi
