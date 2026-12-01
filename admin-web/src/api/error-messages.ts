/**
 * 后端错误码 → 中文提示映射 —— **错误文案的唯一适配点**。
 *
 * 背景：后端错误信封形如
 * `{ code: 'ERR-007', message: 'Disable the category before deleting it.',
 *    fieldErrors: [], traceId: '...', timestamp: '...' }`，
 * `message` 是**英文**，直接弹出对用户不友好。
 *
 * 两层映射：
 * 1. `BACKEND_MESSAGE_MESSAGES` —— 按后端**原始 message 精确匹配**，覆盖已知具体业务规则（最优先）；
 * 2. `API_ERROR_MESSAGES` —— 按**错误码**给出通用文案（不绑定实体 / 单条规则）。
 *
 * 用法：页面 / 拦截器统一调用 `resolveApiErrorMessage(error, fallback)` 取提示文案。
 * 未命中的码会**回退到后端原始 message**（便于联调排查），再不行才用 `fallback`。
 *
 * 联调实测与枚举核对（2026-09-25，对照后端 `ErrorCode` 枚举）：
 * - `ERR-001` 参数校验失败；`ERR-002` 请求体不可解析（**不是**校验失败）；
 * - `ERR-006` 乐观锁冲突 / 编码重复（`... was changed by another request.` /
 *   `Brand code already exists.`）；
 * - `ERR-007` **通用业务规则违规**，分类与品牌共用，一条码覆盖「需先停用」「有商品引用」
 *   「有在售商品」等多条规则，因此按码只给通用文案，具体规则交由 message 层识别。
 *
 * 2026-09-27 追加：属性写入（`AttributeWriteService`）、分类属性绑定
 * （`CategoryAttributeWriteService`）、商品目录（`ProductAdministrationService`）
 * 的英文 message 已逐条取自后端源码并补入 message 层 —— 这些错误原先只能落到
 * `ERR-006`/`ERR-001` 的通用文案（如编码重复会提示「数据状态已变化」，属误导）。
 *
 * 2026-09-28 追加：商品写入（`ProductWriteService` / `ProductStatusService`）开放后，
 * - 固定文案补入 `BACKEND_MESSAGE_MESSAGES`；
 * - 两条**带变量**的规则（`Product cannot change from X to Y.` 与
 *   `Product cannot be published: …`）改为按**前缀**识别并生成中文提示，
 *   见 `BACKEND_MESSAGE_PREFIX_FORMATTERS` —— 不逐字符写死，避免变量变化后失配。
 */

/** 业务错误码 → 通用中文提示（按后端 `ErrorCode` 枚举语义，不绑定具体实体 / 规则） */
export const API_ERROR_MESSAGES: Readonly<Record<string, string>> = {
  /** 参数校验失败（如字段缺失、取值越界） */
  'ERR-001': '请求参数校验失败，请检查填写内容后重试',
  /** 请求体不可解析（JSON 语法 / 结构错误），与参数校验失败不同 */
  'ERR-002': '请求内容格式无法解析，请检查提交数据后重试',
  /** 无权限访问该资源 */
  'ERR-003': '当前账号无权限执行该操作',
  /** 未登录 / 登录态失效 */
  'ERR-004': '登录状态已失效，请重新登录',
  /** 资源不存在 */
  'ERR-005': '请求的资源不存在',
  /** 状态冲突：乐观锁版本过期 / 唯一约束（如编码重复）等 */
  'ERR-006': '数据状态已变化，请刷新后重试',
  /** 通用业务规则违规：具体原因见后端 message，此处只给通用兜底 */
  'ERR-007': '当前操作未满足业务规则，请按提示调整后重试',
  /** 触发限流 */
  'ERR-008': '操作过于频繁，请稍后再试',
  /** 依赖服务不可用 */
  'ERR-009': '依赖服务暂不可用，请稍后重试',
  /** 服务器内部错误 */
  'ERR-017': '服务器内部错误，请稍后重试',
  /** 认证 / 授权相关（兼容旧码，非枚举码） */
  'ERR-401': '登录状态已失效，请重新登录',
  'ERR-403': '当前账号无权限执行该操作',
}

/**
 * 后端原始 message（英文，精确匹配）→ 具体中文提示。
 *
 * 优先级**高于**错误码映射：同一码 `ERR-007` / `ERR-006` 下多条业务规则
 * 靠此表区分。key 必须与后端 message 逐字符一致（含末尾句点）。
 */
