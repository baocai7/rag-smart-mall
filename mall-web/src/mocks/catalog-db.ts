/** 从合成目录读取分类、品牌、商品与推荐；delay 用来模拟响应耗时，搜索只是字符串包含过滤，不运行 ES/BM25/向量检索。 */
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

/** 递归收集目标分类及其后代；未找到目标时保留该 ID 供兼容的前缀过滤使用。 */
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

/** 仅价格升/降序会改变排序，其它 sort 值保留种子顺序，不计算相关性分数。 */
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

/** 识别 SearchPage 模拟故障时附加的内部标记；HTTP 503 由处理器生成。 */
export function isSearchEsDownQuery(query: ProductQuery = {}) {
  return Boolean(query.q?.includes('__es_down__'))
}

export function stripSearchEsDownFlag(query: ProductQuery = {}): ProductQuery {
  if (!query.q?.includes('__es_down__')) return query
  return { ...query, q: query.q.replace(/\s*__es_down__/g, '').trim() || undefined }
}

/** 筛掉下架商品后执行分类/品牌/价格/关键词过滤并分页；空关键词结果只给出前三个根分类建议。 */
export async function mockSearchProducts(query: ProductQuery = {}): Promise<PageResult<ProductSummary>> {
  await delay()

  // ES 故障由 searchHandlers 返回 HTTP 503；此处只做关键词检索，不静默扫库冒充降级成功。
  const normalized = stripSearchEsDownFlag(query)
  const page = Math.max(1, normalized.page || 1)
  const size = Math.min(100, Math.max(1, normalized.size || 20))
  let list = demoProducts.filter((p) => p.onSale)

  if (normalized.categoryId) {
    list = list.filter((p) => matchesCategory(p.categoryId, normalized.categoryId!))
  }
  if (normalized.brand) {
    list = list.filter((p) => p.brand === normalized.brand)
  }
  if (normalized.minPrice != null) {
    list = list.filter((p) => toNumber(p.price) >= normalized.minPrice!)
  }
  if (normalized.maxPrice != null) {
    list = list.filter((p) => toNumber(p.price) <= normalized.maxPrice!)
  }

  const q = normalized.q?.trim().toLowerCase()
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

  list = sortItems(list, normalized.sort)
  const total = list.length
  const start = (page - 1) * size
  const items = list.slice(start, start + size)
  return { items, total, page, size, suggest }
}

/** 仅返回存在且在售的合成商品，否则返回 null；返回原对象引用，没有深拷贝隔离。 */
export async function mockProductDetail(id: string): Promise<ProductDetail | null> {
  await delay()
  const found = demoProductDetails.find((p) => p.id === id)
  if (!found || !found.onSale) return null
  return found
}

/** 选择前 6 件在售商品并循环分配推荐渠道与理由，不使用用户画像或推荐模型。 */
export async function mockHomeRecommendations() {
  await delay()
  const onSale = demoProducts.filter((p) => p.onSale)
  const channels = ['POPULAR', 'NEW', 'SCENE'] as const
  const reasons = ['近期热门商品', '本期新品推荐', '适合当前购物场景']
  return onSale.slice(0, 6).map((product, index) => ({
    product,
    reason: reasons[index % reasons.length],
    channel: channels[index % channels.length],
  }))
}
