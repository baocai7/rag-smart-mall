import { beforeEach, describe, expect, it, vi } from 'vitest'
import { useShoppingGuide } from '@/composables/useShoppingGuide'
import * as catalogApi from '@/api/domains/catalog/catalog.api'
import type { CategoryNode, ProductDetail, ProductSummary } from '@/types/catalog'

const MOCK_CATEGORIES: CategoryNode[] = [
  { id: 'cat-1', name: '耳机', level: 1, sort: 1, parentId: null },
  { id: 'cat-2', name: '音箱', level: 1, sort: 2, parentId: null },
  { id: 'cat-3', name: '键盘鼠标', level: 1, sort: 3, parentId: null },
]

const MOCK_PRODUCTS: ProductSummary[] = [
  {
    id: 'prod-1',
    title: '智听 Pro 降噪耳机',
    subtitle: '主动降噪 舒适佩戴',
    price: '899.00',
    cover: 'https://example.com/cover1.jpg',
    categoryId: 'cat-1',
    categoryName: '耳机',
    onSale: true,
    stockAvailable: true,
  },
  {
    id: 'prod-2',
    title: '声湃 Mini 蓝牙耳机',
    subtitle: '超长续航 运动防水',
    price: '299.00',
    cover: 'https://example.com/cover2.jpg',
    categoryId: 'cat-1',
    categoryName: '耳机',
    onSale: true,
    stockAvailable: true,
  },
  {
    id: 'prod-3',
    title: '云文档机械键盘 K87',
    subtitle: '客制化 白轴',
    price: '459.00',
    cover: 'https://example.com/cover3.jpg',
    categoryId: 'cat-3',
    categoryName: '键盘鼠标',
    onSale: true,
    stockAvailable: false,
  },
  {
    id: 'prod-4',
    title: '漫步者旗舰降噪耳机 Pro',
    subtitle: '旗舰发烧音质',
    price: '1299.00',
    cover: 'https://example.com/cover4.jpg',
    categoryId: 'cat-1',
    categoryName: '耳机',
    onSale: true,
    stockAvailable: true,
  },
]

const MOCK_DETAIL: ProductDetail = {
  id: 'prod-1',
  title: '智听 Pro 降噪耳机',
  subtitle: '主动降噪 舒适佩戴',
  price: '899.00',
  cover: 'https://example.com/cover1.jpg',
  categoryId: 'cat-1',
  categoryName: '耳机',
  onSale: true,
  description: '通勤与办公降噪首选',
  sellingPoints: ['深度降噪', '舒适佩戴', '双设备连接'],
  images: ['https://example.com/cover1.jpg'],
  skus: [
    {
      id: 'sku-1',
      specJson: '{"颜色":"曜石黑"}',
      price: '899.00',
      stockOnHand: 10,
      stockReserved: 1,
      skuCode: 'SKU-001',
    },
  ],
}

