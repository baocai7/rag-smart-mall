import { fetchProductDetail } from '@/api/domains/catalog/catalog.api'
import type { ToolResult } from '@/types/assistant'
import type { ProductDetail, ProductSku } from '@/types/catalog'
import { skuStockHintCopy } from '@/utils/catalog'

/**
 * C11 库存意图的诚实事实路径：真实商品旁路下读 GET /products/{id} 的 stockHint。
 * 明确标注为展示提示值，不是 MCP 实时库存；加购/结算仍以服务端重校验为准。
 */

export function isProductStockQuestion(question: string): boolean {
  const q = question.trim()
  if (!q) return false
  return /库存|现货|有货|缺货|还能买|还有货/.test(q)
}

export type ProductStockFact = {
  text: string
  toolResult: ToolResult
  productId: string
}

/** 优先采用详情默认 SKU，其次选有货在售 SKU，再选任一在售 SKU；默认项本身不在此重验。 */
function pickSku(detail: ProductDetail): ProductSku | undefined {
  if (detail.defaultSkuId) {
    const matched = detail.skus.find((sku) => sku.id === detail.defaultSkuId)
    if (matched) return matched
  }
  return detail.skus.find((sku) => sku.onSale && sku.stockHint > 0) || detail.skus.find((sku) => sku.onSale)
}

export function buildProductStockFact(detail: ProductDetail): ProductStockFact {
  const sku = pickSku(detail)
  const lines = [
    `商品「${detail.title}」的可售提示来自公开商品详情（GET /products/{id}）。`,
    '以下为 stockHint 展示值，不是 MCP 实时库存；加入购物车与结算时仍会按服务端当前库存重校验。',
  ]

  const fields: ToolResult['fields'] = [
    { label: '商品', value: detail.title },
    { label: '商品 ID', value: detail.id },
    { label: '在售', value: detail.onSale ? '是' : '否' },
  ]

  if (!detail.onSale) {
    lines.push('该商品当前不可售。')
  } else if (!sku) {
    lines.push('详情未返回可售 SKU，暂无法给出库存提示。')
  } else {
    const specs = Object.values(sku.specs || {}).join(' / ') || '默认规格'
    lines.push(`参考规格：${specs}（${sku.code}）。`)
    lines.push(skuStockHintCopy(sku.stockHint) + '。')
    fields.push({ label: 'SKU', value: sku.code })
    fields.push({ label: '规格', value: specs })
    fields.push({ label: '库存提示', value: skuStockHintCopy(sku.stockHint) })
  }

  return {
    text: lines.join('\n'),
    toolResult: {
      toolName: 'get_product_stock_hint',
      source: '商品详情 API · GET /products/{id}',
      timestamp: new Date().toISOString(),
      fields,
    },
    productId: detail.id,
  }
}

export async function resolveProductStockFact(
  productId: string | undefined,
  signal?: AbortSignal,
): Promise<ProductStockFact | { error: string }> {
  const id = productId?.trim()
  if (!id) {
    return {
      error:
        '查询库存提示需要商品上下文。请从商品详情打开助手，或带上 productId 后再问「现在有库存吗」。',
    }
  }
  const detail = await fetchProductDetail(id, signal)
  if (!detail) {
    return { error: '未找到该商品，或商品已下架。' }
  }
  return buildProductStockFact(detail)
}
