/**
 * 商品目录、推荐场景、价格筛选及排序选项常量与辅助映射方法
 */

/** 首页与类目栏快捷分类入口项定义 */
export type CategoryRailItem = {
  /** 跳转路由路径（含场景查询参数） */
  to: string
  /** 分类展示名称 */
  label: string
  /** 分类配图静态资源路径 */
  image: string
}

/** 首页/导购场景快捷分类导航条目列表 */
export const CATEGORY_RAIL: CategoryRailItem[] = [
  { to: '/category?scene=audio', label: '降噪耳机', image: '/products/headphones-silver.jpg' },
  { to: '/category?scene=audio', label: '无线耳机', image: '/products/earbuds.jpg' },
  { to: '/category?scene=office', label: '办公设备', image: '/products/keyboard.jpg' },
  { to: '/category?scene=wear', label: '智能穿戴', image: '/products/smartwatch.jpg' },
  { to: '/category?scene=audio', label: '影音娱乐', image: '/products/speaker.jpg' },
  { to: '/category?scene=home', label: '智能家居', image: '/products/lamp.jpg' },
  { to: '/category?scene=outdoor', label: '出行户外', image: '/products/backpack.jpg' },
]

/** 推荐频道编码对应的中文显示标签映射 */
export const CHANNEL_LABEL: Record<'POPULAR' | 'NEW' | 'SCENE' | 'SESSION', string> = {
  POPULAR: '热卖',
  NEW: '新品',
  SCENE: '当前场景',
  SESSION: '本次导购',
}

/** 场景标识到前端虚拟分类 ID 的映射表 */
export const SCENE_CATEGORY: Record<string, string> = {
  audio: 'c-audio',
  office: 'c-office',
  home: 'c-home',
  wear: 'c-wear',
}

/** 场景标识到后端真实数据库分类 ID 集合的映射表 */
const SCENE_REAL_CATEGORY_IDS: Record<string, string[]> = {
  audio: ['88001001', '88001011', '88001012'],
  office: ['88001002', '88001021', '88001022'],
  home: ['88001003', '88001031', '88001032'],
  wear: ['88001004', '2103442629232693249'],
}

/** 商品列表预设价格区间筛选选项 */
export const PRICE_RANGES = [
  { id: 'all', label: '全部' },
  { id: 'lt500', label: '¥500 以下', maxPrice: 500 },
  { id: '500-1000', label: '¥500–1000', minPrice: 500, maxPrice: 1000 },
  { id: 'gt1000', label: '¥1000 以上', minPrice: 1000 },
] as const

/** 预设价格区间 ID 联合类型 */
export type PriceRangeId = (typeof PRICE_RANGES)[number]['id']

/** 商品列表与搜索页支持的排序选项 */
export const SORT_OPTIONS = [
  { key: 'relevance', label: '综合' },
  { key: 'price_asc', label: '价格 ↑' },
  { key: 'price_desc', label: '价格 ↓' },
] as const

/** 搜索页暂未开放但需占位提示的排序项 */
export const SEARCH_SORT_UNAVAILABLE = [
  { key: 'sales', label: '销量', title: '销量排序待接口提供，当前不会假装重排' },
] as const

/** 分类页暂未开放但需占位提示的排序项 */
export const CATEGORY_SORT_UNAVAILABLE = [
  { key: 'sales', label: '销量', title: '销量排序待接口提供，当前不会假装重排' },
  { key: 'newest', label: '新品', title: '新品排序待接口提供，当前不会假装重排' },
] as const

/**
 * 根据分类 ID 反查所属场景标识
 * 同时兼容前端虚拟分类 ID（如 `c-audio`）以及后端真实数字分类 ID 及其子前缀
 * @param categoryId 分类 ID
 * @returns 匹配到的场景 key（如 `'audio'`），未匹配则返回 `undefined`
 */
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

/**
 * 根据场景标识获取对应的默认前端分类 ID
 * @param scene 场景标识（如 `'audio'`、`'office'`）
 * @returns 对应的分类 ID，不存在则返回空字符串
 */
export function categoryIdFromScene(scene: string | undefined): string {
  if (!scene) return ''
  return SCENE_CATEGORY[scene] || ''
}

/**
 * 根据最小价格与最大价格匹配预设价格区间 ID
 * @param minPrice 最低价格（可选）
 * @param maxPrice 最高价格（可选）
 * @returns 命中的预设价格区间 ID；若均未传入则返回 `'all'`，未命中预设区间则返回 `'custom'`
 */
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
