import {
  demoBrands,
  demoCategoryTree,
  demoProductDetails,
  demoProducts,
} from '@/mocks/demo-data'
import type {
  CategoryNode,
  PageResult,
  ProductDetail,
  ProductQuery,
  ProductSummary,
  SortKey,
} from '@/types/catalog'
import { delay } from '@/utils/delay'

function collectCategoryIds(rootId: string, tree: CategoryNode[]): Set<string> {
  const ids = new Set<string>()

  function walk(nodes: CategoryNode[]): boolean {
    for (const node of nodes) {
      if (node.id === rootId) {
        const collect = (n: CategoryNode) => {
          ids.add(n.id)
          n.children?.forEach(collect)
        }
        collect(node)
        return true
      }
      if (node.children && walk(node.children)) return true
    }
    return false
  }

  walk(tree)
  if (!ids.size) ids.add(rootId)
  return ids
}

function matchesCategory(productCategoryId: string, selectedId: string) {
  const ids = collectCategoryIds(selectedId, demoCategoryTree)
  if (ids.has(productCategoryId)) return true
  return productCategoryId.startsWith(`${selectedId}-`)
}

function toNumber(price: string) {
  return Number(price)
}

function sortItems(items: ProductSummary[], sort: SortKey = 'relevance') {
  const cloned = [...items]
  if (sort === 'price_asc') cloned.sort((a, b) => toNumber(a.price) - toNumber(b.price))
  if (sort === 'price_desc') cloned.sort((a, b) => toNumber(b.price) - toNumber(a.price))
  return cloned
}

export async function mockCategoryTree() {
  await delay()
  return demoCategoryTree
}

export async function mockBrands() {
  await delay(120)
  return demoBrands
}

export async function mockSearchProducts(query: ProductQuery = {}): Promise<PageResult<ProductSummary>> {
  await delay()

  if (query.q?.includes('__es_down__')) {
    return {
      items: [],
      total: 0,
      page: query.page || 1,
      size: query.size || 20,
      degraded: true,
      message: '搜索服务暂时不可用，请稍后重试。不会静默降级为数据库全表扫描结果。',
      traceId: `tr-es-${Date.now().toString(36)}`,
    }
  }

  const page = Math.max(1, query.page || 1)
  const size = Math.min(100, Math.max(1, query.size || 20))
  let list = demoProducts.filter((p) => p.onSale)

  if (query.categoryId) {
    list = list.filter((p) => matchesCategory(p.categoryId, query.categoryId!))
  }
  if (query.brand) {
    list = list.filter((p) => p.brand === query.brand)
  }
  if (query.minPrice != null) {
    list = list.filter((p) => toNumber(p.price) >= query.minPrice!)
  }
  if (query.maxPrice != null) {
    list = list.filter((p) => toNumber(p.price) <= query.maxPrice!)
  }

  const q = query.q?.trim().toLowerCase()
  let suggest: string[] | undefined
  if (q) {
    list = list.filter(
      (p) =>
        p.title.toLowerCase().includes(q) ||
        p.brand.toLowerCase().includes(q) ||
        p.categoryName.toLowerCase().includes(q),
    )
    if (!list.length) {
      suggest = demoCategoryTree.slice(0, 3).map((c) => c.name)
    }
  }

  list = sortItems(list, query.sort)
  const total = list.length
  const start = (page - 1) * size
  const items = list.slice(start, start + size)
  return { items, total, page, size, suggest }
}

export async function mockProductDetail(id: string): Promise<ProductDetail | null> {
  await delay()
  const found = demoProductDetails.find((p) => p.id === id)
  if (!found || !found.onSale) return null
  return found
}

export async function mockHomeRecommendations() {
  await delay()
  const onSale = demoProductDetails.filter((p) => p.onSale)
  const channels = ['POPULAR', 'NEW', 'SCENE'] as const
  const reasons = ['近期热门商品', '本期新品推荐', '适合当前购物场景']
  return onSale.slice(0, 6).map((product, index) => ({
    product,
    reason: reasons[index % reasons.length],
    channel: channels[index % channels.length],
  }))
}
