import apiClient from './apiClient'
import { ADMIN_ATTRIBUTE_ENDPOINTS } from './endpoints'
import { unwrapEnvelope } from './envelope'

/**
 * 管理端 —— 属性接口。
 *
 * 路径全部取自 `./endpoints.ts`，响应统一用 `unwrapEnvelope` 解一层信封。
 * 后端方法标注 `@PreAuthorize("hasAuthority('catalog:manage')")`。
 *
 * ⚠️ 后端**只提供列表接口**（两个 GET），没有新增 / 编辑 / 删除，
 * 因此本模块只有查询方法，页面为只读。
 *
 * 数据来源（`V1__baseline_schema.sql`）：
 * - `mall_attribute` —— 全局属性字典（编码唯一、名称、值类型、单位、选项、状态）；
 * - `mall_category_attribute` —— 分类维度的属性模板（是否必填 / 是否影响 SKU / 排序）。
 */

/**
 * 全局属性字典元素（`GET /admin/attributes`）。
 *
 * ⚠️ 实测（对照后端源码 + 建表 SQL）：`value_type` 的 CHECK 约束**只有 4 个取值**：
 * `TEXT` / `NUMBER` / `BOOLEAN` / `OPTION`，页面侧按此做中文映射。
 *
 * ⚠️ Jackson 默认**省略值为 null 的字段**，`unit` / `optionJson` 为 null 时响应里不带该键，
 * 故声明为可选。
 */
export interface AdminAttributeResponse {
  id: string
  code: string
  name: string
  /** 值类型：TEXT / NUMBER / BOOLEAN / OPTION */
  valueType: string
  unit?: string | null
  /**
   * 选项（仅 `OPTION` 类型有值）。
   *
   * ⚠️ 后端该字段标了 `@JsonRawValue`，**被原样内联进 JSON**：
   * 前端收到的是**已解析好的数组**（如 `["红","蓝"]`）或 `null`，
   * **不要对它做 `JSON.parse`**。为兼容极端情况声明为 `unknown`，
   * 消费方需先 `Array.isArray` 判定；若拿到字符串则容错尝试解析。
   */
  optionJson?: unknown
  enabled: boolean
}

/**
 * 分类属性模板元素（`GET /admin/categories/{categoryId}/attributes`）。
 *
 * 注意标识字段是 `attributeId`（而非 `id`），对应 `mall_category_attribute.attribute_id`。
 */
export interface CategoryAttributeResponse {
  attributeId: string
  code: string
  name: string
  /** 值类型：TEXT / NUMBER / BOOLEAN / OPTION */
  valueType: string
  unit?: string | null
  /** 同 `AdminAttributeResponse.optionJson`，`@JsonRawValue` 内联的原始结构 */
  optionJson?: unknown
  /** 是否必填（`mall_category_attribute.required_flag`） */
  required: boolean
  /** 是否影响 SKU（`mall_category_attribute.sku_flag`） */
  sku: boolean
  /** 模板内排序（`mall_category_attribute.sort_order`） */
  sortOrder: number
}

export const adminAttributeApi = {
  /** 全局属性字典：GET /admin/attributes */
  async listAttributes(): Promise<AdminAttributeResponse[]> {
    const raw = await apiClient.get<unknown>(ADMIN_ATTRIBUTE_ENDPOINTS.list)
    // `data` 为 null 时兜底为空数组，页面展示空态
    const data = unwrapEnvelope<AdminAttributeResponse[] | null>(raw)
    return data ?? []
  },

  /** 指定分类的属性模板：GET /admin/categories/{categoryId}/attributes */
  async listCategoryAttributes(categoryId: string): Promise<CategoryAttributeResponse[]> {
    const raw = await apiClient.get<unknown>(
      ADMIN_ATTRIBUTE_ENDPOINTS.listByCategory(categoryId),
    )
    // 未配置属性模板时后端可能返回 null，兜底为空数组
    const data = unwrapEnvelope<CategoryAttributeResponse[] | null>(raw)
    return data ?? []
  },
}

export default adminAttributeApi
