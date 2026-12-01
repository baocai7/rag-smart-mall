/**
 * 「立即购买」临时 SKU 持久化模块：
 * 用于未登录用户点击立即购买跳转登录前暂存待购 SKU，并在登录回流后读取并消费。
 */
const BUY_NOW_SKU_KEY = 'zg_buy_now_sku_v1'

/**
 * 将待立即购买的 SKU ID 写入 sessionStorage。
 * @param skuId 待购商品 SKU ID
 */
export function persistBuyNowSku(skuId: string) {
  try {
    sessionStorage.setItem(BUY_NOW_SKU_KEY, skuId)
  } catch {
    /* ignore quota / private mode */
  }
}

/**
 * 清除 sessionStorage 中暂存的立即购买 SKU ID。
 */
export function clearBuyNowSku() {
  try {
    sessionStorage.removeItem(BUY_NOW_SKU_KEY)
  } catch {
    /* ignore */
  }
}

/**
 * 读取并立即清除待处理的立即购买 SKU ID（用于登录合并购物车后直达结算页）。
 * Read and clear pending buy-now SKU (login merge → checkout).
 *
 * @returns 暂存的 SKU ID，若不存在或读取失败则返回 `null`
 */
export function takeBuyNowSku(): string | null {
  try {
    const skuId = sessionStorage.getItem(BUY_NOW_SKU_KEY)
    if (skuId) sessionStorage.removeItem(BUY_NOW_SKU_KEY)
    return skuId
  } catch {
    return null
  }
}
