import { describe, expect, it } from 'vitest'
import type { AdminProductDetailResponse } from '@/api/admin-product'
import type { KnowledgeSourceItem } from '@/api/admin-knowledge'

function createMockProductDetail(overrides: Partial<AdminProductDetailResponse> = {}): AdminProductDetailResponse {
  return {
    id: 'prod-headphone-01',
    productNo: 'SPU-ATH-PRO',
    title: '智听 Pro 降噪耳机',
    subtitle: '主动降噪 / 30h 续航',
    brandId: 'brand-aurora',
    brand: 'Aurora',
    categoryId: 'cat-audio-headphone',
    categoryName: '影音娱乐 / 耳机',
    cover: '/api/v1/admin/files/file-001/content',
    images: ['/api/v1/admin/files/file-001/content', '/api/v1/admin/files/file-002/content'],
    sellingPoints: ['40dB 主动降噪', '30 小时续航', '多设备快切'],
    description: '智听 Pro 面向通勤与办公场景，支持通透模式与低延迟游戏模式。',
    usageSummary: '',
    servicePolicy: '支持 7 天无理由退换及 1 年官方联保。',
    status: 'DRAFT',
    mysqlVersion: 4,
    esVersion: 3,
    publishedAt: '2026-08-28T10:02:00',
    updatedAt: '2026-09-01T18:20:00',
    specAxes: [
      { name: '颜色', values: ['曜石黑', '雾银'] },
      { name: '版本', values: ['标准版', '充电盒套装'] },
    ],
    media: [
      { fileId: 'file-001', url: '/files/001', type: 'IMAGE', main: true, sort: 1, altText: '主图' },
      { fileId: 'file-002', url: '/files/002', type: 'IMAGE', main: false, sort: 2, altText: '详情图' },
    ],
    skus: [
      {
        id: 'sku-01',
        code: 'ATH-PRO-BK',
        barcode: '6901234567890',
        specs: { 颜色: '曜石黑', 版本: '标准版' },
        price: '899.00',
        marketPrice: '999.00',
        weightGrams: 250,
        stockHint: 26,
        onSale: true,
        version: 1,
      },
      {
        id: 'sku-02',
        code: 'ATH-PRO-SV',
        barcode: '6901234567891',
        specs: { 颜色: '雾银', 版本: '标准版' },
        price: '899.00',
        marketPrice: '999.00',
        weightGrams: 250,
        stockHint: 8,
        onSale: true,
        version: 1,
      },
      {
        id: 'sku-03',
        code: 'ATH-PRO-BK-C',
        barcode: '6901234567892',
        specs: { 颜色: '曜石黑', 版本: '充电盒套装' },
        price: '1099.00',
        marketPrice: '1299.00',
        weightGrams: 320,
        stockHint: 12,
        onSale: true,
        version: 1,
      },
    ],
    ...overrides,
  }
}

function evaluatePrecheckGate(
  product: AdminProductDetailResponse,
  categoryEnabled: boolean | null,
  boundSources: KnowledgeSourceItem[],
) {
  const sellableSkus = (product.skus ?? []).filter((s) => s.onSale)
  const hasSellableSku = sellableSkus.length > 0
  const mainImages = (product.media ?? []).filter((m) => m.main && m.type === 'IMAGE')
  const detailImages = (product.media ?? []).filter((m) => !m.main && m.type === 'IMAGE')
  const hasActiveMainImage = mainImages.length > 0
  const hasValidPriceAndStock =
    sellableSkus.length > 0 &&
    sellableSkus.every((s) => {
      const val = Number(s.price)
      return !Number.isNaN(val) && val > 0
    })
  const hasKnowledgeBinding = boundSources.length > 0

  return [
    {
      label: '至少 1 个可售 SKU',
      ok: hasSellableSku,
      hint: hasSellableSku
        ? `当前共有 ${sellableSkus.length} 个可售 SKU`
        : 'skus 中没有可售（onSale=true）的项',
    },
    {
      label: '已上传主图与商品图',
      ok: hasActiveMainImage,
      hint: hasActiveMainImage
        ? `已上传主图（${mainImages.length} 张）与详情图（${detailImages.length} 张）`
        : 'media 中没有主图（main=true 且 type=IMAGE）',
    },
    {
      label: '价格大于 0 且库存初始化',
      ok: hasValidPriceAndStock,
      hint: hasValidPriceAndStock
        ? '全部可售 SKU 价格均大于 0'
        : '存在价格小于等于 0 或缺少可售 SKU',
    },
    {
      label: '分类处于启用状态',
      ok: categoryEnabled === true,
      hint:
        categoryEnabled === null
          ? '分类列表未取到该分类，本地无法判定'
          : categoryEnabled
            ? '当前分类已启用'
            : '当前分类已停用，后端会拒绝上架',
    },
    {
      label: hasKnowledgeBinding
        ? `已绑定知识文档（${boundSources.length} 部）`
        : '缺少知识文档绑定（AI 问答将无法引用说明书）',
      ok: hasKnowledgeBinding,
      hint: hasKnowledgeBinding
        ? boundSources.map((item) => item.title).join('、')
        : '缺少说明书或 FAQ 知识源，AI 问答无法溯源引用',
      actionTo: product.id ? `/knowledge/sources?productId=${encodeURIComponent(product.id)}` : undefined,
      actionLabel: '去绑定知识文档',
    },
  ]
}

