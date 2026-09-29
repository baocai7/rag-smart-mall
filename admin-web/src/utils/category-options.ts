import type { AdminCategoryResponse } from '@/api/admin-category'

/**
 * 分类下拉选项 —— 把后端返回的**扁平**分类列表整理成「父 → 其子 → 下一个父」的展示顺序。
 *
 * 为什么需要：`GET /admin/categories` 返回扁平数组，且顺序由后端查询决定。实测在只有根分类时
 * 看不出问题，一旦有真实层级（如 DB-08 目录种子：影音娱乐/办公设备/智能家居 + 各自的二级分类），
 * 下拉里会变成
 * `影音娱乐、温控传感、耳机、键盘鼠标、办公设备、支架配件…`
 * —— 子分类夹在根分类之间，读不出从属关系，也容易选错。
 *
 * 这里统一「排序 + 缩进」，供列表筛选 / 新建商品 / 商品详情 / 属性页四个下拉共用，
 * 避免各写一份、口径漂移。文案里的「（已停用）」也在这里统一，保证四处一致。
 */
export interface CategoryOption {
  category: AdminCategoryResponse
  /** 缩进层级，顶层为 `0` */
  depth: number
  /** 可直接给 `el-option` 用的文案（含缩进与停用标注） */
  label: string
}

/** 缩进单位用**全角空格**，在 `el-select` 里比半角空格更稳（不会被连续空格折叠） */
const INDENT = '　'

/**
 * 排序比较器：先 `sort`（后端字段，升序），再按名称、最后按 id —— 保证顺序完全确定，
 * 不依赖后端返回次序。
 */
function compareCategory(left: AdminCategoryResponse, right: AdminCategoryResponse): number {
  if (left.sort !== right.sort) return left.sort - right.sort
  const byName = left.name.localeCompare(right.name, 'zh-Hans-CN')
  if (byName !== 0) return byName
  return left.id.localeCompare(right.id)
}

/**
 * 组装下拉选项。
 *
 * 健壮性处理（都按「不丢数据」优先）：
 * - `parentId` 为 `null` / `undefined` / 空串 → 视为根；
 * - **父级不在列表里**（数据被裁剪或父级已被删）→ 也视为根，**不静默丢弃**该分类；
 * - 数据里若出现环（父指向后代），用 `visited` 兜底，环上的节点会作为根补到末尾，不会死循环。
 */
export function buildCategoryOptions(
  list: readonly AdminCategoryResponse[],
): CategoryOption[] {
  const byId = new Map<string, AdminCategoryResponse>()
  for (const category of list) byId.set(category.id, category)

  const childrenOf = new Map<string, AdminCategoryResponse[]>()
  const roots: AdminCategoryResponse[] = []
  for (const category of list) {
    const parentId = category.parentId ?? ''
    if (parentId && parentId !== category.id && byId.has(parentId)) {
      const siblings = childrenOf.get(parentId) ?? []
      siblings.push(category)
      childrenOf.set(parentId, siblings)
    } else {
      roots.push(category)
    }
  }

  const options: CategoryOption[] = []
  const visited = new Set<string>()

  const walk = (category: AdminCategoryResponse, depth: number): void => {
    if (visited.has(category.id)) return
    visited.add(category.id)
    options.push({
      category,
      depth,
      label: `${INDENT.repeat(depth)}${category.name}${category.enabled ? '' : '（已停用）'}`,
    })
    const children = (childrenOf.get(category.id) ?? []).slice().sort(compareCategory)
    for (const child of children) walk(child, depth + 1)
  }

  for (const root of roots.slice().sort(compareCategory)) walk(root, 0)

  // 兜底：环或异常数据导致的漏网节点，按原顺序补到末尾（宁可排在后面，也不要消失）
  for (const category of list) {
    if (!visited.has(category.id)) walk(category, 0)
  }

  return options
}

export default buildCategoryOptions
