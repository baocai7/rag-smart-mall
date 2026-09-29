import { beforeEach, describe, expect, it, vi } from 'vitest'

/**
 * `admin-product.ts` 里两个 **JSON 文本序列化器** 的单测。
 *
 * 这是 B 端最容易「静默出错」的地方，值得逐字符钉住：
 *
 * - 后端把 `categoryId` / `brandId` / `specs[].attributeId` 声明为 `JsonNode`，
 *   要求是 **JSON 数字**；而 ID 是 19 位雪花值，超过 `Number.MAX_SAFE_INTEGER`，
 *   用 JS number 装会丢精度、用字符串装会被后端判成非法。
 *   所以只能把 ID 作为**裸数字字面量**拼进 JSON 文本 —— 也正因此，
 *   这些请求体不是普通对象，而是字符串，断言必须打在**文本**上。
 * - 丢精度的报错极具误导性：后端会回
 *   `ERR-005 Category was not found.` 或
 *   `ERR-001 Every SKU specification must belong to the product category SKU template.`
 *   —— 看起来像"分类/模板没配"，实际是前端把 ID 写坏了。所以这里也把
 *   「JSON.stringify 会丢精度」这个事实一并断言，避免以后有人"简化"成普通对象。
 * - 「不传 = 不修改 / 传 null = 清空」的语义靠**键是否存在**表达，
 *   `0` / `false` 这类 falsy 值绝不能被当成"没传"丢掉。
 */
const mocks = vi.hoisted(() => ({
  get: vi.fn(),
  post: vi.fn(),
  put: vi.fn(),
  patch: vi.fn(),
  delete: vi.fn(),
  head: vi.fn(),
  options: vi.fn(),
  request: vi.fn(),
}))

vi.mock('@/api/apiClient', () => ({ default: mocks }))

const { default: adminProductApi } = await import('@/api/admin-product')

/** 19 位雪花 ID（真实值来自本机联调，确实超出 Number.MAX_SAFE_INTEGER） */
const SNOWFLAKE_CATEGORY = '2103442629232693249'
const SNOWFLAKE_ATTRIBUTE = '2104111871746383874'

/** 后端成功信封 */
function envelope(data: unknown = { id: '88010001' }) {
  return { code: '0', message: 'success', data, traceId: 'trace_1' }
}

/** 取第 n 次调用传出的请求体（序列化器返回的是**字符串**） */
function body(mock: typeof mocks.post, index = 0): string {
  return mock.mock.calls[index][1] as string
}

beforeEach(() => {
  vi.clearAllMocks()
  mocks.get.mockResolvedValue(envelope())
  mocks.post.mockResolvedValue(envelope())
  mocks.put.mockResolvedValue(envelope())
  mocks.patch.mockResolvedValue(envelope())
  mocks.delete.mockResolvedValue('')
})