export const BACKEND_MESSAGE_MESSAGES: Readonly<Record<string, string>> = {
  // —— ERR-007：删除前需先停用 ——
  'Disable the category before deleting it.': '请先停用该分类，再执行删除',
  'Disable the brand before deleting it.': '请先停用该品牌，再执行删除',
  // —— ERR-007：仍有下级 / 引用，无法删除 ——
  'Category cannot be deleted while it has child categories.': '该分类下仍有子分类，无法删除',
  'Category cannot be deleted while it has product references.': '该分类下仍有商品引用，无法删除',
  'Brand cannot be deleted while it has product references.': '该品牌下仍有商品引用，无法删除',
  // —— ERR-007：停用前需先下架在售商品 ——
  'Take all on-sale products off sale before disabling the brand.': '该品牌下仍有在售商品，请先全部下架再停用',
  // —— ERR-006：乐观锁版本过期 ——
  'Category was changed by another request.': '该数据已被其他操作修改，请刷新后重试',
  'Brand was changed by another request.': '该数据已被其他操作修改，请刷新后重试',
  // —— ERR-006：唯一约束（编码重复） ——
  'Brand code already exists.': '编码已存在，请更换后重试',
  'Category code already exists.': '编码已存在，请更换后重试',

  // —— 属性（ERR-006 / ERR-001）：文案取自后端 `AttributeWriteService` 源码，逐字符一致 ——
  'Attribute code already exists.': '属性编码已存在，请更换后重试',
  'Attribute code must match [A-Z][A-Z0-9_]{0,63}.':
    '属性编码只允许大写字母、数字与下划线，且必须以字母开头',
  'Attribute name must contain 1 to 128 characters.': '属性名称需为 1–128 个字符',
  'Attribute valueType must be TEXT, NUMBER, BOOLEAN, or OPTION.':
    '值类型只能是：文本 / 数值 / 布尔 / 枚举',
  'Attribute unit must not exceed 32 characters.': '单位不能超过 32 个字符',
  'Only OPTION attributes may provide options.': '只有「枚举」类型才能填写选项',
  'OPTION attributes must provide at least one option.': '「枚举」类型至少需要填写一个选项',
  'Each attribute option must contain 1 to 64 characters.': '每个选项需为 1–64 个字符',
  'Attribute options must be unique after trimming.': '选项不能重复',

  // —— 分类属性绑定（取自后端 `CategoryAttributeWriteService`） ——
  'Category attribute binding already exists.': '该属性已绑定到本分类，请勿重复绑定',
  'Category was not found.': '分类不存在，请刷新后重试',
  'Attribute was not found.': '属性不存在，请刷新后重试',

  // —— 商品目录（取自后端 `ProductAdministrationService`） ——
  'Product was not found.': '商品不存在，请返回列表刷新后重试',
  'q must contain at most 200 characters.': '搜索关键词最多 200 个字符',
  'status must be DRAFT, PENDING_REVIEW, ON_SALE, or OFF_SALE.':
    '商品状态取值不合法，请重新选择',

  // —— 商品写入（取自后端 `ProductWriteService`，逐字符一致） ——
  // ERR-006：唯一约束（商品编码重复）
  'Product number already exists.': '商品编码已存在，请更换后重试',
  // ERR-006：乐观锁版本过期（编辑 / 状态流转共用同一句）
  'Product was changed by another request.': '该商品已被其他操作修改，请刷新后重试',
  // ERR-005：品牌不存在
  'Brand was not found.': '品牌不存在，请刷新后重试',

  // —— SKU 写接口（取自后端 `ProductSkuWriteService` / `AdminProductSkuController`，逐字符一致） ——

  'SKU was not found.': 'SKU 不存在，请刷新后重试',
  'SKU was changed by another request.': '该 SKU 已被其他操作修改，请刷新后重试',
  'SKU code already exists.': 'SKU 编码已存在，请更换后重试',
  'SKU barcode already exists.': 'SKU 条码已存在，请更换后重试',
  'SKU specification combination already exists for this product.':
    '该规格组合在本商品下已存在，请勿重复',
  'SKU code, barcode, or specification combination already exists.':
    'SKU 编码、条码或规格组合与现有数据重复',
  'SKU changes require a DRAFT or OFF_SALE product.':
    '只有「草稿」或「已下架」状态的商品才能增删改 SKU，请先调整商品状态',
  'Disable the SKU before deleting it.': '请先停用该 SKU，再执行删除',
  'A traded SKU cannot be deleted and must remain disabled.':
    '该 SKU 已产生交易记录，不能删除，只能保持停用',
  'skuCode must match [A-Z0-9][A-Z0-9_-]{0,63}.':
    'SKU 编码只能包含大写字母、数字、下划线、连字符，最多 64 位',
  'barcode must not exceed 64 characters.': '条码不能超过 64 个字符',
  'weightGrams must be greater than or equal to 0.': '重量需为不小于 0 的整数',
  'specs.attributeId must be a positive integer.': '规格属性 ID 非法，请重新选择',
  'Every SKU specification must belong to the product category SKU template.':
    '所选规格必须属于该商品分类的 SKU 模板，请重新选择',
  'SKU specifications cannot repeat an attribute.': '同一规格属性不能重复填写',
  'All required SKU specifications must be provided.': '还有必填的规格未填写',
  'Each SKU specification must contain 1 to 255 characters.': '每项规格值需为 1–255 个字符',
  'SKU option is not defined by its attribute.': '该规格值不在属性的可选范围内',
  'Numeric SKU specification must be a decimal number.': '数值型规格必须填写合法数字',
  'Numeric SKU specification is too long.': '数值型规格过长',
  'Boolean SKU specification must be true or false.': '布尔型规格只能填 true 或 false',
  'SKU specification has an unsupported attribute type.': '规格属性类型不受支持',
  'version and productVersion must be greater than or equal to 0.':
    '版本号参数缺失或非法，请刷新后重试',

  // 价格：后端把字段名拼进 message，`salePrice` / `marketPrice` 各有一条
  'salePrice is required.': '请填写销售价',
  'salePrice must be a decimal with at most 2 digits after the point.':
    '销售价需为数字，最多保留 2 位小数',
  'salePrice must be between 0 and 9999999999.99 with at most 2 decimals.':
    '销售价需在 0 – 9999999999.99 之间，且最多 2 位小数',
  'marketPrice must be a decimal with at most 2 digits after the point.':
    '市场价需为数字，最多保留 2 位小数',
  'marketPrice must be between 0 and 9999999999.99 with at most 2 decimals.':
    '市场价需在 0 – 9999999999.99 之间，且最多 2 位小数',

  // —— 媒体写接口（取自后端 `ProductMediaWriteService` / `AdminProductMediaController`） ——

  'Media changes require a DRAFT or OFF_SALE product.':
    '只有「草稿」或「已下架」状态的商品才能增删改媒体，请先调整商品状态',
  'Active product media file was not found.':
    '媒体文件不存在或尚未生效（需先上传成功），请重新上传',
  'Product media association was not found.': '该媒体未关联到本商品，请刷新后重试',
  'The file is already associated with this product.': '该文件已关联到本商品，请勿重复添加',
  'The product media association or main image conflicts.': '媒体关联或主图冲突，请刷新后重试',
  'The product main image conflicts.': '主图冲突，请刷新后重试',
  'mediaType must be IMAGE, VIDEO, or DOCUMENT.': '媒体类型只能是图片、视频或文档（PDF）',
  'Only an image can be the product main media.': '只有图片才能设为主图',
  'mediaType does not match the file content type.': '媒体类型与文件实际类型不匹配',
  'altText must not exceed 255 characters.': '替代文字不能超过 255 个字符',
  'productVersion must be greater than or equal to 0.': '版本号参数缺失或非法，请刷新后重试',

  // —— 媒体上传（取自后端 `ProductMediaUploadService`） ——

  'Only PNG, JPEG, WebP, MP4, and PDF files are allowed.':
    '只允许 PNG / JPEG / WebP / MP4 / PDF 文件',
  'The filename extension and declared MIME type do not match.':
    '文件扩展名与实际类型不一致，请勿修改扩展名',
  'The uploaded file must not be empty.': '上传的文件不能为空',
  'The uploaded file must not exceed 10 MiB.': '文件不能超过 10 MiB',
  'The file content signature does not match its MIME type.':
    '文件内容与类型不符，可能已损坏或被改名',
  'The original filename is invalid.': '文件名非法，请重命名后重试',
  'The uploaded file could not be read.': '文件读取失败，请重试',
  'File storage is temporarily unavailable.': '文件存储暂时不可用，请稍后重试',
  'Temporary upload storage is unavailable.': '临时存储不可用，请稍后重试',

  // —— 履约 / 库存 / 知识（Day58 并发与 409；文案取自 fulfillment / knowledge 服务） ——
  'This order and warehouse group is already claimed.':
    '该订单在本仓库已被领取，请刷新队列后重试',
  'No outstanding reserved inventory exists for this fulfillment group.':
    '该履约组已无待发预占，请刷新队列',
  'Warehouse is outside the current account scope.': '当前账号无权操作该仓库',
  'Shipment warehouse is outside the current account scope.': '当前账号无权操作该发货单所属仓库',
  'Shipment was not found.': '发货单不存在，请从队列重新领取或核对 ID',
  'Shipment state or version changed before shipping.':
    '发货单状态或版本已变化，请核对 version 后重试（可能已被他人发货）',
  'Inventory version changed before shipping.': '发货扣库存时 version 冲突，请刷新后重试',
  'Inventory version changed before adjustment.':
    '库存 version 已变化，请刷新行数据后重试调整',
  'Inventory balance was not found.': '库存行不存在，请刷新后重试',
  'Adjusted on-hand quantity must cover reserved quantity.':
    '调整后现存不能低于预占量，请减小减量或先释放预占',
  'On-hand and reserved inventory must cover the shipment quantity.':
    '现存/预占不足以完成本次发货，请检查库存',
  'Tracking number or shipment deduction was already used.':
    '运单号或扣减已被使用（可能重复提交），请刷新确认状态',
  'Idempotency-Key was reused with a different adjustment request.':
    '幂等键已被不同调整请求使用，请勿改内容后重放同一键',
  'Shipment must be claimed before adding logistics events.':
    '发货单需先领取（非 CREATED）才能追加物流事件',
  'eventTime must not be earlier than the latest shipment event.':
    '事件时间不能早于该发货单已有的最新事件',
  'Knowledge source was not found.': '知识来源不存在，请刷新后重试',
  'This knowledge file content has already been received for the source.':
    '该文件内容已在此来源上传过（内容哈希冲突），请勿重复上传',
  'Knowledge index job was not found.': '索引任务不存在，请刷新列表',
  'The index job is not failed or has exhausted its retry budget.':
    '仅 FAILED 且未耗尽重试预算的任务可受理重试',
}

