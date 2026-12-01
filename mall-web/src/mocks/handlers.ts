/** 前台 MSW 路由集合，把演示数据层包装成 /api/v1 HTTP 与 SSE；按域拆分供浏览器旁路配置使用，不能代表真实后端行为。 */
import { http, HttpResponse } from 'msw'
import type { AfterSaleType, CreateAddressInput, CreateOrderPayload, UpdateAddressInput } from '@/types/commerce'
import type { ProductQuery } from '@/types/catalog'
import type { AssistantChatRequest } from '@/types/assistant'
import {
  dbAddCart,
  dbApplyAfterSale,
  dbCancelOrder,
  dbConfirmReceive,
  dbCreateAddress,
  dbCreateOrder,
  dbDeleteAddress,
  dbGetCart,
  dbGetOrder,
  dbGetProfile,
  dbListAddresses,
  dbListOrders,
  dbMergeGuestCart,
  dbMockPay,
  dbPreviewCheckout,
  dbRemoveCartLine,
  dbSelectAll,
  dbSetDefaultAddress,
  dbShipOrder,
  dbUpdateAddress,
  dbUpdateCartLine,
  dbUpdateProfile,
  ensureMockProfile,
} from '@/mocks/commerce-db'
import {
  mockBrands,
  mockCategoryTree,
  mockHomeRecommendations,
  mockProductDetail,
  isSearchEsDownQuery,
  mockSearchProducts,
} from '@/mocks/catalog-db'
import { buildMockSseBody } from '@/mocks/assistant-stream'
import { delay } from '@/utils/delay'
import { fail, ok, portalAccount, portalUserId, requirePortalUser } from '@/mocks/http'
import {
  isValidPhone,
  isValidUsername,
  normalizeLoginAccount,
  normalizePhone,
  normalizeUsername,
} from '@/utils/account'

const prefix = '/api/v1'

/** 优先按 status/code，再按错误文案映射演示 HTTP 错误；文案规则仅是 Mock 兼容逻辑。 */
function asCommerceError(caught: unknown) {
  const message = caught instanceof Error ? caught.message : '操作失败'
  const status = (caught as { status?: number }).status
  const code = (caught as { code?: string }).code
  if (status === 409 || code === 'CONFLICT') return fail(409, 'ERR-006', message)
  if (status === 422 || code === 'VALIDATION') return fail(422, 'VALIDATION', message)
  if (/不存在/.test(message)) return fail(404, 'NOT_FOUND', message)
  if (/不可|仅已/.test(message)) return fail(409, 'CONFLICT', message)
  return fail(400, 'BAD_REQUEST', message)
}

type RegisteredAccount = {
  username: string
  phone: string
  password: string
}

/** 仅在本模块生命周期中保存的合成账号表；刷新会重置注册结果，不是用户数据库或真实认证资料。 */
const registeredAccounts = new Map<string, RegisteredAccount>([
  ['alice', { username: 'alice', phone: '13800000001', password: 'pass1234' }],
])

function findRegistered(account: string) {
  const normalized = normalizeLoginAccount(account)
  for (const item of registeredAccounts.values()) {
    if (item.username === normalized || item.phone === normalized) return item
  }
  return null
}

function queryNumber(url: URL, key: string) {
  const raw = url.searchParams.get(key)
  if (raw == null || raw === '') return undefined
  const value = Number(raw)
  return Number.isFinite(value) ? value : undefined
}

function productQuery(url: URL): ProductQuery {
  const onSale = url.searchParams.get('onSaleOnly')
  return {
    q: url.searchParams.get('q') || undefined,
    categoryId: url.searchParams.get('categoryId') || undefined,
    brand: url.searchParams.get('brand') || undefined,
    minPrice: queryNumber(url, 'minPrice'),
    maxPrice: queryNumber(url, 'maxPrice'),
    onSaleOnly: onSale === 'true' || onSale === '1',
    sort: (url.searchParams.get('sort') as ProductQuery['sort']) || undefined,
    page: queryNumber(url, 'page'),
    size: queryNumber(url, 'size'),
  }
}