describe('updateProduct —— PATCH /admin/products/{id}', () => {
  it('categoryId 写成裸数字字面量，19 位 ID 不丢精度', async () => {
    await adminProductApi.updateProduct('88010001', {
      brandId: null,
      categoryId: SNOWFLAKE_CATEGORY,
      version: 3,
    })

    const payload = body(mocks.patch)
    // ① 文本里出现完整的 19 位
    expect(payload).toContain(`"categoryId":${SNOWFLAKE_CATEGORY}`)

    // ② 反证：若交给 JSON.stringify（ID 被当 number）就会丢精度 —— 这就是序列化器存在的理由
    const asNumber = Number(SNOWFLAKE_CATEGORY)
    expect(Number.isSafeInteger(asNumber)).toBe(false)
    expect(JSON.stringify({ categoryId: asNumber })).not.toContain(SNOWFLAKE_CATEGORY)

    // ③ 拼出来必须仍是合法 JSON
    expect(() => JSON.parse(payload)).not.toThrow()
    expect(JSON.parse(payload).categoryId).toBe(asNumber) // 解析后是 number（精度已丢），但**文本**是对的
  })

  it('ID 不允许写成字符串（后端 JsonNode 会判非法）', async () => {
    await adminProductApi.updateProduct('88010001', {
      brandId: null,
      categoryId: SNOWFLAKE_CATEGORY,
      version: 1,
    })
    // 不能出现 "categoryId":"..." 这种带引号的写法
    expect(body(mocks.patch)).not.toContain(`"categoryId":"`)
  })

  it('categoryId 不传 → 键不存在（= 不修改）', async () => {
    await adminProductApi.updateProduct('88010001', { brandId: '88002001', version: 1 })
    const payload = body(mocks.patch)
    expect(payload).not.toContain('categoryId')
    expect(JSON.parse(payload)).not.toHaveProperty('categoryId')
  })

  it('brandId 显式 null → 写成 null（= 清空品牌）', async () => {
    await adminProductApi.updateProduct('88010001', { brandId: null, version: 2 })
    expect(body(mocks.patch)).toContain('"brandId":null')
  })

  it('brandId 必须每次都出现（绕开后端把 brand_id 读成 0 的缺陷）', async () => {
    // 只改标题时，brandId 依然要带上（调用方传 null 表示当前无品牌）
    await adminProductApi.updateProduct('88010001', { brandId: null, title: '新标题', version: 2 })
    const parsed = JSON.parse(body(mocks.patch))
    expect(Object.keys(parsed)).toContain('brandId')
  })

  it('version 是数字字面量，不是字符串', async () => {
    await adminProductApi.updateProduct('88010001', { brandId: null, version: 7 })
    const payload = body(mocks.patch)
    expect(payload).toContain('"version":7')
    expect(payload).not.toContain('"version":"7"')
  })

  it('可空文本：不传=省略键，传 null=null，传值=字符串', async () => {
    await adminProductApi.updateProduct('88010001', { brandId: null, version: 1 })
    let parsed = JSON.parse(body(mocks.patch))
    expect(parsed).not.toHaveProperty('subtitle')
    expect(parsed).not.toHaveProperty('description')
    expect(parsed).not.toHaveProperty('servicePolicy')

    vi.clearAllMocks()
    mocks.patch.mockResolvedValue(envelope())
    await adminProductApi.updateProduct('88010001', {
      brandId: null,
      subtitle: null,
      description: '',
      servicePolicy: '七天无理由',
      version: 1,
    })
    parsed = JSON.parse(body(mocks.patch))
    expect(parsed.subtitle).toBeNull() // null = 清空
    expect(parsed.description).toBe('') // 空串原样发出（后端决定是否归一）
    expect(parsed.servicePolicy).toBe('七天无理由')
  })

  it('sellingPoints 以 JSON 数组发出，空数组表示清空', async () => {
    await adminProductApi.updateProduct('88010001', {
      brandId: null,
      sellingPoints: ['主动降噪', '40 小时续航'],
      version: 1,
    })
    expect(body(mocks.patch)).toContain('"sellingPoints":["主动降噪","40 小时续航"]')

    vi.clearAllMocks()
    mocks.patch.mockResolvedValue(envelope())
    await adminProductApi.updateProduct('88010001', { brandId: null, sellingPoints: [], version: 1 })
    expect(body(mocks.patch)).toContain('"sellingPoints":[]')
  })

  it('文本里的引号 / 反斜杠 / 换行被正确转义，不会拼坏 JSON', async () => {
    await adminProductApi.updateProduct('88010001', {
      brandId: null,
      title: '他说"这是\\反斜杠"',
      description: '第一行\n第二行\t制表',
      version: 1,
    })
    const payload = body(mocks.patch)
    expect(() => JSON.parse(payload)).not.toThrow()
    const parsed = JSON.parse(payload)
    expect(parsed.title).toBe('他说"这是\\反斜杠"')
    expect(parsed.description).toBe('第一行\n第二行\t制表')
  })

  it('非法 ID 直接抛错，且**不发请求**（fail fast）', async () => {
    await expect(
      adminProductApi.updateProduct('88010001', { brandId: 'not-a-number', version: 1 }),
    ).rejects.toThrow(/非法的 ID/)
    expect(mocks.patch).not.toHaveBeenCalled()
  })

  it('ID 只允许十进制数字，'+'"1e3" / " 1" / "" 都会被拒', async () => {
    for (const bad of ['1e3', ' 1', '', '1.0', '-1', '0x10']) {
      await expect(
        adminProductApi.updateProduct('88010001', { brandId: bad, version: 1 }),
      ).rejects.toThrow(/非法的 ID/)
    }
    expect(mocks.patch).not.toHaveBeenCalled()
  })

  it('请求打到 PATCH /admin/products/{id}，且声明 JSON 头', async () => {
    await adminProductApi.updateProduct('88010001', { brandId: null, version: 1 })
    const [url, , config] = mocks.patch.mock.calls[0] as [string, unknown, { headers: Record<string, string> }]
    expect(url).toBe('/admin/products/88010001')
    expect(config.headers['Content-Type']).toBe('application/json')
    expect(typeof mocks.patch.mock.calls[0][1]).toBe('string')
  })

  it('返回信封解包后的详情（不是信封本身）', async () => {
    mocks.patch.mockResolvedValue(envelope({ id: '88010001', mysqlVersion: 4 }))
    const detail = await adminProductApi.updateProduct('88010001', { brandId: null, version: 3 })
    expect(detail).toEqual({ id: '88010001', mysqlVersion: 4 })
    expect(detail).not.toHaveProperty('code')
  })
})

