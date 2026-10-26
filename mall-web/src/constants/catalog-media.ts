export type CategoryRailItem = {
  to: string
  label: string
  image: string
}

export const CATEGORY_RAIL: CategoryRailItem[] = [
  { to: '/category?scene=audio', label: '降噪耳机', image: '/products/headphones-silver.jpg' },
  { to: '/category?scene=audio', label: '无线耳机', image: '/products/earbuds.jpg' },
  { to: '/category?scene=office', label: '办公设备', image: '/products/keyboard.jpg' },
  { to: '/category?scene=wear', label: '智能穿戴', image: '/products/smartwatch.jpg' },
  { to: '/category?scene=audio', label: '影音娱乐', image: '/products/speaker.jpg' },
  { to: '/category?scene=home', label: '智能家居', image: '/products/lamp.jpg' },
  { to: '/category?scene=outdoor', label: '出行户外', image: '/products/backpack.jpg' },
]

export const CHANNEL_LABEL: Record<'POPULAR' | 'NEW' | 'SCENE' | 'SESSION', string> = {
  POPULAR: '热卖',
  NEW: '新品',
  SCENE: '当前场景',
  SESSION: '本次导购',
}

export const SCENE_CATEGORY: Record<string, string> = {
  audio: 'c-audio',
  office: 'c-office',
  home: 'c-home',
  wear: 'c-wear',
}

const SCENE_REAL_CATEGORY_IDS: Record<string, string[]> = {
  audio: ['88001001', '88001011', '88001012'],
  office: ['88001002', '88001021', '88001022'],
  home: ['88001003', '88001031', '88001032'],
  wear: ['88001004', '2103442629232693249'],
}

export const PRICE_RANGES = [
  { id: 'all', label: '全部' },
  { id: 'lt500', label: '¥500 以下', maxPrice: 500 },
  { id: '500-1000', label: '¥500–1000', minPrice: 500, maxPrice: 1000 },
  { id: 'gt1000', label: '¥1000 以上', minPrice: 1000 },
] as const

export type PriceRangeId = (typeof PRICE_RANGES)[number]['id']

export const SORT_OPTIONS = [
  { key: 'relevance', label: '综合' },
  { key: 'price_asc', label: '价格 ↑' },
  { key: 'price_desc', label: '价格 ↓' },
] as const

export const SEARCH_SORT_UNAVAILABLE = [
  { key: 'sales', label: '销量', title: '销量排序待接口提供，当前不会假装重排' },
] as const

export const CATEGORY_SORT_UNAVAILABLE = [
  { key: 'sales', label: '销量', title: '销量排序待接口提供，当前不会假装重排' },
  { key: 'newest', label: '新品', title: '新品排序待接口提供，当前不会假装重排' },
] as const

export function sceneForCategoryId(categoryId: string): string | undefined {
  if (!categoryId) return undefined
  for (const [scene, id] of Object.entries(SCENE_CATEGORY)) {
    if (categoryId === id || categoryId.startsWith(`${id}-`)) return scene
  }
  for (const [scene, ids] of Object.entries(SCENE_REAL_CATEGORY_IDS)) {
    if (ids.some((id) => categoryId === id || categoryId.startsWith(id))) return scene
  }
  return undefined
}

export function categoryIdFromScene(scene: string | undefined): string {
  if (!scene) return ''
  return SCENE_CATEGORY[scene] || ''
}

export function priceRangeId(minPrice?: number, maxPrice?: number): PriceRangeId | 'custom' {
  if (minPrice == null && maxPrice == null) return 'all'
  const hit = PRICE_RANGES.find(
    (range) =>
      range.id !== 'all' &&
      ('minPrice' in range ? range.minPrice : undefined) === minPrice &&
      ('maxPrice' in range ? range.maxPrice : undefined) === maxPrice,
  )
  return hit?.id ?? 'custom'
}
