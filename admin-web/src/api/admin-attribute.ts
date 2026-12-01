import apiClient from './apiClient'
import { ADMIN_ATTRIBUTE_ENDPOINTS } from './endpoints'
import { unwrapEnvelope } from './envelope'

/**
 * 管理端 —— 属性接口。
 *
 * 路径全部取自 `./endpoints.ts`，响应统一用 `unwrapEnvelope` 解一层信封。
 * 后端方法标注 `@PreAuthorize("hasAuthority('catalog:manage')")`。
 *
 * 已开放能力（两个 GET + 两个 POST）：
 * - 查询：全局属性字典 / 分类属性模板；
 * - 写入：新增属性、把属性绑定到分类。
 *
 * ⚠️ 后端**没有**编辑 / 删除属性，也**没有**解绑接口，故本模块不含对应方法。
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

/**
 * 新增属性请求体（`POST /admin/attributes`）。
 *
 * 后端业务规则（逐条对照 `AttributeWriteService`）：
 * - `code` 必须匹配正则 `[A-Z][A-Z0-9_]{0,63}`（首字母大写字母，其余大写字母 / 数字 / 下划线），
 *   重复时返回 `ERR-006 「Attribute code already exists.」`；
 * - `name` 长度 1..128；
 * - `valueType` 取值 `TEXT` / `NUMBER` / `BOOLEAN` / `OPTION`（后端 trim + 转大写）；
 * - `unit` ≤ 32 字符；
 * - `options` **仅 `OPTION` 允许提供**，且该类型**必须至少 1 项**，每项 1..64 字符、trim 后不得重复。
 *   非 `OPTION` 传 `options` 会被拒绝（`Only OPTION attributes may provide options.`）。
 *
 * 因此非 `OPTION` 时调用方应**省略该字段**（而非传空数组 / null）。
 */
export interface CreateAttributePayload {
  code: string
  name: string
  valueType: string
  unit?: string | null
  options?: string[] | null
}

/**
 * 把属性绑定到分类的请求体（`POST /admin/categories/{categoryId}/attributes`）。
 *
 * `attributeId` 为**无符号十进制整数字符串**（后端 `Long.parseUnsignedLong`，非法值 `ERR-001`）。
 */
export interface BindCategoryAttributePayload {
  /** 属性 ID（十进制字符串） */
  attributeId: string
  /** 是否必填 */
  required: boolean
  /** 是否影响 SKU */
  sku: boolean
  /** 模板内排序，≥ 0 */
  sortOrder: number
}

/** 管理端属性管理接口集合 */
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

  /** 新增属性：POST /admin/attributes（成功 201 + Location 头） */
  async createAttribute(payload: CreateAttributePayload): Promise<AdminAttributeResponse> {
    const raw = await apiClient.post<unknown>(ADMIN_ATTRIBUTE_ENDPOINTS.create, payload)
    return unwrapEnvelope<AdminAttributeResponse>(raw)
  },

  /** 把属性绑定到分类：POST /admin/categories/{categoryId}/attributes（成功 201） */
  async bindCategoryAttribute(
    categoryId: string,
    payload: BindCategoryAttributePayload,
  ): Promise<CategoryAttributeResponse> {
    const raw = await apiClient.post<unknown>(
      ADMIN_ATTRIBUTE_ENDPOINTS.bindToCategory(categoryId),
      payload,
    )
    return unwrapEnvelope<CategoryAttributeResponse>(raw)
  },
}

export default adminAttributeApi
