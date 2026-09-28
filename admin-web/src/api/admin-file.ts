import apiClient from './apiClient'
import { ADMIN_FILE_ENDPOINTS } from './endpoints'
import { unwrapEnvelope } from './envelope'
import type { ProductMediaUploadResponse } from './admin-product'

/**
 * 管理端 —— 文件（媒体）接口。
 *
 * 对应后端 `file` 模块：`AdminProductFileController`（读内容）与
 * `AdminProductFileUploadController`（上传）。两个方法都要求 `catalog:manage`。
 *
 * ⚠️ **上传必须绕开 axios 的全局 JSON 头**，原因见 `uploadProductMedia` 的注释。
 */

/** 上传限制（与后端 `ProductMediaUploadService` 对齐，用于页面前置提示） */
export const PRODUCT_MEDIA_UPLOAD = {
  /** 单文件上限 10 MiB */
  maxBytes: 10 * 1024 * 1024,
  /** 允许的扩展名（后端按扩展名判定，并要求与声明 MIME 一致、文件头魔数也匹配） */
  extensions: ['.png', '.jpg', '.jpeg', '.webp', '.mp4', '.pdf'],
  /** 供 `<input type="file">` / `el-upload` 使用的 accept */
  accept: '.png,.jpg,.jpeg,.webp,.mp4,.pdf',
} as const

export const adminFileApi = {
  /**
   * 上传商品媒体：POST /admin/files/product-media（multipart，字段名 `file`），成功 **201**。
   *
   * ⚠️ **这里必须显式阻止 axios 把 FormData 序列化成 JSON。**
   *
   * `apiClient` 创建时带了默认头 `Content-Type: application/json`，而 axios 1.x 的
   * `transformRequest` 逻辑是：**只要 `Content-Type` 含 `application/json`、
   * 且 `data` 是 FormData，就把 FormData 转成 JSON 字符串**（见
   * `node_modules/axios/lib/defaults/index.js` 的 `isFormData` 分支）。
   * 那样发出去的是 JSON 文本而非 multipart，Spring 侧会直接解析失败。
   *
   * 所以这里做两件事：
   * 1. 显式声明 `Content-Type: multipart/form-data` —— 使上述分支不成立，FormData 原样保留；
   * 2. `transformRequest` 换成**透传**（只对本次请求生效），双保险。
   *
   * 至于 multipart 的 `boundary`：axios 在浏览器环境的 `resolveConfig` 里，
   * 发现 `data` 是 FormData 会把 `Content-Type` 置空，交给浏览器自行补上带 boundary 的头，
   * 因此**不要**手工拼 boundary。
   */
  async uploadProductMedia(file: File): Promise<ProductMediaUploadResponse> {
    const formData = new FormData()
    formData.append('file', file)

    const raw = await apiClient.post<unknown>(ADMIN_FILE_ENDPOINTS.upload, formData, {
      headers: { 'Content-Type': 'multipart/form-data' },
      transformRequest: [(data: unknown) => data],
      timeout: 60000,
    })
    return unwrapEnvelope<ProductMediaUploadResponse>(raw)
  },
}

export default adminFileApi
