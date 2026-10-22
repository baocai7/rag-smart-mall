/**
 * FAQ 管理领域模型与展示工具（对照 mall-ui-prototype/admin/faq.html B16）。
 */

export interface FaqDisplayItem {
  id: string
  faqCode: string
  title: string
  answerSnippet?: string
  productTitle: string
  versionLabel: string
  status: 'ACTIVE' | 'SUBMITTED' | 'DRAFT' | 'DISABLED' | 'ARCHIVED'
  hits7DaysText: string
  activeVersionNo?: number
  latestVersionNo?: number
  version: number
}

export const DEMO_FAQ_ITEMS: FaqDisplayItem[] = [
  {
    id: 'faq-01',
    faqCode: 'FAQ-ZTPRO-CONN',
    title: '智听 Pro 如何连接两台设备？',
    answerSnippet: '长按电源键 2 秒进入配对…（v2 更新多设备快切说明）',
    productTitle: '智听 Pro',
    versionLabel: 'v2',
    status: 'ACTIVE',
    hits7DaysText: '128',
    activeVersionNo: 2,
    latestVersionNo: 2,
    version: 2,
  },
  {
    id: 'faq-02',
    faqCode: 'FAQ-RETURN-7D',
    title: '支持 7 天无理由退货吗？',
    answerSnippet: '支持（激活后除外），v3 补充了运费规则…',
    productTitle: '全店通用',
    versionLabel: 'v3 草稿',
    status: 'SUBMITTED',
    hits7DaysText: '—',
    activeVersionNo: 2,
    latestVersionNo: 3,
    version: 3,
  },
  {
    id: 'faq-03',
    faqCode: 'FAQ-LAMP-OIL',
    title: '香薰灯可以用其他精油吗？',
    answerSnippet: '可以使用水溶性精油，使用前请彻底清洗雾化片…',
    productTitle: '智能香薰灯',
    versionLabel: 'v1',
    status: 'ACTIVE',
    hits7DaysText: '45',
    activeVersionNo: 1,
    latestVersionNo: 1,
    version: 1,
  },
  {
    id: 'faq-04',
    faqCode: 'FAQ-K87-MODE',
    title: 'K87 键盘如何切换三模？',
    answerSnippet: '拨动底部三段式开关至 2.4G / BT / USB 档位…',
    productTitle: 'K87 键盘',
    versionLabel: 'v1',
    status: 'DISABLED',
    hits7DaysText: '历史 210',
    activeVersionNo: 1,
    latestVersionNo: 1,
    version: 1,
  },
]

export function formatFaqStatusTag(status: string): { label: string; tagClass: string } {
  const s = (status || '').toUpperCase()
  switch (s) {
    case 'ACTIVE':
      return { label: '已发布', tagClass: 'tag--green' }
    case 'SUBMITTED':
      return { label: '待审核', tagClass: 'tag--amber' }
    case 'DRAFT':
      return { label: '草稿', tagClass: 'tag--amber' }
    case 'DISABLED':
      return { label: '已停用', tagClass: 'tag--gray' }
    case 'ARCHIVED':
      return { label: '已归档', tagClass: 'tag--gray' }
    default:
      return { label: status || '—', tagClass: 'tag--blue' }
  }
}

export function formatFaqVersionDisplay(item: {
  activeVersionNo?: number | null
  latestVersionNo?: number | null
  latestVersionStatus?: string | null
}): string {
  if (item.activeVersionNo) {
    return `v${item.activeVersionNo}`
  }
  if (item.latestVersionNo) {
    return `v${item.latestVersionNo} 草稿`
  }
  return '—'
}

export function resolveFaqProductTitle(productId?: string | null): string {
  if (!productId) return '全店通用'
  const map: Record<string, string> = {
    'prod-001': '智听 Pro',
    'prod-002': '智能香薰灯',
    'prod-003': 'K87 键盘',
    '1': '智听 Pro',
    '2': '智能香薰灯',
    '3': 'K87 键盘',
  }
  return map[productId] || `商品 #${productId}`
}