/**
 * 带变量的后端 message 前缀 → 中文提示。
 *
 * 有两条规则内嵌变量（状态名、缺失项列表），无法逐字符精确匹配，
 * 硬写死必然会随变量变化而失配，故按**前缀**识别：
 * - `Product status cannot change from DRAFT to ON_SALE.`（`ERR-007`，非法流转）
 * - `Product cannot be published: category must be enabled; an active main image is required;
 *   at least one enabled SKU is required;`（`ERR-007`，发布前置校验，缺失项按顺序拼接）
 *
 * 命不中前缀时仍回退到错误码通用文案（`ERR-007`），不会让提示变空。
 */
const BACKEND_MESSAGE_PREFIX_FORMATTERS: ReadonlyArray<{
  prefix: string
  format: (raw: string) => string
}> = [
  {
    prefix: 'Product status cannot change from ',
    format: () => '该商品当前状态不允许这次流转，请刷新后重试',
  },
  {
    prefix: 'Product cannot be published:',
    format: (raw) =>
      `商品未满足发布前置校验，暂时无法上架：${publishReasonsText(raw)}`,
  },
]

/** 发布前置校验的缺失项（后端 `ProductStatusService.requirePublicationReadiness` 原文片段） → 中文 */
const PUBLISH_REASON_LABELS: Readonly<Record<string, string>> = {
  'category must be enabled;': '分类需处于启用状态；',
  'an active main image is required;': '需要一张生效的主图；',
  'at least one enabled SKU is required;': '至少需要一个可售 SKU；',
}