/** 合成用户、Bearer 与 CSRF 标记并确保本地资料存在；expiresIn 是返回字段，不在这里实施令牌过期。 */
function sessionDto(account: string) {
  const normalized = account.trim().toLowerCase() || 'guest'
  const userId = `u-${normalized}`
  ensureMockProfile(userId, normalized, findRegistered(normalized)?.phone)
  return {
    user: {
      id: userId,
      username: normalized,
      roles: ['CUSTOMER'],
      permissions: [] as string[],
    },
    accessToken: `mock-portal-token-${normalized}`,
    tokenType: 'Bearer',
    expiresIn: 900,
    csrfToken: `mock-csrf-${normalized}`,
  }
}

function meDto(account: string) {
  return {
    ...sessionDto(account).user,
    permissions: ['catalog:read'],
  }
}

/** 演示登录/注册/刷新及个人资料、地址路由；账号校验含特定示例分支，不能视作生产密码校验。 */
export const accountHandlers = [
  http.post(`${prefix}/auth/login`, async ({ request }) => {
    const body = (await request.json()) as { account?: string; password?: string }
    const account = normalizeLoginAccount(body.account || '')
    if (!account) return fail(422, 'VALIDATION', '请输入账号', { account: '请输入用户名或手机号' })
    if (account === 'blocked' || account === '13800000000') {
      return fail(429, 'RATE_LIMITED', '登录失败次数过多，请稍后再试')
    }
    if (!body.password) return fail(422, 'VALIDATION', '请输入密码', { password: '请输入密码' })
    if (body.password.length < 6) {
      return fail(422, 'VALIDATION', '密码至少 6 位', { password: '密码至少 6 位' })
    }
    if (body.password === 'wrong') {
      return fail(401, 'ERR-004', 'Account or password is incorrect.')
    }
    const existing = findRegistered(account)
    if (existing && existing.password !== body.password && existing.password !== 'pass1234') {
      return fail(401, 'ERR-004', 'Account or password is incorrect.')
    }
    return ok(sessionDto(existing?.username || account))
  }),
  http.post(`${prefix}/auth/register`, async ({ request }) => {
    const body = (await request.json()) as {
      username?: string
      phone?: string
      password?: string
      agree?: boolean
    }
    const username = normalizeUsername(body.username || '')
    const phone = normalizePhone(body.phone || '')
    const fieldErrors: Record<string, string> = {}
    if (!isValidUsername(username)) {
      fieldErrors.username = '用户名为 3–20 位字母、数字或下划线'
    }
    if (!isValidPhone(phone)) {
      fieldErrors.phone = '请输入有效的 11 位手机号'
    }
    if (!body.password || body.password.length < 8) {
      fieldErrors.password = '密码至少 8 位'
    }
    if (body.agree !== true) {
      fieldErrors.agree = '请先阅读并同意协议'
    }
    if (Object.keys(fieldErrors).length) {
      return fail(422, 'VALIDATION', '请修正表单后重试', fieldErrors)
    }
    if (username === 'taken' || registeredAccounts.has(username)) {
      return fail(409, 'ERR-006', '用户名或手机号已被注册')
    }
    if (phone === '13800000000' || [...registeredAccounts.values()].some((item) => item.phone === phone)) {
      return fail(409, 'ERR-006', '用户名或手机号已被注册')
    }
    registeredAccounts.set(username, { username, phone, password: body.password || '' })
    ensureMockProfile(`u-${username}`, username, phone)
    return ok(sessionDto(username), 201)
  }),
  http.post(`${prefix}/auth/refresh`, async ({ request }) => {
    const account = portalAccount(request)
    if (!account) {
      const csrf = request.headers.get('X-CSRF-Token') || ''
      const match = /^mock-csrf-(.+)$/.exec(csrf)
      if (match?.[1]) return ok(sessionDto(match[1]))
      return fail(401, 'ERR-004', '登录已过期，请重新登录')
    }
    return ok(sessionDto(account))
  }),
  http.get(`${prefix}/auth/me`, ({ request }) => {
    const account = portalAccount(request)
    if (!account) return fail(401, 'ERR-004', '请先登录')
    return ok(meDto(account))
  }),
  http.post(`${prefix}/auth/logout`, () => ok(null)),

  http.get(`${prefix}/users/me`, async ({ request }) => {
    const auth = requirePortalUser(request)
    if (!auth.ok) return auth.response
    const account = portalAccount(request) || 'guest'
    return ok(await dbGetProfile(auth.userId, account))
  }),
  http.patch(`${prefix}/users/me`, async ({ request }) => {
    const auth = requirePortalUser(request)
    if (!auth.ok) return auth.response
    const account = portalAccount(request) || 'guest'
    const body = (await request.json()) as { nickname?: string; version?: number }
    try {
      return ok(
        await dbUpdateProfile(auth.userId, account, body.nickname || '', Number(body.version)),
      )
    } catch (caught) {
      return asCommerceError(caught)
    }
  }),

  http.get(`${prefix}/users/me/addresses`, async ({ request }) => {
    const auth = requirePortalUser(request)
    if (!auth.ok) return auth.response
    return ok(await dbListAddresses(auth.userId))
  }),
  http.post(`${prefix}/users/me/addresses`, async ({ request }) => {
    const auth = requirePortalUser(request)
    if (!auth.ok) return auth.response
    const input = (await request.json()) as CreateAddressInput
    try {
      return ok(await dbCreateAddress(auth.userId, input), 201)
    } catch (caught) {
      return asCommerceError(caught)
    }
  }),
  http.patch(`${prefix}/users/me/addresses/:id/default`, async ({ request, params }) => {
    const auth = requirePortalUser(request)
    if (!auth.ok) return auth.response
    try {
      return ok(await dbSetDefaultAddress(auth.userId, String(params.id)))
    } catch (caught) {
      return asCommerceError(caught)
    }
  }),
  http.patch(`${prefix}/users/me/addresses/:id`, async ({ request, params }) => {
    const auth = requirePortalUser(request)
    if (!auth.ok) return auth.response
    const input = (await request.json()) as UpdateAddressInput
    try {
      return ok(await dbUpdateAddress(auth.userId, String(params.id), input))
    } catch (caught) {
      return asCommerceError(caught)
    }
  }),
  http.delete(`${prefix}/users/me/addresses/:id`, async ({ request, params }) => {
    const auth = requirePortalUser(request)
    if (!auth.ok) return auth.response
    try {
      await dbDeleteAddress(auth.userId, String(params.id))
      return new HttpResponse(null, { status: 204 })
    } catch (caught) {
      return asCommerceError(caught)
    }
  }),
]

