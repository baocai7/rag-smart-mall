import type { CategoryNode } from '@/types/catalog'

export type CategoryHit = {
  node: CategoryNode
  parent: CategoryNode | null
  ancestors: CategoryNode[]
}

export function findCategory(
  tree: CategoryNode[],
  id: string,
  ancestors: CategoryNode[] = [],
): CategoryHit | null {
  for (const node of tree) {
    if (node.id === id) {
      return { node, parent: ancestors.at(-1) ?? null, ancestors }
    }
    if (node.children?.length) {
      const hit = findCategory(node.children, id, [...ancestors, node])
      if (hit) return hit
    }
  }
  return null
}

export function findCategoryByName(tree: CategoryNode[], name: string): CategoryNode | null {
  for (const node of tree) {
    if (node.name === name) return node
    if (node.children?.length) {
      const hit = findCategoryByName(node.children, name)
      if (hit) return hit
    }
  }
  return null
}

export function highlightParts(text: string, query: string): Array<{ text: string; hit: boolean }> {
  const q = query.trim()
  if (!q) return [{ text, hit: false }]
  const escaped = q.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
  const re = new RegExp(`(${escaped})`, 'ig')
  return text
    .split(re)
    .filter((part) => part.length > 0)
    .map((part) => ({ text: part, hit: part.toLowerCase() === q.toLowerCase() }))
}

export function displayPrice(value: string | number) {
  const n = typeof value === 'number' ? value : Number(value)
  if (Number.isNaN(n)) return '—'
  return Math.round(n).toLocaleString('en-US')
}

/** 与购物车「仅剩」同一阈值：库存提示 >5 视为现货。 */
export const STOCK_TIGHT_MAX = 5

export function skuStockHintCopy(stockHint: number) {
  if (stockHint <= 0) return '暂无库存'
  const availability = stockHint > STOCK_TIGHT_MAX ? '现货' : '紧张'
  return `库存提示约 ${stockHint} 件 · ${availability}`
}

export function productAvailabilityLabel(skus: Array<{ onSale: boolean; stockHint: number }>) {
  return skus.some((sku) => sku.onSale && sku.stockHint > STOCK_TIGHT_MAX) ? '现货' : '紧张'
}

export function specChipLabel(
  specAxes: Array<{ name: string; values: string[] }>,
  skus: Array<{ specs: Record<string, string>; price: string }>,
  selected: Record<string, string>,
  axisName: string,
  value: string,
) {
  const axis = specAxes.find((item) => item.name === axisName)
  if (!axis) return value
  const prices: string[] = []
  const priceByValue: Record<string, string> = {}
  for (const option of axis.values) {
    const next = { ...selected, [axisName]: option }
    const sku = skus.find((item) => specAxes.every((ax) => item.specs[ax.name] === next[ax.name]))
    if (sku) {
      priceByValue[option] = sku.price
      prices.push(sku.price)
    }
  }
  if (new Set(prices).size <= 1) return value
  const price = priceByValue[value]
  return price ? `${value} · ¥${displayPrice(price)}` : value
}