/**
 * 把 `Product cannot be published: …` 后半段的缺失项逐个转成中文。
 *
 * 后端用 `;` 分隔并逐项拼接，这里按同样规则拆分；未收录的片段**原样保留**，
 * 保证后端新增缺失项时不会丢信息。
 *
 * ⚠️ 空判据必须放在**拆分之后**：只看「冒号后是否为空串」是不够的，
 * `Product cannot be published: ;` 这类（只剩分隔符）能通过前者，
 * 但拆分后一个可用片段都没有，会拼出「…暂时无法上架：」这样一个
 * **带悬空冒号、没有任何解释**的提示。故改为对拆分后的片段数判定。
 */
function publishReasonsText(raw: string): string {
  const parts = raw
    .slice('Product cannot be published:'.length)
    .split(';')
    .map((part) => part.trim())
    .filter((part) => part.length > 0)

  if (parts.length === 0) return '请在商品详情页查看预检结果'

  return parts.map((part) => PUBLISH_REASON_LABELS[`${part};`] ?? `${part};`).join('')
}

/**
 * 按前缀匹配带变量的后端 message；命中后返回中文提示，否则返回 `undefined`。
 */
function matchBackendMessagePrefix(message: string): string | undefined {
  const matched = BACKEND_MESSAGE_PREFIX_FORMATTERS.find((item) =>
    message.startsWith(item.prefix),
  )
  return matched ? matched.format(message) : undefined
}

