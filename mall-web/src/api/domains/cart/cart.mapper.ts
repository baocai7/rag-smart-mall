import type { CartLine, CartLineIssue } from '@/types/commerce'

/** Backend Day21–22 cart snapshot (`GET/POST/PATCH/DELETE /cart`). */
export type CartSnapshotDto = {
  items: CartItemDto[]
  summary: CartSummaryDto
}

export type CartItemDto = {
  productId: string
  skuId: string
  title: string
  skuCode: string
  specs: Record<string, string>
  cover: string
  quantity: number
  selected: boolean
  currentPrice: string
  availableQuantity: number
  lineAmount: string
  valid: boolean
  validity: string
}

export type CartSummaryDto = {
  lineCount: number
  totalQuantity: number
  selectedQuantity: number
  selectedAmount: string
  hasInvalidSelectedItems: boolean
}

function specsText(specs: Record<string, string> | null | undefined) {
  if (!specs) return ''
  return Object.entries(specs)
    .map(([key, value]) => `${key}:${value}`)
    .join(' / ')
}

function validityToIssue(validity: string): CartLineIssue {
  if (validity === 'VALID') return null
  if (validity === 'OUT_OF_STOCK' || validity === 'INSUFFICIENT_STOCK') return 'OUT_OF_STOCK'
  return 'OFF_SALE'
}

function validityMessage(validity: string): string | undefined {
  switch (validity) {
    case 'PRODUCT_OFF_SALE':
      return '商品已下架，无法结算'
    case 'SKU_DISABLED':
      return '规格不可售'
    case 'OUT_OF_STOCK':
      return '暂时缺货'
    case 'INSUFFICIENT_STOCK':
      return '库存不足'
    default:
      return undefined
  }
}

export function mapCartItemDto(item: CartItemDto): CartLine {
  return {
    id: item.skuId,
    productId: item.productId,
    skuId: item.skuId,
    title: item.title,
    brand: '',
    cover: item.cover || '',
    specsText: specsText(item.specs),
    unitPrice: item.currentPrice,
    quantity: item.quantity,
    selected: item.selected,
    issue: validityToIssue(item.validity),
    issueMessage: validityMessage(item.validity),
    stockHint: item.availableQuantity,
  }
}

/** Accept mock `CartLine[]` or backend `{ items, summary }`. */
export function normalizeCartPayload(data: CartLine[] | CartSnapshotDto): CartLine[] {
  if (Array.isArray(data)) return data
  return (data.items ?? []).map(mapCartItemDto)
}