export const categoryHandlers = [
  http.get(`${prefix}/categories`, async () => ok(await mockCategoryTree())),
]

export const productHandlers = [
  http.get(`${prefix}/brands`, async () => ok(await mockBrands())),
  http.get(`${prefix}/products`, async ({ request }) => {
    const result = await mockSearchProducts(productQuery(new URL(request.url)))
    return ok(result)
  }),
  http.get(`${prefix}/products/:id`, async ({ params }) => {
    return ok(await mockProductDetail(String(params.id)))
  }),
]

/** 支持游客与演示用户购物车；用户归属仅由 Mock token 前缀派生，合并时要求可识别用户。 */
export const cartHandlers = [
  http.get(`${prefix}/cart`, async ({ request }) => ok(await dbGetCart(portalUserId(request)))),
  http.post(`${prefix}/cart/items`, async ({ request }) => {
    const payload = (await request.json()) as { productId?: string; skuId: string; quantity: number }
    return ok(await dbAddCart(portalUserId(request), payload))
  }),
  http.patch(`${prefix}/cart/items/:skuId`, async ({ request, params }) => {
    const patch = (await request.json()) as { quantity?: number; selected?: boolean }
    return ok(await dbUpdateCartLine(portalUserId(request), String(params.skuId), patch))
  }),
  http.delete(`${prefix}/cart/items/:skuId`, async ({ request, params }) => {
    return ok(await dbRemoveCartLine(portalUserId(request), String(params.skuId)))
  }),
  http.post(`${prefix}/cart/select-all`, async ({ request }) => {
    const body = (await request.json()) as { selected: boolean }
    return ok(await dbSelectAll(portalUserId(request), body.selected))
  }),
  http.post(`${prefix}/cart/merge`, async ({ request }) => {
    const auth = requirePortalUser(request)
    if (!auth.ok) return auth.response
    return ok(await dbMergeGuestCart(auth.userId))
  }),
]