describe('createProductSku —— POST /admin/products/{id}/skus', () => {
  const base = {
    skuCode: 'DEMO-BLACK',
    specs: [{ attributeId: SNOWFLAKE_ATTRIBUTE, value: '黑色' }],
    salePrice: '199.00',
    weightGrams: 120,
    productVersion: 2,
  }

  it('specs[].attributeId 写成裸数字字面量（否则后端会误报"模板没配"）', async () => {
    await adminProductApi.createProductSku('88010001', base)
    const payload = body(mocks.post)
    expect(payload).toContain(`{"attributeId":${SNOWFLAKE_ATTRIBUTE},"value":"黑色"}`)
    expect(payload).not.toContain(`"attributeId":"`)

    // 反证：交给 JSON.stringify 会丢精度
    expect(JSON.stringify([{ attributeId: Number(SNOWFLAKE_ATTRIBUTE) }])).not.toContain(
      SNOWFLAKE_ATTRIBUTE,
    )
    expect(() => JSON.parse(payload)).not.toThrow()
  })

  it('多规格按传入顺序保持，且各自 ID 独立', async () => {
    await adminProductApi.createProductSku('88010001', {
      ...base,
      specs: [
        { attributeId: '2104111871746383874', value: '黑色' },
        { attributeId: '2104111871746383875', value: 'L' },
      ],
    })
    const parsed = JSON.parse(body(mocks.post))
    expect(parsed.specs).toHaveLength(2)
    expect(body(mocks.post)).toContain('"attributeId":2104111871746383875')
  })

  it('规格值为空数组时仍写出 specs:[]（键必须存在）', async () => {
    await adminProductApi.createProductSku('88010001', { ...base, specs: [] })
    expect(body(mocks.post)).toContain('"specs":[]')
  })

  it('价格是**字符串**（后端按字符串校验小数位）', async () => {
    await adminProductApi.createProductSku('88010001', { ...base, marketPrice: '299.00' })
    const payload = body(mocks.post)
    expect(payload).toContain('"salePrice":"199.00"')
    expect(payload).toContain('"marketPrice":"299.00"')
  })

  it('barcode：不传=省略键，null=null', async () => {
    await adminProductApi.createProductSku('88010001', base)
    expect(JSON.parse(body(mocks.post))).not.toHaveProperty('barcode')

    vi.clearAllMocks()
    mocks.post.mockResolvedValue(envelope())
    await adminProductApi.createProductSku('88010001', { ...base, barcode: null })
    expect(body(mocks.post)).toContain('"barcode":null')
  })

  it('enabled=false / sort=0 / weightGrams=0 这类 falsy 值**不能**被当成"没传"丢掉', async () => {
    await adminProductApi.createProductSku('88010001', {
      ...base,
      weightGrams: 0,
      enabled: false,
      sort: 0,
    })
    const payload = body(mocks.post)
    expect(payload).toContain('"enabled":false')
    expect(payload).toContain('"sort":0')
    expect(payload).toContain('"weightGrams":0')
  })

  it('新增时不带 SKU 自身 version（不存在该字段）', async () => {
    await adminProductApi.createProductSku('88010001', base)
    const payload = body(mocks.post)
    expect(payload).not.toContain('"version"')
    expect(payload).toContain('"productVersion":2')
  })

  it('非法 attributeId 抛错且不发请求', async () => {
    await expect(
      adminProductApi.createProductSku('88010001', {
        ...base,
        specs: [{ attributeId: 'abc', value: 'x' }],
      }),
    ).rejects.toThrow(/非法的属性 ID/)
    expect(mocks.post).not.toHaveBeenCalled()
  })

  it('规格值里的引号被转义', async () => {
    await adminProductApi.createProductSku('88010001', {
      ...base,
      specs: [{ attributeId: SNOWFLAKE_ATTRIBUTE, value: '他说"这个"' }],
    })
    const payload = body(mocks.post)
    expect(() => JSON.parse(payload)).not.toThrow()
    expect(JSON.parse(payload).specs[0].value).toBe('他说"这个"')
  })

  it('请求打到 POST /admin/products/{id}/skus，JSON 头', async () => {
    await adminProductApi.createProductSku('88010001', base)
    const [url, , config] = mocks.post.mock.calls[0] as [string, unknown, { headers: Record<string, string> }]
    expect(url).toBe('/admin/products/88010001/skus')
    expect(config.headers['Content-Type']).toBe('application/json')
  })
})

