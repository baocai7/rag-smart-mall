const BUY_NOW_SKU_KEY = 'zg_buy_now_sku_v1'

export function persistBuyNowSku(skuId: string) {
  try {
    sessionStorage.setItem(BUY_NOW_SKU_KEY, skuId)
  } catch {
    /* ignore quota / private mode */
  }
}

export function clearBuyNowSku() {
  try {
    sessionStorage.removeItem(BUY_NOW_SKU_KEY)
  } catch {
    /* ignore */
  }
}

/** Read and clear pending buy-now SKU (login merge → checkout). */
export function takeBuyNowSku(): string | null {
  try {
    const skuId = sessionStorage.getItem(BUY_NOW_SKU_KEY)
    if (skuId) sessionStorage.removeItem(BUY_NOW_SKU_KEY)
    return skuId
  } catch {
    return null
  }
}