/** 预览与建单归属同一旁路开关；调用本地交易模拟，并把错误转换为响应信封。 */
export const checkoutPreviewHandlers = [
  http.post(`${prefix}/checkout-previews`, async ({ request }) => {
    const auth = requirePortalUser(request)
    if (!auth.ok) return auth.response
    const body = (await request.json()) as { addressId?: string }
    try {
      return ok(await dbPreviewCheckout(auth.userId, String(body.addressId || '')))
    } catch (caught) {
      return asCommerceError(caught)
    }
  }),
  http.post(`${prefix}/orders`, async ({ request }) => {
    const auth = requirePortalUser(request)
    if (!auth.ok) return auth.response
    const payload = (await request.json()) as CreateOrderPayload
    try {
      return ok(await dbCreateOrder(auth.userId, payload), 201)
    } catch (caught) {
      return asCommerceError(caught)
    }
  }),
]

/** 订单读取、模拟支付与状态流转处理器；浏览器可通过真实订单域开关跳过本组。 */
export const orderHandlers = [
  http.get(`${prefix}/orders`, async ({ request }) => {
    const auth = requirePortalUser(request)
    if (!auth.ok) return auth.response
    const status = new URL(request.url).searchParams.get('status') as
      | import('@/types/commerce').OrderStatus
      | 'ALL'
      | null
    return ok(await dbListOrders(auth.userId, status || 'ALL'))
  }),
  http.get(`${prefix}/orders/:id`, async ({ request, params }) => {
    const auth = requirePortalUser(request)
    if (!auth.ok) return auth.response
    return ok(await dbGetOrder(auth.userId, String(params.id)))
  }),
  http.post(`${prefix}/orders/:id/mock-pay`, async ({ request, params }) => {
    const auth = requirePortalUser(request)
    if (!auth.ok) return auth.response
    const body = (await request.json().catch(() => ({ succeed: true }))) as { succeed?: boolean }
    try {
      return ok(await dbMockPay(auth.userId, String(params.id), body.succeed !== false))
    } catch (caught) {
      return asCommerceError(caught)
    }
  }),
  http.post(`${prefix}/orders/:id/cancel`, async ({ request, params }) => {
    const auth = requirePortalUser(request)
    if (!auth.ok) return auth.response
    try {
      return ok(await dbCancelOrder(auth.userId, String(params.id)))
    } catch (caught) {
      return asCommerceError(caught)
    }
  }),
  http.post(`${prefix}/orders/:id/confirm`, async ({ request, params }) => {
    const auth = requirePortalUser(request)
    if (!auth.ok) return auth.response
    try {
      return ok(await dbConfirmReceive(auth.userId, String(params.id)))
    } catch (caught) {
      return asCommerceError(caught)
    }
  }),
  http.post(`${prefix}/orders/:id/ship-demo`, async ({ request, params }) => {
    const auth = requirePortalUser(request)
    if (!auth.ok) return auth.response
    try {
      return ok(await dbShipOrder(auth.userId, String(params.id)))
    } catch (caught) {
      return asCommerceError(caught)
    }
  }),
  http.post(`${prefix}/orders/:id/after-sale`, async ({ request, params }) => {
    const auth = requirePortalUser(request)
    if (!auth.ok) return auth.response
    const body = (await request.json()) as {
      type?: AfterSaleType
      reason?: string
      description?: string
      skuIds?: string[]
    }
    try {
      return ok(
        await dbApplyAfterSale(auth.userId, String(params.id), {
          type: body.type || 'RETURN_REFUND',
          reason: body.reason || '',
          description: body.description || '',
          skuIds: body.skuIds || [],
        }),
      )
    } catch (caught) {
      return asCommerceError(caught)
    }
  }),
]

