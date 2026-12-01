/**
 * 商品目录与规格展示工具模块：
 * 提供类目树查找、搜索关键词高亮切分、价格格式化、库存状态文案与规格标签价格拼接等功能。
 */
import type { CategoryNode } from '@/types/catalog'

/** 类目树递归命中结果：包含目标节点、直接父节点和完整祖先路径 */
export type CategoryHit = {
  node: CategoryNode
  parent: CategoryNode | null
  ancestors: CategoryNode[]
}

/**
 * 在类目树中按类目 ID 递归查找节点及其祖先链路。
 * @param tree 类目树节点数组
 * @param id 目标类目 ID
 * @param ancestors 递归过程中累积的祖先节点列表
 * @returns 命中的节点与祖先信息，未找到返回 `null`
 */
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

/**
 * 在类目树中按精确名称递归查找类目节点。
 * @param tree 类目树节点数组
 * @param name 目标类目名称
 * @returns 命中的类目节点，未找到返回 `null`
 */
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

/**
 * 将文本按查询词拆分为高亮片段数组（忽略大小写，并自动转义正则特殊字符）。
 * @param text 原始文本
 * @param query 搜索关键词
 * @returns 分段数组，每项包含 `text` 与是否命中的标记 `hit`
 */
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

/**
 * 将数值或金额字符串格式化为千分位整数展示文本；NaN 返回 `—`，不用于结算金额计算。
 * @param value 价格数值或数字字符串
 * @returns 格式化后的价格文本
 */
export function displayPrice(value: string | number) {
  const n = typeof value === 'number' ? value : Number(value)
  if (Number.isNaN(n)) return '—'
  return Math.round(n).toLocaleString('en-US')
}

/** 与购物车「仅剩」同一阈值：库存提示 >5 视为现货。 */
export const STOCK_TIGHT_MAX = 5

/**
 * 根据 SKU 库存提示数生成详情页库存状态文案。
 * @param stockHint SKU 库存提示数量
 * @returns 非正数提示暂无库存，正数返回约计件数与现货/紧张标签；这不是库存预占结果
 */
export function skuStockHintCopy(stockHint: number) {
  if (stockHint <= 0) return '暂无库存'
  const availability = stockHint > STOCK_TIGHT_MAX ? '现货' : '紧张'
  return `库存提示约 ${stockHint} 件 · ${availability}`
}

/**
 * 判断商品下是否有在售且库存充足的 SKU，返回整体供货状态标签。
 * @param skus 商品下的 SKU 列表
 * @returns `'现货'` 或 `'紧张'`；没有在售 SKU 或全部无库存也返回紧张，不单列无货状态
 */
export function productAvailabilityLabel(skus: Array<{ onSale: boolean; stockHint: number }>) {
  return skus.some((sku) => sku.onSale && sku.stockHint > STOCK_TIGHT_MAX) ? '现货' : '紧张'
}

/**
 * 为规格选项生成展示标签：当同一规格轴不同取值对应不同 SKU 价格时，附加价格提示。
 * @param specAxes 商品所有规格轴定义
 * @param skus 商品全部 SKU 列表
 * @param selected 当前已选规格映射
 * @param axisName 当前规格轴名称
 * @param value 当前规格选项值
 * @returns 展示标签（可能附带 ` · ¥价格`）
 */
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
