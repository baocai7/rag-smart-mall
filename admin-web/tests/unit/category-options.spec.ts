import { describe, expect, it } from 'vitest'
import { buildCategoryOptions } from '@/utils/category-options'
import type { AdminCategoryResponse } from '@/api/admin-category'

/**
 * `buildCategoryOptions` 的单测。
 *
 * 为什么值得测：这个函数在**四处分类下拉**（列表筛选 / 新建商品 / 商品详情 / 属性页）
 * 共用，它一旦出错，表现是「下拉里顺序怪怪的」或「某个分类不见了」——
 * 两种都不会报错、都会被当成"后端数据问题"去查，排查成本极高。
 * 而且它有一堆防御分支（父级缺失 / 自引用 / 环 / 顺序不确定），必须逐个钉住。
 */
function cat(
  partial: Partial<AdminCategoryResponse> & { id: string; name: string },
): AdminCategoryResponse {
  return {
    parentId: null,
    code: partial.id,
    level: 1,
    sort: 0,
    enabled: true,
    productCount: 0,
    version: 0,
    ...partial,
  }
}

/** 全角空格 U+3000 —— 缩进单位（半角空格会被 el-select 折叠） */
const INDENT = '\u3000'

describe('buildCategoryOptions', () => {
  it('空列表 → 空选项', () => {
    expect(buildCategoryOptions([])).toEqual([])
  })

  it('只有根分类时，depth 全为 0 且标签不带缩进', () => {
    // 显式给 sort，使本用例只考察「层级与缩进」，不掺入同名次时的拼音排序
    const options = buildCategoryOptions([
      cat({ id: '1', name: '智能穿戴', sort: 1 }),
      cat({ id: '2', name: '数码配件', sort: 2 }),
    ])
    expect(options.map((o) => o.depth)).toEqual([0, 0])
    expect(options.map((o) => o.label)).toEqual(['智能穿戴', '数码配件'])
  })

  it('父子：父在前、子紧随其后，子 depth=1 且带一个全角空格缩进', () => {
    const options = buildCategoryOptions([
      cat({ id: '10', name: '影音娱乐' }),
      cat({ id: '11', name: '耳机', parentId: '10', level: 2 }),
    ])
    expect(options.map((o) => o.category.name)).toEqual(['影音娱乐', '耳机'])
    expect(options.map((o) => o.depth)).toEqual([0, 1])
    expect(options[1].label).toBe(`${INDENT}耳机`)
    // 明确钉住缩进字符是 U+3000，不是普通空格
    expect(options[1].label.charCodeAt(0)).toBe(0x3000)
  })

  it('三层：depth 逐层 +1，缩进按 depth 重复', () => {
    const options = buildCategoryOptions([
      cat({ id: '1', name: 'A' }),
      cat({ id: '2', name: 'B', parentId: '1', level: 2 }),
      cat({ id: '3', name: 'C', parentId: '2', level: 3 }),
    ])
    expect(options.map((o) => o.depth)).toEqual([0, 1, 2])
    expect(options[2].label).toBe(`${INDENT}${INDENT}C`)
  })

  it('多个父各自带子：输出为「父 → 其子 → 下一个父」，而不是把子堆在最后', () => {
    const options = buildCategoryOptions([
      cat({ id: '1', name: '甲' }),
      cat({ id: '2', name: '乙' }),
      cat({ id: '11', name: '甲-1', parentId: '1', level: 2 }),
      cat({ id: '21', name: '乙-1', parentId: '2', level: 2 }),
    ])
    expect(options.map((o) => o.category.name)).toEqual(['甲', '甲-1', '乙', '乙-1'])
  })

  it('同级按 sort 升序，与输入顺序无关', () => {
    const input = [
      cat({ id: '1', name: '晚', sort: 30 }),
      cat({ id: '2', name: '早', sort: 10 }),
      cat({ id: '3', name: '中', sort: 20 }),
    ]
    const forward = buildCategoryOptions(input)
    const reversed = buildCategoryOptions([...input].reverse())
    expect(forward.map((o) => o.category.name)).toEqual(['早', '中', '晚'])
    // 输入反转后输出必须完全一致（顺序完全由数据决定，不依赖后端返回次序）
    expect(reversed).toEqual(forward)
  })

  it('sort 相同时按名称排（中文按拼音），再相同按 id —— 结果确定', () => {
    const options = buildCategoryOptions([
      cat({ id: '1', name: '键盘', sort: 0 }),
      cat({ id: '2', name: '耳机', sort: 0 }),
      cat({ id: '3', name: '音箱', sort: 0 }),
    ])
    // 拼音序：er(耳) < jian(键) < yin(音)
    expect(options.map((o) => o.category.name)).toEqual(['耳机', '键盘', '音箱'])

    const sameName = buildCategoryOptions([
      cat({ id: '20', name: '同名', sort: 0 }),
      cat({ id: '19', name: '同名', sort: 0 }),
    ])
    expect(sameName.map((o) => o.category.id)).toEqual(['19', '20'])
  })

  it('子分类之间也按同样规则排序', () => {
    const options = buildCategoryOptions([
      cat({ id: '1', name: '影音' }),
      cat({ id: '12', name: '音箱', parentId: '1', sort: 5, level: 2 }),
      cat({ id: '11', name: '耳机', parentId: '1', sort: 2, level: 2 }),
    ])
    expect(options.map((o) => o.category.name)).toEqual(['影音', '耳机', '音箱'])
  })

  it('停用的分类在标签后加「（已停用）」，启用的不加', () => {
    // 用显式 sort 隔离排序影响（否则同级会先按拼音重排）。
    // 注意输出顺序是 DFS：子分类**紧跟其父**，而不是排在所有根分类之后。
    const options = buildCategoryOptions([
      cat({ id: '1', name: '正常', enabled: true, sort: 1 }),
      cat({ id: '3', name: '停用的子类', parentId: '1', enabled: false, level: 2 }),
      cat({ id: '2', name: '停用中', enabled: false, sort: 2 }),
    ])
    expect(options.map((o) => o.label)).toEqual([
      '正常',
      `${INDENT}停用的子类（已停用）`,
      '停用中（已停用）',
    ])
  })

  it('父级不在列表里 → 当作根处理，**不静默丢弃**', () => {
    const options = buildCategoryOptions([
      cat({ id: '11', name: '孤儿', parentId: '999', level: 2 }),
    ])
    expect(options).toHaveLength(1)
    expect(options[0].depth).toBe(0)
    expect(options[0].label).toBe('孤儿')
  })

  it('parentId 为空串 / null / undefined 都视作根', () => {
    const options = buildCategoryOptions([
      cat({ id: '1', name: '空串', parentId: '' }),
      cat({ id: '2', name: 'null 值', parentId: null }),
      cat({ id: '3', name: 'undefined 值', parentId: undefined }),
    ])
    expect(options.map((o) => o.depth)).toEqual([0, 0, 0])
  })

  it('parentId 指向自己 → 视作根，不死循环', () => {
    const options = buildCategoryOptions([cat({ id: '1', name: '自引用', parentId: '1' })])
    expect(options.map((o) => o.category.name)).toEqual(['自引用'])
    expect(options[0].depth).toBe(0)
  })

  it('数据成环（A→B→A）→ 不死循环，两个节点都出现且各出现一次', () => {
    const options = buildCategoryOptions([
      cat({ id: 'A', name: '甲', parentId: 'B', level: 2 }),
      cat({ id: 'B', name: '乙', parentId: 'A', level: 2 }),
    ])
    expect(options).toHaveLength(2)
    expect(options.map((o) => o.category.id).sort()).toEqual(['A', 'B'])
    expect(new Set(options.map((o) => o.category.id)).size).toBe(2)
  })

  it('不丢数据：任意输入下，每个分类恰好出现一次', () => {
    const input = [
      cat({ id: '1', name: '根A' }),
      cat({ id: '2', name: '根B', enabled: false }),
      cat({ id: '11', name: 'A-1', parentId: '1', level: 2 }),
      cat({ id: '111', name: 'A-1-1', parentId: '11', level: 3 }),
      cat({ id: '21', name: 'B-1', parentId: '2', level: 2 }),
      cat({ id: '9', name: '孤儿', parentId: '404' }),
    ]
    const options = buildCategoryOptions(input)
    expect(options).toHaveLength(input.length)
    expect(options.map((o) => o.category.id).sort()).toEqual(
      input.map((c) => c.id).sort(),
    )
  })

  it('返回的 option 保留原始分类对象（供 value 绑定 id、disabled 判断 enabled）', () => {
    const original = cat({ id: '88001001', name: '智能穿戴', enabled: false })
    const [option] = buildCategoryOptions([original])
    expect(option.category).toBe(original)
    expect(option.category.id).toBe('88001001')
    expect(option.category.enabled).toBe(false)
  })
})
