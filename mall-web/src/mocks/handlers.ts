import { http, HttpResponse } from 'msw'
import type { Address, CreateOrderPayload } from '@/types/commerce'
import type { ProductQuery } from '@/types/catalog'
import type { AssistantChatRequest } from '@/types/assistant'
import {
  dbAddCart,
  dbCancelOrder,
  dbConfirmReceive,
  dbCreateOrder,
  dbDeleteAddress,
  dbGetCart,
  dbGetOrder,
  dbListAddresses,
  dbListOrders,
  dbMergeGuestCart,
  dbMockPay,
  dbPreviewCheckout,
  dbRemoveCartLine,
  dbSaveAddress,
  dbSelectAll,
  dbShipOrder,
  dbUpdateCartLine,
} from '@/mocks/commerce-db'
import {
  mockBrands,
  mockCategoryTree,
  mockHomeRecommendations,
  mockProductDetail,
  mockSearchProducts,
} from '@/mocks/catalog-db'
import { buildMockSseBody } from '@/mocks/assistant-stream'
import { delay } from '@/utils/delay'
import { fail, ok, portalAccount, portalUserId, requirePortalUser } from '@/mocks/http'
import type { AuthUser } from '@/types/auth'

const prefix = '/api/v1'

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

function mockUser(account: string, displayName?: string): AuthUser {
  const normalized = account.trim().toLowerCase() || 'guest'
  return {
    id: `u-${normalized}`,
    account: normalized,
    displayName: displayName || account,
    roles: ['CONSUMER'],
    realm: 'portal',
  }
}

function sessionOf(account: string, displayName?: string) {
  const user = mockUser(account, displayName)
  return { user, accessToken: `mock-portal-token-${user.account}` }
}

export const portalHandlers = [
  http.post(`${prefix}/auth/login`, async ({ request }) => {
    const body = (await request.json()) as { account?: string; password?: string }
    const account = body.account?.trim() || ''
    if (!account) return fail(422, 'VALIDATION', '请输入账号')
    if (account === 'blocked') return fail(429, 'RATE_LIMITED', '登录失败次数过多，请稍后再试')
    if (!body.password || body.password.length < 6) return fail(422, 'VALIDATION', '密码至少 6 位')
    return ok(sessionOf(account))
  }),
  http.post(`${prefix}/auth/register`, async ({ request }) => {
    const body = (await request.json()) as { username?: string; password?: string }
    const username = body.username?.trim() || ''
    if (!username) return fail(422, 'VALIDATION', '请输入用户名')
    return ok(sessionOf(username, username))
  }),
  http.post(`${prefix}/auth/refresh`, async ({ request }) => {
    const account = portalAccount(request)
    if (!account) return fail(401, 'AUTH_SESSION_EXPIRED', '登录已过期，请重新登录')
    return ok(sessionOf(account))
  }),
  http.get(`${prefix}/auth/me`, ({ request }) => {
    const account = portalAccount(request)
    if (!account) return fail(401, 'AUTH_REQUIRED', '请先登录')
    return ok(mockUser(account))
  }),
  http.post(`${prefix}/auth/logout`, () => ok(null)),

  http.get(`${prefix}/categories`, async () => ok(await mockCategoryTree())),
  http.get(`${prefix}/brands`, async () => ok(await mockBrands())),
  http.get(`${prefix}/search`, async ({ request }) => {
    const result = await mockSearchProducts(productQuery(new URL(request.url)))
    return ok(result)
  }),
  http.get(`${prefix}/products/:id`, async ({ params }) => {
    return ok(await mockProductDetail(String(params.id)))
  }),
  http.get(`${prefix}/recommendations/home`, async () => ok(await mockHomeRecommendations())),

  http.get(`${prefix}/cart`, async ({ request }) => ok(await dbGetCart(portalUserId(request)))),
  http.post(`${prefix}/cart/items`, async ({ request }) => {
    const payload = (await request.json()) as { productId: string; skuId: string; quantity: number }
    return ok(await dbAddCart(portalUserId(request), payload))
  }),
  http.patch(`${prefix}/cart/items/:lineId`, async ({ request, params }) => {
    const patch = (await request.json()) as { quantity?: number; selected?: boolean }
    return ok(await dbUpdateCartLine(portalUserId(request), String(params.lineId), patch))
  }),
  http.delete(`${prefix}/cart/items/:lineId`, async ({ request, params }) => {
    return ok(await dbRemoveCartLine(portalUserId(request), String(params.lineId)))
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

  http.get(`${prefix}/addresses`, async ({ request }) => {
    const auth = requirePortalUser(request)
    if (!auth.ok) return auth.response
    return ok(await dbListAddresses(auth.userId))
  }),
  http.post(`${prefix}/addresses`, async ({ request }) => {
    const auth = requirePortalUser(request)
    if (!auth.ok) return auth.response
    const input = (await request.json()) as Omit<Address, 'id'> & { id?: string }
    return ok(await dbSaveAddress(auth.userId, input), 201)
  }),
  http.put(`${prefix}/addresses/:id`, async ({ request, params }) => {
    const auth = requirePortalUser(request)
    if (!auth.ok) return auth.response
    const input = (await request.json()) as Omit<Address, 'id'> & { id?: string }
    return ok(await dbSaveAddress(auth.userId, { ...input, id: String(params.id) }))
  }),
  http.delete(`${prefix}/addresses/:id`, async ({ request, params }) => {
    const auth = requirePortalUser(request)
    if (!auth.ok) return auth.response
    return ok(await dbDeleteAddress(auth.userId, String(params.id)))
  }),

  http.post(`${prefix}/orders/preview`, async ({ request }) => {
    const auth = requirePortalUser(request)
    if (!auth.ok) return auth.response
    return ok(await dbPreviewCheckout(auth.userId))
  }),
  http.post(`${prefix}/orders`, async ({ request }) => {
    const auth = requirePortalUser(request)
    if (!auth.ok) return auth.response
    const payload = (await request.json()) as CreateOrderPayload
    return ok(await dbCreateOrder(auth.userId, payload), 201)
  }),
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
    return ok(await dbMockPay(auth.userId, String(params.id), body.succeed !== false))
  }),
  http.post(`${prefix}/orders/:id/cancel`, async ({ request, params }) => {
    const auth = requirePortalUser(request)
    if (!auth.ok) return auth.response
    return ok(await dbCancelOrder(auth.userId, String(params.id)))
  }),
  http.post(`${prefix}/orders/:id/confirm`, async ({ request, params }) => {
    const auth = requirePortalUser(request)
    if (!auth.ok) return auth.response
    return ok(await dbConfirmReceive(auth.userId, String(params.id)))
  }),
  http.post(`${prefix}/orders/:id/ship-demo`, async ({ request, params }) => {
    const auth = requirePortalUser(request)
    if (!auth.ok) return auth.response
    return ok(await dbShipOrder(auth.userId, String(params.id)))
  }),

  http.post(`${prefix}/assistant/chat/stream`, async ({ request }) => {
    const req = (await request.json()) as AssistantChatRequest
    const body = buildMockSseBody({
      ...req,
      productId: req.productId || (req.productIds?.[0] ? String(req.productIds[0]) : undefined),
    })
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
]
