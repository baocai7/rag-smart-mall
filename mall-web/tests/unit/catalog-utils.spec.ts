import { describe, expect, it } from 'vitest'
import { categoryIdFromScene, priceRangeId, sceneForCategoryId } from '@/constants/catalog-media'
import { findCategory, highlightParts, skuStockHintCopy, specChipLabel } from '@/utils/catalog'

describe('scene mapping', () => {
  it('maps header scenes to category roots', () => {
    expect(categoryIdFromScene('audio')).toBe('c-audio')
    expect(sceneForCategoryId('c-audio-headphone')).toBe('audio')
    expect(sceneForCategoryId('c-outdoor')).toBeUndefined()
  })
})

describe('priceRangeId', () => {
  it('matches chip ranges from URL numbers', () => {
    expect(priceRangeId(undefined, undefined)).toBe('all')
    expect(priceRangeId(undefined, 500)).toBe('lt500')
    expect(priceRangeId(500, 1000)).toBe('500-1000')
    expect(priceRangeId(1000, undefined)).toBe('gt1000')
    expect(priceRangeId(12, 34)).toBe('custom')
  })
})

describe('highlightParts', () => {
  it('marks query hits without using HTML', () => {
    expect(highlightParts('智听 Pro 降噪耳机', '降噪')).toEqual([
      { text: '智听 Pro ', hit: false },
      { text: '降噪', hit: true },
      { text: '耳机', hit: false },
    ])
  })
})

describe('skuStockHintCopy', () => {
  it('uses stockHint without inventing counts', () => {
    expect(skuStockHintCopy(26)).toBe('库存提示约 26 件 · 现货')
    expect(skuStockHintCopy(3)).toBe('库存提示约 3 件 · 紧张')
    expect(skuStockHintCopy(0)).toBe('暂无库存')
  })
})

describe('specChipLabel', () => {
  const axes = [
    { name: '颜色', values: ['曜石黑', '雾银'] },
    { name: '版本', values: ['标准版', '充电盒套装'] },
  ]
  const skus = [
    { specs: { 颜色: '曜石黑', 版本: '标准版' }, price: '899.00' },
    { specs: { 颜色: '雾银', 版本: '标准版' }, price: '899.00' },
    { specs: { 颜色: '曜石黑', 版本: '充电盒套装' }, price: '1099.00' },
  ]

  it('adds real SKU prices only when an axis differs', () => {
    const selected = { 颜色: '曜石黑', 版本: '标准版' }
    expect(specChipLabel(axes, skus, selected, '版本', '标准版')).toBe('标准版 · ¥899')
    expect(specChipLabel(axes, skus, selected, '版本', '充电盒套装')).toBe('充电盒套装 · ¥1,099')
    expect(specChipLabel(axes, skus, selected, '颜色', '曜石黑')).toBe('曜石黑')
  })
})

describe('findCategory', () => {
  it('returns parent and ancestors', () => {
    const tree = [
      {
        id: 'c-audio',
        code: 'AUDIO',
        name: '影音娱乐',
        level: 1,
        children: [{ id: 'c-audio-headphone', code: 'AUDIO_HEADPHONE', name: '耳机', level: 2 }],
      },
    ]
    const hit = findCategory(tree, 'c-audio-headphone')
    expect(hit?.parent?.id).toBe('c-audio')
    expect(hit?.ancestors.map((node) => node.id)).toEqual(['c-audio'])
  })
})