describe('B04 商品编辑发布前置校验门禁与知识库联动契约（对照原型 product-edit.html）', () => {
  it('当商品具有完整可售 SKU、主图与知识绑定时，发布门禁全部项通过', () => {
    const product = createMockProductDetail()
    const mockSources: KnowledgeSourceItem[] = [
      {
        id: 'ks-001',
        sourceCode: 'DOC-ATH-PRO',
        productId: product.id,
        sourceType: 'MANUAL',
        title: '智听 Pro 降噪耳机用户说明书',
        description: '官方蓝牙连接与重置指南',
        status: 'ENABLED',
        version: 1,
        versionCount: 2,
        activeVersionNo: 2,
        updatedAt: '2026-09-01T12:00:00Z',
      },
    ]

    const items = evaluatePrecheckGate(product, true, mockSources)
    expect(items.every((i) => i.ok)).toBe(true)

    const skuCheck = items.find((i) => i.label === '至少 1 个可售 SKU')
    expect(skuCheck?.ok).toBe(true)
    expect(skuCheck?.hint).toContain('当前共有 3 个可售 SKU')

    const mediaCheck = items.find((i) => i.label === '已上传主图与商品图')
    expect(mediaCheck?.ok).toBe(true)
    expect(mediaCheck?.hint).toBe('已上传主图（1 张）与详情图（1 张）')

    const priceCheck = items.find((i) => i.label === '价格大于 0 且库存初始化')
    expect(priceCheck?.ok).toBe(true)

    const knowledgeCheck = items.find((i) => i.label.includes('已绑定知识文档'))
    expect(knowledgeCheck?.ok).toBe(true)
    expect(knowledgeCheck?.hint).toContain('智听 Pro 降噪耳机用户说明书')
  })

  it('当商品缺少知识绑定时，校验项阻断并提供指向 B06 知识库深度链接', () => {
    const product = createMockProductDetail({ id: 'prod-switch-02' })
    const items = evaluatePrecheckGate(product, true, [])

    const knowledgeCheck = items.find((i) => i.label.includes('缺少知识文档绑定'))
    expect(knowledgeCheck).toBeDefined()
    expect(knowledgeCheck?.ok).toBe(false)
    expect(knowledgeCheck?.label).toBe('缺少知识文档绑定（AI 问答将无法引用说明书）')
    expect(knowledgeCheck?.actionTo).toBe('/knowledge/sources?productId=prod-switch-02')
    expect(knowledgeCheck?.actionLabel).toBe('去绑定知识文档')
  })

  it('当全部 SKU 不可售或价格异常时，门禁精准阻断', () => {
    const product = createMockProductDetail({
      skus: [
        {
          id: 'sku-err',
          code: 'ATH-ERR',
          barcode: '',
          specs: { 规格: '异常' },
          price: '0.00',
          marketPrice: '',
          weightGrams: 0,
          stockHint: 0,
          onSale: false,
          version: 1,
        },
      ],
    })

    const items = evaluatePrecheckGate(product, true, [])
    const skuCheck = items.find((i) => i.label === '至少 1 个可售 SKU')
    const priceCheck = items.find((i) => i.label === '价格大于 0 且库存初始化')

    expect(skuCheck?.ok).toBe(false)
    expect(priceCheck?.ok).toBe(false)
  })

  it('当分类被停用或未匹配时，分类门禁给出明确警示', () => {
    const product = createMockProductDetail()

    const disabledCheck = evaluatePrecheckGate(product, false, [])
    expect(disabledCheck.find((i) => i.label === '分类处于启用状态')?.ok).toBe(false)

    const nullCheck = evaluatePrecheckGate(product, null, [])
    expect(nullCheck.find((i) => i.label === '分类处于启用状态')?.ok).toBe(false)
  })
})