describe('AI 导购多轮槽位增量映射与推荐 (BE-Day 54 MERGE 对齐)', () => {
  beforeEach(() => {
    vi.restoreAllMocks()
    vi.spyOn(catalogApi, 'fetchCategoryTree').mockResolvedValue(MOCK_CATEGORIES)
    vi.spyOn(catalogApi, 'searchProducts').mockResolvedValue({
      items: MOCK_PRODUCTS,
      total: MOCK_PRODUCTS.length,
      page: 1,
      size: 40,
    })
    vi.spyOn(catalogApi, 'fetchProductDetail').mockResolvedValue(MOCK_DETAIL)
  })

  it('初始状态为引导开场白，槽位为空', () => {
    const guide = useShoppingGuide()
    expect(guide.messages.value.length).toBe(1)
    expect(guide.messages.value[0].text).toContain('我是智购 AI 导购')
    expect(guide.slots.value).toEqual({})
    expect(guide.round.value).toBe(0)
    expect(guide.finished.value).toBe(false)
  })

  it('首轮自然语言提问抽取品类与场景，并支持增量保留', async () => {
    const guide = useShoppingGuide()
    await guide.send('想买个通勤用的降噪耳机')

    expect(guide.slots.value.category).toBe('耳机')
    expect(guide.slots.value.scenario).toBe('通勤')
    // 预算未提及，应处于未定义状态
    expect(guide.slots.value.budgetMax).toBeUndefined()
  })

  it('多轮自然语言增量输入合并预算与现货约束 (MERGE 模式)', async () => {
    const guide = useShoppingGuide()
    // 第 1 轮：确定品类
    await guide.send('想看耳机')
    expect(guide.slots.value.category).toBe('耳机')

    // 第 2 轮：增量补充预算与现货要求（品类不丢失）
    await guide.send('预算 1000 以内，只要现货')
    expect(guide.slots.value.category).toBe('耳机')
    expect(guide.slots.value.budgetMax).toBe(1000)
    expect(guide.slots.value.onlyInStock).toBe(true)
    expect(guide.slotSummary.value).toContain('品类：耳机')
    expect(guide.slotSummary.value).toContain('预算：0–1000 元')
    expect(guide.slotSummary.value).toContain('仅看现货')
  })

  it('自然语言支持品牌排除 (excludedBrands)', async () => {
    const guide = useShoppingGuide()
    await guide.send('想买降噪耳机，预算1500以内，不要漫步者')

    expect(guide.slots.value.category).toBe('耳机')
    expect(guide.slots.value.budgetMax).toBe(1500)
    expect(guide.slots.value.excludedBrands).toBeDefined()
    expect(guide.slots.value.excludedBrands).toContain('漫步者')
    expect(guide.slotSummary.value).toContain('排除品牌：漫步者')
  })

  it('选择放宽快捷胶囊 (relax chip) 正确移除对应维度约束', async () => {
    const guide = useShoppingGuide()
    await guide.send('预算 500 以内的耳机，只要现货')
    expect(guide.slots.value.budgetMax).toBe(500)
    expect(guide.slots.value.onlyInStock).toBe(true)

    // 触发放宽预算
    await guide.onChip(guide.messages.value[guide.messages.value.length - 1], {
      label: '放宽预算',
      value: 'relax:budget',
    })
    expect(guide.slots.value.budgetMax).toBeUndefined()
    expect(guide.slots.value.category).toBe('耳机') // 品类保留
  })

  it('完成导购推荐时输出带理由的推荐卡片与对比表', async () => {
    const guide = useShoppingGuide()
    await guide.send('通勤降噪耳机，预算 1000 以内，性价比优先')

    // 满足条件直接进入推荐
    expect(guide.finished.value).toBe(true)
    const lastMsg = guide.messages.value[guide.messages.value.length - 1]
    expect(lastMsg.kind).toBe('recommend')
    expect(lastMsg.recommendations?.length).toBeGreaterThan(0)
    expect(lastMsg.comparison?.length).toBe(4) // 价格、核心卖点、现货时效、适用场景
  })

  it('activeSlotItems 正确提取结构化偏好列表并支持直接通过 relaxConstraint 清除单维度', async () => {
    const guide = useShoppingGuide()
    await guide.send('通勤用的耳机，预算 800 以内，只要现货，不要漫步者')

    const items = guide.activeSlotItems.value
    expect(items.some((i) => i.key === 'category' && i.value === '耳机')).toBe(true)
    expect(items.some((i) => i.key === 'scenario' && i.value === '通勤')).toBe(true)
    expect(items.some((i) => i.key === 'budget' && i.value.includes('800'))).toBe(true)
    expect(items.some((i) => i.key === 'stock' && i.value === '仅看现货')).toBe(true)
    expect(items.some((i) => i.key === 'brands' && i.value.includes('漫步者'))).toBe(true)

    // 单独解除品牌排除限制
    await guide.relaxConstraint('brands')
    expect(guide.slots.value.excludedBrands).toBeUndefined()
    expect(guide.slots.value.category).toBe('耳机') // 其他限制保持

    // 全部重置
    await guide.relaxConstraint('all')
    expect(guide.slots.value).toEqual({})
    expect(guide.activeSlotItems.value.length).toBe(0)
  })
})
