import { computed, ref } from 'vue'
import { demoCategories, demoProductDetails } from '@/mocks/demo-data'
import type { ProductDetail } from '@/types/catalog'

/** 导购偏好槽位（对应后端 guide:session:{userId} 中的 slots） */
export interface GuideSlots {
  category?: string
  budgetMin?: number
  budgetMax?: number
  scenario?: string
  preference?: string
}

export interface GuideChip {
  label: string
  value: string
}

export interface GuideRecItem {
  product: ProductDetail
  reason: string
  highlights: string[]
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

const SCENARIOS = ['通勤', '办公', '游戏', '运动', '旅行户外', '居家', '送礼', '学生宿舍']
const PREFERENCES = ['性价比优先', '性能配置', '便携轻便', '颜值设计']

const MAX_ROUNDS = 5

function uid() {
  return `g-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`
}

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

export function useShoppingGuide() {
  const messages = ref<GuideMessage[]>([])
  const slots = ref<GuideSlots>({})
  const round = ref(0)
  const busy = ref(false)
  const finished = ref(false)

  const slotSummary = computed(() => {
    const parts: string[] = []
    if (slots.value.category) parts.push(`品类：${slots.value.category}`)
    if (slots.value.budgetMax || slots.value.budgetMin)
      parts.push(
        `预算：${slots.value.budgetMin ?? 0}–${slots.value.budgetMax ?? '∞'} 元`,
      )
    if (slots.value.scenario) parts.push(`场景：${slots.value.scenario}`)
    if (slots.value.preference) parts.push(`偏好：${slots.value.preference}`)
    return parts
  })

  function pushAssistant(msg: Omit<GuideMessage, 'id' | 'role'>) {
    messages.value.push({ id: uid(), role: 'assistant', ...msg })
  }

  function pushUser(text: string) {
    messages.value.push({ id: uid(), role: 'user', kind: 'text', text })
  }

  /** 模拟"向量召回 + 条件过滤"：按槽位过滤商品库 */
  function candidates(): ProductDetail[] {
    return demoProductDetails.filter((p) => {
      if (!p.onSale) return false
      if (slots.value.category && p.categoryName !== slots.value.category) return false
      const price = Number(p.price)
      if (slots.value.budgetMax !== undefined && price > slots.value.budgetMax) return false
      if (slots.value.budgetMin !== undefined && price < slots.value.budgetMin) return false
      return true
    })
  }

  function extractSlots(text: string) {
    for (const [kw, cat] of Object.entries(CATEGORY_KEYWORDS)) {
      if (text.includes(kw)) {
        slots.value.category = cat
        break
      }
    }
    const budget = extractBudget(text)
    if (budget.max !== undefined) slots.value.budgetMax = budget.max
    if (budget.min !== undefined) slots.value.budgetMin = budget.min
    for (const s of SCENARIOS) {
      if (text.includes(s.replace(/户外|宿舍/, '')) || text.includes(s)) {
        slots.value.scenario = s
        break
      }
    }
    for (const p of PREFERENCES) {
      if (text.includes(p.slice(0, 2))) {
        slots.value.preference = p
        break
      }
    }
  }

  function ask(slotKey: string, text: string, chips: GuideChip[]) {
    round.value += 1
    pushAssistant({ kind: 'question', text, chips: [...chips, { label: '不限', value: `${slotKey}:*` }] })
  }

  function score(product: ProductDetail): number {
    let s = 0
    const haystack = `${product.title}${product.description}${product.sellingPoints.join('')}`
    if (slots.value.scenario && haystack.includes(slots.value.scenario.replace(/户外/, ''))) s += 2
    if (slots.value.preference) {
      const kw = slots.value.preference.slice(0, 2)
      if (kw === '性价' && Number(product.price) < 500) s += 2
      if (kw === '性能' && product.sellingPoints.length >= 3) s += 2
      if (kw === '便携' && /折叠|轻|迷你|便携/.test(haystack)) s += 2
      if (kw === '颜值' && product.images.length > 1) s += 2
    }
    if (slots.value.budgetMax !== undefined && Number(product.price) <= slots.value.budgetMax) s += 2
    return s
  }

  function makeReason(product: ProductDetail): string {
    const price = Number(product.price)
    const parts: string[] = []
    if (slots.value.budgetMax !== undefined && price <= slots.value.budgetMax)
      parts.push(`¥${product.price} 在你的预算内`)
    else parts.push(`¥${product.price}`)
    if (slots.value.scenario)
      parts.push(`${product.sellingPoints[0]} 适合${slots.value.scenario}场景`)
    else parts.push(`主打${product.sellingPoints[0]}`)
    if (slots.value.preference === '性价比优先') parts.push('同品类里价格更友好')
    return parts.join('；')
  }

  function recommend() {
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
    const top = [...pool].sort((a, b) => score(b) - score(a)).slice(0, 3)
    const items: GuideRecItem[] = top.map((p) => ({
      product: p,
      reason: makeReason(p),
      highlights: p.sellingPoints.slice(0, 3),
    }))
    pushAssistant({
      kind: 'recommend',
      text: `结合你提供的信息，从 ${pool.length} 个候选里挑出这 ${items.length} 款——理由都写在卡片上了：`,
      recommendations: items,
      comparison: [
        { label: '价格', values: top.map((p) => `¥${p.price}`) },
        { label: '核心卖点', values: top.map((p) => p.sellingPoints[0]) },
        { label: '规格亮点', values: top.map((p) => p.specsTable[0]?.value ?? '—') },
        { label: '库存', values: top.map((p) => (p.skus.some((s) => s.stockHint > 5) ? '现货' : '紧张')) },
      ],
    })
  }

  /** 决定下一步：还缺哪个高区分度槽位 */
  function nextStep() {
    const pool = candidates()
    if (round.value >= MAX_ROUNDS || pool.length <= 5) {
      recommend()
      return
    }
    if (!slots.value.category) {
      ask(
        'category',
        '先帮你圈个范围——想买哪一类？',
        demoCategories.map((c) => ({ label: c.name, value: `category:${c.name}` })),
      )
    } else if (slots.value.budgetMax === undefined && slots.value.budgetMin === undefined) {
      ask('budget', '预算大概在什么区间？', [
        { label: '500 元以内', value: 'budget:0-500' },
        { label: '500–1000 元', value: 'budget:500-1000' },
        { label: '1000–2000 元', value: 'budget:1000-2000' },
        { label: '2000 元以上', value: 'budget:2000-*' },
      ])
    } else if (!slots.value.scenario) {
      ask(
        'scenario',
        `主要在什么场景用？这样我能把「${slots.value.category}」挑得更准。`,
        SCENARIOS.map((s) => ({ label: s, value: `scenario:${s}` })),
      )
    } else if (!slots.value.preference) {
      ask(
        'preference',
        '最后确认一下更看重哪一点：',
        PREFERENCES.map((p) => ({ label: p, value: `preference:${p}` })),
      )
    } else {
      recommend()
    }
  }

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
        return '已移除品类限制'
      }
      if (raw === 'all') {
        slots.value = {}
        return '已清空所有偏好，展示全部在售'
      }
      return null
    }
    if (raw === '*') return null
    if (key === 'category') slots.value.category = raw
    if (key === 'scenario') slots.value.scenario = raw
    if (key === 'preference') slots.value.preference = raw
    if (key === 'budget') {
      const [min, max] = raw.split('-')
      if (min && min !== '*') slots.value.budgetMin = Number(min)
      if (max && max !== '*') slots.value.budgetMax = Number(max)
    }
    return null
  }

  async function onChip(msg: GuideMessage, chip: GuideChip) {
    if (busy.value) return
    msg.answered = true
    pushUser(chip.label)
    const relaxNote = applyChip(chip.value)
    busy.value = true
    await new Promise((r) => setTimeout(r, 420))
    if (relaxNote) pushAssistant({ kind: 'notice', text: relaxNote + '，我重新筛一下……' })
    nextStep()
    busy.value = false
  }

  async function send(text: string) {
    const q = text.trim()
    if (!q || busy.value) return
    pushUser(q)
    extractSlots(q)
    busy.value = true
    await new Promise((r) => setTimeout(r, 480))
    nextStep()
    busy.value = false
  }

  function reset() {
    messages.value = []
    slots.value = {}
    round.value = 0
    finished.value = false
    pushAssistant({
      kind: 'text',
      text: '我是智购 AI 导购。直接告诉我你想买什么、预算多少、给谁用——我会像导购一样问清楚几个关键点，再给你带理由的推荐。试试：「想买露营用的装备，预算一千左右」',
    })
  }

  reset()
  return { messages, slots, slotSummary, round, busy, finished, send, onChip, reset, MAX_ROUNDS }
}
