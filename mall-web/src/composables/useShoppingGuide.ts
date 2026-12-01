import { computed, ref } from 'vue'
import { fetchCategoryTree, fetchProductDetail, searchProducts } from '@/api/domains/catalog/catalog.api'
import type { CategoryNode, ProductDetail, ProductSummary } from '@/types/catalog'
import { findCategoryByName, productAvailabilityLabel } from '@/utils/catalog'

/** 本地规则导购的累计偏好槽位；不是服务端导购方案或模型推断结果。 */
export interface GuideSlots {
  category?: string
  categoryId?: string
  budgetMin?: number
  budgetMax?: number
  scenario?: string
  preference?: string
  onlyInStock?: boolean
  excludedBrands?: string[]
}

export interface ActiveSlotItem {
  key: 'category' | 'budget' | 'scenario' | 'preference' | 'stock' | 'brands'
  label: string
  value: string
}

export interface GuideChip {
  label: string
  value: string
}

export interface GuideRecItem {
  product: ProductDetail
  reason: string
  highlights: string[]
  stockLabel: string
}

export interface GuideMessage {
  id: string
  role: 'assistant' | 'user'
  kind: 'text' | 'question' | 'recommend' | 'notice'
  text: string
  chips?: GuideChip[]
  recommendations?: GuideRecItem[]
  comparison?: { label: string; values: string[] }[]
  answered?: boolean
}

const CATEGORY_KEYWORDS: Record<string, string> = {
  耳机: '耳机',
  音箱: '音箱',
  键盘: '键盘鼠标',
  鼠标: '键盘鼠标',
  支架: '支架配件',
  温控: '温控传感',
  空气: '温控传感',
  香薰: '灯饰香氛',
  灯: '灯饰香氛',
  手环: '可穿戴',
  手表: '可穿戴',
  料理机: '厨房电器',
  破壁机: '厨房电器',
  旅行箱: '出行户外',
  露营: '出行户外',
  户外: '出行户外',
}

const GUIDE_CATEGORIES = ['耳机', '音箱', '键盘鼠标', '可穿戴', '出行户外', '灯饰香氛']
const SCENARIOS = ['通勤', '办公', '游戏', '运动', '旅行户外', '居家', '送礼', '学生宿舍']
const PREFERENCES = ['性价比优先', '性能配置', '便携轻便', '颜值设计']
const MAX_ROUNDS = 5

function uid() {
  return `g-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`
}

/** 仅识别正则支持的数字区间/金额，不支持中文数字等自然语言预算的完整理解。 */
function extractBudget(text: string): { min?: number; max?: number } {
  const range = text.match(/(\d+)\s*(?:到|至|—|-|~)\s*(\d+)\s*(?:元|块)?/)
  if (range) return { min: Number(range[1]), max: Number(range[2]) }
  const m = text.match(/(\d{2,5})\s*(?:元|块|k|千)?/)
  if (m) {
    let n = Number(m[1])
    if (/k|千/.test(m[0])) n *= 1000
    if (/以上|起|至少|不低于/.test(text)) return { min: n }
    return { max: n }
  }
  return {}
}

function extractStockFilter(text: string): boolean | undefined {
  if (/(?:只看|只要|必须有|需有|仅看)现货|有货|现货速发/.test(text)) return true
  if (/不限库存|无货也|缺货也/.test(text)) return false
  return undefined
}

function extractExcludedBrands(text: string): string[] {
  const matches = text.match(/(?:不要|排除|除开|除了|不用)([\u4e00-\u9fa5a-zA-Z0-9]+)/g)
  if (!matches) return []
  const brands: string[] = []
  for (const m of matches) {
    const brand = m.replace(/^(?:不要|排除|除开|除了|不用)/, '').trim()
    if (brand && brand.length <= 10 && !/耳机|音箱|键盘|商品|东西|货|其它|其他/.test(brand)) {
      brands.push(brand)
    }
  }
  return brands
}

function stockLabel(product: ProductDetail) {
  return productAvailabilityLabel(product.skus)
}