describe('replaceProductSku —— PUT /admin/products/{id}/skus/{skuId}', () => {
  const payload = {
    skuCode: 'DEMO-BLACK',
    specs: [{ attributeId: SNOWFLAKE_ATTRIBUTE, value: '黑色' }],
    salePrice: '199.00',
    weightGrams: 120,
    enabled: true,
    sort: 3,
    version: 1,
    productVersion: 2,
  }

  it('两个乐观锁版本号都写出（SKU 自身 version + 商品 productVersion）', async () => {
    await adminProductApi.replaceProductSku('88010001', '88020001', payload)
    const bodyText = body(mocks.put)
    expect(bodyText).toContain('"version":1')
    expect(bodyText).toContain('"productVersion":2')
  })

  it('enabled / sort 必填（后端 @NotNull），即便是 false / 0 也要写出', async () => {
    await adminProductApi.replaceProductSku('88010001', '88020001', {
      ...payload,
      enabled: false,
      sort: 0,
    })
    const bodyText = body(mocks.put)
    expect(bodyText).toContain('"enabled":false')
    expect(bodyText).toContain('"sort":0')
  })

  it('「启用/停用」复用本接口时，除 enabled 外的字段要原样带上', async () => {
    // 这正是面板里「停用」按钮的实现方式（没有独立的启停接口）
    await adminProductApi.replaceProductSku('88010001', '88020001', {
      ...payload,
      enabled: false,
    })
    const parsed = JSON.parse(body(mocks.put))
    expect(parsed).toMatchObject({
      skuCode: 'DEMO-BLACK',
      salePrice: '199.00',
      weightGrams: 120,
      enabled: false,
    })
    expect(parsed.specs).toHaveLength(1)
  })

  it('请求打到 PUT /admin/products/{id}/skus/{skuId}', async () => {
    await adminProductApi.replaceProductSku('88010001', '88020001', payload)
    expect(mocks.put.mock.calls[0][0]).toBe('/admin/products/88010001/skus/88020001')
  })
})

describe('删除类接口的 URL 与查询参数（契约细节：SKU 两个版本号、媒体只有一个）', () => {
  it('删除 SKU：?version=&productVersion= 两个参数都必填', async () => {
    await adminProductApi.deleteProductSku('88010001', '88020001', 4, 9)
    expect(mocks.delete.mock.calls[0][0]).toBe(
      '/admin/products/88010001/skus/88020001?version=4&productVersion=9',
    )
  })

  it('删除媒体：只带 productVersion（媒体项自身没有版本号）', async () => {
    await adminProductApi.deleteProductMedia('88010001', '88030001', 9)
    expect(mocks.delete.mock.calls[0][0]).toBe(
      '/admin/products/88010001/media/88030001?productVersion=9',
    )
  })

  it('两个删除都是 204 无响应体，不应因空响应体报错', async () => {
    mocks.delete.mockResolvedValue('')
    await expect(
      adminProductApi.deleteProductSku('88010001', '88020001', 1, 2),
    ).resolves.toBeUndefined()
    await expect(
      adminProductApi.deleteProductMedia('88010001', '88030001', 2),
    ).resolves.toBeUndefined()
  })
})

describe('状态流转与媒体关联', () => {
  it('状态流转传的是普通对象（不是序列化字符串）', async () => {
    mocks.patch.mockResolvedValue(envelope({ product: { id: '1' }, outboxEventId: 'evt_1' }))
    await adminProductApi.changeProductStatus('88010001', { status: 'ON_SALE', version: 5 })
    const [url, data] = mocks.patch.mock.calls[0]
    expect(url).toBe('/admin/products/88010001/status')
    expect(data).toEqual({ status: 'ON_SALE', version: 5 })
    expect(typeof data).toBe('object') // 与 updateProduct 不同，这里不需要裸数字技巧
  })

  it('新增媒体关联走 POST，fileId 是字符串', async () => {
    await adminProductApi.createProductMedia('88010001', {
      fileId: '88030001',
      mediaType: 'IMAGE',
      main: true,
      sort: 0,
      altText: '主图',
      productVersion: 3,
    })
    const [url, data] = mocks.post.mock.calls[0]
    expect(url).toBe('/admin/products/88010001/media')
    expect(data).toEqual({
      fileId: '88030001',
      mediaType: 'IMAGE',
      main: true,
      sort: 0,
      altText: '主图',
      productVersion: 3,
    })
  })

  it('替换媒体走 PUT，路径带 fileId（文件本身不可更换）', async () => {
    await adminProductApi.replaceProductMedia('88010001', '88030001', {
      mediaType: 'IMAGE',
      main: false,
      sort: 7,
      altText: '改过的替代文字',
      productVersion: 4,
    })
    expect(mocks.put.mock.calls[0][0]).toBe('/admin/products/88010001/media/88030001')
  })
})