/** HTTP 状态码 → 中文提示（兜底用，优先级低于业务码与 message 精确匹配） */
export const HTTP_ERROR_MESSAGES: Readonly<Record<number, string>> = {
  400: '请求参数错误',
  401: '登录状态已失效，请重新登录',
  403: '当前账号无权限执行该操作',
  404: '请求的资源不存在',
  409: '数据冲突，请刷新后重试',
  429: '操作过于频繁，请稍后再试',
  500: '服务器内部错误，请稍后重试',
  502: '网关错误',
  503: '服务暂不可用',
  504: '网关超时',
}

/** 兼容读取 axios 错误 / apiClient 业务错误的形状 */
interface ErrorLike {
  code?: unknown
  message?: unknown
  traceId?: unknown
  response?: {
    status?: number
    data?: { code?: unknown; message?: unknown; traceId?: unknown }
  }
}

/** 仅接受非空字符串，不 trim；错误原文的精确匹配仍保留原字符。 */
function pickString(value: unknown): string | undefined {
  return typeof value === 'string' && value.length > 0 ? value : undefined
}

/** 是否状态冲突（乐观锁 / 重复领取等），供页面做「刷新后重试」恢复 */
export function isStateConflictError(error: unknown): boolean {
  const err = (error ?? {}) as ErrorLike
  const code = pickString(err.response?.data?.code) ?? pickString(err.code)
  if (code === 'ERR-006') return true
  return err.response?.status === 409
}

/**
 * 解析错误为中文提示：精确原文 > 原文前缀 > 业务码 > HTTP 状态 > 原始 message > fallback。
 * 前三层会输出 console.warn，供排查原始编码与 TraceId；本函数不弹窗、不重试请求。
 */
export function resolveApiErrorMessage(error: unknown, fallback: string): string {
  const err = (error ?? {}) as ErrorLike
  const responseData = err.response?.data

  // apiClient 的 assertBusinessSuccess 抛出的 BusinessError 把 code 挂在 error 上；
  // HTTP 4xx/5xx 则从 response.data（信封）里取。
  const code = pickString(responseData?.code) ?? pickString(err.code)
  const backendMessage = pickString(responseData?.message) ?? pickString(err.message)
  const traceId = pickString(responseData?.traceId) ?? pickString(err.traceId)

  // 1) message 精确匹配：同一错误码下的多条业务规则靠它区分，优先级最高
  if (backendMessage && BACKEND_MESSAGE_MESSAGES[backendMessage]) {
    console.warn(
      `[api] 后端原文「${backendMessage}」已中文化` +
        (code ? `；错误码：${code}` : '') +
        (traceId ? `；traceId: ${traceId}` : ''),
    )
    return BACKEND_MESSAGE_MESSAGES[backendMessage]
  }

  // 1.5) 带变量的 message（如「Product cannot be published: …」）按前缀识别
  if (backendMessage) {
    const prefixed = matchBackendMessagePrefix(backendMessage)
    if (prefixed) {
      console.warn(
        `[api] 后端原文「${backendMessage}」已按前缀中文化` +
          (code ? `；错误码：${code}` : '') +
          (traceId ? `；traceId: ${traceId}` : ''),
      )
      return prefixed
    }
  }

  // 2) 错误码 → 通用文案
  if (code && API_ERROR_MESSAGES[code]) {
    console.warn(
      `[api] 错误码 ${code} 已中文化；后端原文：${backendMessage ?? '(无)'}` +
        (traceId ? `；traceId: ${traceId}` : ''),
    )
    return API_ERROR_MESSAGES[code]
  }

  // 3) HTTP 状态码
  const status = err.response?.status
  if (typeof status === 'number' && HTTP_ERROR_MESSAGES[status]) {
    return HTTP_ERROR_MESSAGES[status]
  }

  // 4) 保留后端原始 message 作为兜底，便于联调排查
  return backendMessage ?? fallback
}