/** 基于本地关键词、追问和商品列表评分的导购；商品由 API 获取，提问、排序和推荐理由由前端规则生成。 */
export function useShoppingGuide() {
  const messages = ref<GuideMessage[]>([])
  const slots = ref<GuideSlots>({})
  const round = ref(0)
  const busy = ref(false)
  const finished = ref(false)
  const catalog = ref<ProductSummary[]>([])
  const tree = ref<CategoryNode[]>([])

  const slotSummary = computed(() => {
    const parts: string[] = []
    if (slots.value.category) parts.push(`品类：${slots.value.category}`)
    if (slots.value.budgetMax || slots.value.budgetMin) {
      parts.push(`预算：${slots.value.budgetMin ?? 0}–${slots.value.budgetMax ?? '∞'} 元`)
    }
    if (slots.value.scenario) parts.push(`场景：${slots.value.scenario}`)
    if (slots.value.preference) parts.push(`偏好：${slots.value.preference}`)
    if (slots.value.onlyInStock) parts.push('仅看现货')
    if (slots.value.excludedBrands?.length) {
      parts.push(`排除品牌：${slots.value.excludedBrands.join('、')}`)
    }
    return parts
  })

  const activeSlotItems = computed<ActiveSlotItem[]>(() => {
    const items: ActiveSlotItem[] = []
    if (slots.value.category) {
      items.push({ key: 'category', label: '品类', value: slots.value.category })
    }
    if (slots.value.budgetMax !== undefined || slots.value.budgetMin !== undefined) {
      const minText = slots.value.budgetMin !== undefined ? `¥${slots.value.budgetMin}` : '¥0'
      const maxText = slots.value.budgetMax !== undefined ? `¥${slots.value.budgetMax}` : '不限'
      items.push({ key: 'budget', label: '预算', value: `${minText}–${maxText}` })
    }
    if (slots.value.scenario) {
      items.push({ key: 'scenario', label: '场景', value: slots.value.scenario })
    }
    if (slots.value.preference) {
      items.push({ key: 'preference', label: '偏好', value: slots.value.preference })
    }
    if (slots.value.onlyInStock) {
      items.push({ key: 'stock', label: '库存', value: '仅看现货' })
    }
    if (slots.value.excludedBrands?.length) {
      items.push({ key: 'brands', label: '排除', value: slots.value.excludedBrands.join('、') })
    }
    return items
  })

  function pushAssistant(msg: Omit<GuideMessage, 'id' | 'role'>) {
    messages.value.push({ id: uid(), role: 'assistant', ...msg })
  }

  function pushUser(text: string) {
    messages.value.push({ id: uid(), role: 'user', kind: 'text', text })
  }

  /** 缓存一页最多 40 件在售商品和类目树；后续候选只来自这份快照，不代表全库搜索。 */
  async function ensureCatalog() {
    if (catalog.value.length && tree.value.length) return
    const [nodes, page] = await Promise.all([
      fetchCategoryTree(),
      searchProducts({ onSaleOnly: true, size: 40 }),
    ])
    tree.value = nodes
    catalog.value = page.items
  }

  function resolveCategory(name: string) {
    const node = findCategoryByName(tree.value, name)
    slots.value.category = name
    slots.value.categoryId = node?.id
  }

  /** 先按品类、预算与库存提示过滤；品牌排除当前匹配标题/副标题，未知库存不会被仅现货条件排除。 */
  function candidates(): ProductSummary[] {
    return catalog.value.filter((product) => {
      if (!product.onSale) return false
      if (slots.value.categoryId && product.categoryId !== slots.value.categoryId) {
        if (!product.categoryId.startsWith(`${slots.value.categoryId}-`) && product.categoryName !== slots.value.category) {
          return false
        }
      } else if (slots.value.category && product.categoryName !== slots.value.category) {
        return false
      }
      const price = Number(product.price)
      if (slots.value.budgetMax !== undefined && price > slots.value.budgetMax) return false
      if (slots.value.budgetMin !== undefined && price < slots.value.budgetMin) return false
      if (slots.value.onlyInStock && product.stockAvailable === false) return false
      if (slots.value.excludedBrands?.length) {
        const textToMatch = `${product.title} ${product.subtitle || ''}`
        if (slots.value.excludedBrands.some((b) => textToMatch.includes(b))) return false
      }
      return true
    })
  }

  /** 新文本只覆盖本次识别到的槽位；排除品牌累计合并，未提及的旧偏好继续保留。 */
  function extractSlots(text: string) {
    for (const [kw, cat] of Object.entries(CATEGORY_KEYWORDS)) {
      if (text.includes(kw)) {
        resolveCategory(cat)
        break
      }
    }
    const budget = extractBudget(text)
    if (budget.max !== undefined) slots.value.budgetMax = budget.max
    if (budget.min !== undefined) slots.value.budgetMin = budget.min
    for (const scene of SCENARIOS) {
      if (text.includes(scene.replace(/户外|宿舍/, '')) || text.includes(scene)) {
        slots.value.scenario = scene
        break
      }
    }
    for (const preference of PREFERENCES) {
      if (text.includes(preference.slice(0, 2))) {
        slots.value.preference = preference
        break
      }
    }
    const stockPref = extractStockFilter(text)
    if (stockPref !== undefined) {
      slots.value.onlyInStock = stockPref
    }
    const excluded = extractExcludedBrands(text)
    if (excluded.length > 0) {
      const existing = new Set(slots.value.excludedBrands || [])
      excluded.forEach((b) => existing.add(b))
      slots.value.excludedBrands = Array.from(existing)
    }
  }

  function ask(slotKey: string, text: string, chips: GuideChip[]) {
    round.value += 1
    pushAssistant({
      kind: 'question',
      text,
      chips: [...chips, { label: '不限', value: `${slotKey}:*` }],
    })
  }

  /** 场景与偏好命中按固定权重加分，不是模型相关性或检索分；当前排序调用只传商品摘要。 */
  function score(product: ProductSummary, detail?: ProductDetail | null) {
    let value = 0
    const haystack = `${product.title}${product.subtitle || ''}${detail?.description || ''}${detail?.sellingPoints.join('') || ''}`
    if (slots.value.scenario && haystack.includes(slots.value.scenario.replace(/户外/, ''))) value += 2
    if (slots.value.preference) {
      const kw = slots.value.preference.slice(0, 2)
      if (kw === '性价' && Number(product.price) < 500) value += 2
      if (kw === '性能' && (detail?.sellingPoints.length || 0) >= 3) value += 2
      if (kw === '便携' && /折叠|轻|迷你|便携/.test(haystack)) value += 2
      if (kw === '颜值' && (detail?.images.length || 0) > 1) value += 2
    }
    if (slots.value.budgetMax !== undefined && Number(product.price) <= slots.value.budgetMax) value += 2
    return value
  }

  /** 拼接规则文案与商品卖点；场景适配、性价比与速发字样不是额外接口验证过的承诺。 */
  function makeReason(product: ProductDetail) {
    const price = Number(product.price)
    const parts: string[] = []
    if (slots.value.budgetMax !== undefined && price <= slots.value.budgetMax) {
      parts.push(`¥${Math.round(price)} 在你的预算内`)
    } else {
      parts.push(`¥${Math.round(price)}`)
    }
    if (slots.value.scenario) parts.push(`${product.sellingPoints[0]} 适合${slots.value.scenario}场景`)
    else parts.push(`主打${product.sellingPoints[0]}`)
    if (slots.value.preference === '性价比优先') parts.push('同品类里价格更友好')
    if (slots.value.onlyInStock) parts.push('现货速发')
    return parts.join('；')
  }

  /** 从当前候选选前三并并行取详情；空详情过滤，任一请求拒绝仍向上抛出，finished 在取详情前已置位。 */
  async function recommend() {
    finished.value = true
    const pool = candidates()
    if (!pool.length) {
      pushAssistant({
        kind: 'notice',
        text: '按当前偏好没有完全匹配的商品。可以放宽预算，或换个品类再让我挑一轮。',
        chips: [
          { label: '放宽预算', value: 'relax:budget' },
          { label: '换个品类', value: 'relax:category' },
          { label: '看全部在售', value: 'relax:all' },
        ],
      })
      return
    }
    const ranked = [...pool]
      .sort((a, b) => score(b) - score(a))
      .slice(0, 3)
    const details = (
      await Promise.all(ranked.map((item) => fetchProductDetail(item.id)))
    ).filter((item): item is ProductDetail => Boolean(item))
    if (!details.length) {
      pushAssistant({ kind: 'notice', text: '候选商品详情暂时读不到，请稍后再试。' })
      return
    }
    const items: GuideRecItem[] = details.map((product) => ({
      product,
      reason: makeReason(product),
      highlights: product.sellingPoints.slice(0, 3),
      stockLabel: stockLabel(product),
    }))
    pushAssistant({
      kind: 'recommend',
      text: `结合你提供的信息${slotSummary.value.length ? `（${slotSummary.value.join(' · ')}）` : ''}，从 ${pool.length} 个候选里挑出这 ${items.length} 款——理由都写在卡片上了：`,
      recommendations: items,
      comparison: [
        { label: '价格', values: details.map((item) => `¥${Math.round(Number(item.price))}`) },
        { label: '核心卖点', values: details.map((item) => item.sellingPoints[0] || '—') },
        { label: '现货时效', values: details.map((item) => stockLabel(item)) },
        { label: '适用场景', values: details.map((item) => item.sellingPoints[1] || slots.value.scenario || '通用推荐') },
      ],
    })
  }

  /** 达到五轮或候选不超过五件即给推荐，否则依次补品类、预算、场景和偏好。 */
  async function nextStep() {
    await ensureCatalog()
    const pool = candidates()
    if (round.value >= MAX_ROUNDS || pool.length <= 5) {
      await recommend()
      return
    }
    if (!slots.value.category) {
      ask(
        'category',
        '先帮你圈个范围——想买哪一类？',
        GUIDE_CATEGORIES.map((name) => ({ label: name, value: `category:${name}` })),
      )
      return
    }
    if (slots.value.budgetMax === undefined && slots.value.budgetMin === undefined) {
      ask('budget', `「${slots.value.category}」里有 ${pool.length} 件候选。预算大概在什么区间？`, [
        { label: '500 元以内', value: 'budget:0-500' },
        { label: '1000 元以内', value: 'budget:0-1000' },
        { label: '2000 元以内', value: 'budget:0-2000' },
        { label: '2000 元以上', value: 'budget:2000-*' },
      ])
      return
    }
    if (!slots.value.scenario) {
      ask(
        'scenario',
        `主要在什么场景用？这样我能把「${slots.value.category}」挑得更准。`,
        SCENARIOS.map((scene) => ({ label: scene, value: `scenario:${scene}` })),
      )
      return
    }
    if (!slots.value.preference) {
      ask(
        'preference',
        '最后确认一下更看重哪一点：',
        PREFERENCES.map((preference) => ({ label: preference, value: `preference:${preference}` })),
      )
      return
    }
    await recommend()
  }

  /** 芯片编码只修改本地槽位；星号直接跳过本次写入，并不持久标记该槽位已回答。 */
  function applyChip(value: string): string | null {
    const [key, raw] = value.split(':')
    if (key === 'relax') {
      if (raw === 'budget') {
        delete slots.value.budgetMax
        delete slots.value.budgetMin
        return '已放宽预算限制'
      }
      if (raw === 'category') {
        delete slots.value.category
        delete slots.value.categoryId
        return '已移除品类限制'
      }
      if (raw === 'stock') {
        delete slots.value.onlyInStock
        return '已取消仅现货限制'
      }
      if (raw === 'brands') {
        delete slots.value.excludedBrands
        return '已取消排除品牌限制'
      }
      if (raw === 'all') {
        slots.value = {}
        return '已清空所有偏好，展示全部在售'
      }
      return null
    }
    if (raw === '*') return null
    if (key === 'stock') {
      slots.value.onlyInStock = raw === 'in_stock'
      return raw === 'in_stock' ? '已筛选现货商品' : null
    }
    if (key === 'category' && raw) resolveCategory(raw)
    if (key === 'scenario') slots.value.scenario = raw
    if (key === 'preference') slots.value.preference = raw
    if (key === 'budget') {
      const [min, max] = raw.split('-')
      if (min && min !== '*') slots.value.budgetMin = Number(min)
      if (max && max !== '*') slots.value.budgetMax = Number(max)
    }
    return null
  }

  /** 短暂延迟用于交互节奏，busy 期间忽略重复点击；finally 释放忙碌态，失败交给调用方。 */
  async function onChip(msg: GuideMessage, chip: GuideChip) {
    if (busy.value) return
    msg.answered = true
    pushUser(chip.label)
    const relaxNote = applyChip(chip.value)
    busy.value = true
    try {
      await new Promise((resolve) => window.setTimeout(resolve, 280))
      if (relaxNote) pushAssistant({ kind: 'notice', text: `${relaxNote}，我重新筛一下……` })
      await nextStep()
    } finally {
      busy.value = false
    }
  }

  async function send(text: string) {
    const q = text.trim()
    if (!q || busy.value) return
    pushUser(q)
    extractSlots(q)
    busy.value = true
    try {
      await new Promise((resolve) => window.setTimeout(resolve, 280))
      await nextStep()
    } finally {
      busy.value = false
    }
  }

  // 重置消息、偏好和商品缓存；未在此中止已发起的异步请求。
  function reset() {
    messages.value = []
    slots.value = {}
    round.value = 0
    finished.value = false
    catalog.value = []
    pushAssistant({
      kind: 'text',
      text: '我是智购 AI 导购。直接告诉我你想买什么、预算多少、给谁用——我会像导购一样问清楚几个关键点，再给你带理由的推荐。试试：「想买露营用的装备，预算一千左右」',
    })
  }

  /** 从调用方的本机快照恢复消息和槽位，不请求服务端恢复，也不在这里验证商品快照新鲜度。 */
  function hydrate(input: {
    messages: GuideMessage[]
    slots?: GuideSlots
    round?: number
    finished?: boolean
  }) {
    messages.value = input.messages.map((item) => ({ ...item }))
    slots.value = { ...(input.slots || {}) }
    round.value = input.round ?? 0
    finished.value = Boolean(input.finished)
    busy.value = false
  }

  async function relaxConstraint(
    type: 'budget' | 'category' | 'stock' | 'brands' | 'scenario' | 'preference' | 'all',
  ) {
    if (busy.value) return
    let note = ''
    if (type === 'budget') {
      delete slots.value.budgetMax
      delete slots.value.budgetMin
      note = '已放宽预算限制'
    } else if (type === 'category') {
      delete slots.value.category
      delete slots.value.categoryId
      note = '已移除品类限制'
    } else if (type === 'stock') {
      delete slots.value.onlyInStock
      note = '已取消仅看现货限制'
    } else if (type === 'brands') {
      delete slots.value.excludedBrands
      note = '已取消排除品牌限制'
    } else if (type === 'scenario') {
      delete slots.value.scenario
      note = '已移除使用场景限制'
    } else if (type === 'preference') {
      delete slots.value.preference
      note = '已移除偏好侧重'
    } else if (type === 'all') {
      slots.value = {}
      note = '已清空所有偏好'
    }
    pushAssistant({ kind: 'notice', text: `${note}，我重新为你调整推荐……` })
    busy.value = true
    try {
      await new Promise((resolve) => window.setTimeout(resolve, 200))
      await nextStep()
    } finally {
      busy.value = false
    }
  }

  reset()
  return {
    messages,
    slots,
    slotSummary,
    activeSlotItems,
    round,
    busy,
    finished,
    send,
    onChip,
    relaxConstraint,
    reset,
    hydrate,
    MAX_ROUNDS,
  }
}
