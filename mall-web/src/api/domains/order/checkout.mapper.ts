import type { CheckoutPreview, OrderItem } from '@/types/commerce'

/** Backend Day23 `POST /checkout-previews` payload. */
export type CheckoutPreviewDto = {
  ready: boolean
  previewToken: string | null
  expiresAt?: string | null
  addressId: string
  goodsAmount: string
  freightAmount: string
  payAmount: string
  items: Array<{
    productId: string
    skuId: string
    title: string
    cover: string
    specsText: string
    unitPrice: string
    quantity: number
    amount: string
    availableQuantity?: number
    validity?: string
  }>
  invalidLines: Array<{
    cartLineId: string
    skuId?: string
    code?: string
    message: string
  }>
}

/** 只归一化接口预览结构；空 token 不可据此视为可下单，金额和失效行仍以接口返回为准。 */
export function mapCheckoutPreviewDto(dto: CheckoutPreviewDto): CheckoutPreview {
  const items: OrderItem[] = (dto.items ?? []).map((item) => ({
    productId: item.productId,
    skuId: item.skuId,
    title: item.title,
    cover: item.cover || '',
    specsText: item.specsText || '',
    unitPrice: item.unitPrice,
    quantity: item.quantity,
    amount: item.amount,
  }))
  return {
    ready: dto.ready,
    previewToken: dto.previewToken || '',
    expiresAt: dto.expiresAt || undefined,
    addressId: dto.addressId,
    goodsAmount: dto.goodsAmount,
    freightAmount: dto.freightAmount,
    payAmount: dto.payAmount,
    items,
    invalidLines: (dto.invalidLines ?? []).map((line) => ({
      cartLineId: line.cartLineId || line.skuId || '',
      message: line.message,
      code: line.code,
      skuId: line.skuId,
    })),
  }
}