/** 关键词搜索模拟；真实搜索开关启用时浏览器不注册本组，故障演示返回 HTTP 503。 */
export const searchHandlers = [
  http.get(`${prefix}/search/products`, async ({ request }) => {
    const query = productQuery(new URL(request.url))
    // Plan §6.4：ES 故障返回 503，不得 200 空列表或静默改扫 MySQL `/products`。
    if (isSearchEsDownQuery(query)) {
      return HttpResponse.json(
        {
          code: 'ERR-SEARCH-UNAVAILABLE',
          message: '搜索服务暂时不可用，请稍后重试。不会静默降级为数据库全表扫描结果。',
          traceId: `tr-es-${Date.now().toString(36)}`,
        },
        {
          status: 503,
          headers: { 'Retry-After': '5' },
        },
      )
    }
    return ok(await mockSearchProducts(query))
  }),
]

/** 仍会注册的推荐、助手流与反馈演示接口；业务域真实 API 开关不会整体移除本组。 */
export const catalogAndCommerceHandlers = [
  http.get(`${prefix}/recommendations/home`, async () => ok(await mockHomeRecommendations())),

  http.post(`${prefix}/assistant/chat/stream`, async ({ request }) => {
    const req = (await request.json()) as AssistantChatRequest
    const body = buildMockSseBody({
      ...req,
      productId: req.productId || (req.productIds?.[0] ? String(req.productIds[0]) : undefined),
    })
/** 先生成整个 SSE 字符串，再按字符位置分片并编码、延迟发出；不是模型边生成边输出。 */
    const encoder = new TextEncoder()
    const stream = new ReadableStream<Uint8Array>({
      async start(controller) {
        const mid = Math.floor(body.length / 2)
        controller.enqueue(encoder.encode(body.slice(0, mid)))
        await delay(90)
        const rest = body.slice(mid)
        const slice = 48
        for (let i = 0; i < rest.length; i += slice) {
          controller.enqueue(encoder.encode(rest.slice(i, i + slice)))
          await delay(28)
        }
        controller.close()
      },
    })
    return new HttpResponse(stream, {
      headers: {
        'Content-Type': 'text/event-stream',
        'Cache-Control': 'no-cache',
      },
    })
  }),

  http.get(`${prefix}/assistant/chat/stream/:traceId/replay`, async ({ request, params }) => {
    const traceId = String(params.traceId)
/** 重放入口读取 Last-Event-ID 后未用它定位事件，只发送固定三条恢复示例，不是真实断点续传。 */
    const lastEventId = request.headers.get('Last-Event-ID')
    void lastEventId
    const encoder = new TextEncoder()
    const chunks = [
      `id: evt-replay-001\nevent: status\ndata: ${JSON.stringify({ status: 'GENERATING', traceId })}\n\n`,
      `id: evt-replay-002\nevent: token\ndata: ${JSON.stringify({ delta: '（已通过重放通道恢复数据）' })}\n\n`,
      `id: evt-replay-003\nevent: done\ndata: ${JSON.stringify({ traceId, outcome: 'ANSWERED' })}\n\n`,
    ]
    const stream = new ReadableStream<Uint8Array>({
      async start(controller) {
        for (const chunk of chunks) {
          controller.enqueue(encoder.encode(chunk))
          await delay(30)
        }
        controller.close()
      },
    })
    return new HttpResponse(stream, {
      headers: {
        'Content-Type': 'text/event-stream',
        'Cache-Control': 'no-cache',
      },
    })
  }),

  http.post(`${prefix}/assistant/feedback`, async ({ request }) => {
    const payload = (await request.json()) as {
      messageId: string
      rating: number
      reason?: string | null
      comment?: string | null
    }
    return ok({
      feedbackId: `fb-${Date.now()}`,
      messageId: payload.messageId,
      rating: payload.rating,
      reason: payload.reason || null,
      comment: payload.comment || null,
      createdAt: new Date().toISOString(),
    })
  }),
]

/** Node 测试等使用的完整前台 Mock 集合；本组合本身不按真实业务域开关裁剪。 */
export const portalHandlers = [
  ...accountHandlers,
  ...categoryHandlers,
  ...productHandlers,
  ...cartHandlers,
  ...checkoutPreviewHandlers,
  ...orderHandlers,
  ...searchHandlers,
  ...catalogAndCommerceHandlers,
]
