import { beforeEach, describe, expect, it, vi } from 'vitest'

/**
 * `admin-file.ts`（媒体上传）的单测。
 *
 * 这里钉住一个**只在运行时才会暴露、且报错完全指错方向**的坑：
 * `apiClient` 创建时带了默认头 `Content-Type: application/json`，
 * 而 axios 1.x 的 `transformRequest` 只要发现「Content-Type 含 application/json」
 * **且** data 是 FormData，就会把 FormData 序列化成 JSON 字符串；
 * 于是发出去的不是 multipart，Spring 侧直接解析失败 —— 而前端的表现
 * 只是"上传失败"，完全看不出是请求体被改了。
 *
 * 所以本文件的核心是：**断言上传时 FormData 原样透传、且没有被手工拼 boundary**。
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

const { default: adminFileApi, PRODUCT_MEDIA_UPLOAD } = await import('@/api/admin-file')

function pngFile(): File {
  // jsdom 提供 File / FormData / Blob
  return new File([new Uint8Array([0x89, 0x50, 0x4e, 0x47])], 'e2e.png', {
    type: 'image/png',
  })
}

beforeEach(() => {
  vi.clearAllMocks()
  mocks.post.mockResolvedValue({
    code: '0',
    message: 'success',
    data: {
      fileId: '88030001',
      originalName: 'e2e.png',
      contentType: 'image/png',
      sizeBytes: 4,
      sha256: 'abc',
      status: 'ACTIVE',
    },
  })
})

describe('uploadProductMedia', () => {
  it('打到 POST /admin/files/product-media', async () => {
    await adminFileApi.uploadProductMedia(pngFile())
    expect(mocks.post.mock.calls[0][0]).toBe('/admin/files/product-media')
  })

  it('请求体是真的 FormData，字段名为 file（不是普通对象、也不是 JSON 文本）', async () => {
    const file = pngFile()
    await adminFileApi.uploadProductMedia(file)

    const sent = mocks.post.mock.calls[0][1]
    expect(sent).toBeInstanceOf(FormData)
    expect(typeof sent).not.toBe('string')
    expect((sent as FormData).get('file')).toBe(file)
  })

  it('显式声明 multipart/form-data（使 axios 的 JSON 分支不成立）', async () => {
    await adminFileApi.uploadProductMedia(pngFile())
    const config = mocks.post.mock.calls[0][2] as { headers: Record<string, string> }
    expect(config.headers['Content-Type']).toBe('multipart/form-data')
    // 后端字段名与 axios 默认头都不得串味
    expect(config.headers['Content-Type']).not.toContain('application/json')
  })

  it('⚠️ 不能手工拼 boundary —— 交给浏览器自动补，否则边界与请求体不一致', async () => {
    await adminFileApi.uploadProductMedia(pngFile())
    const config = mocks.post.mock.calls[0][2] as { headers: Record<string, string> }
    expect(config.headers['Content-Type']).not.toContain('boundary')
  })

  it('transformRequest 是**透传**：传入 FormData 必须原样返回同一个引用', async () => {
    await adminFileApi.uploadProductMedia(pngFile())
    const config = mocks.post.mock.calls[0][2] as {
      transformRequest: Array<(data: unknown) => unknown>
    }
    expect(Array.isArray(config.transformRequest)).toBe(true)

    const formData = mocks.post.mock.calls[0][1]
    const transformed = config.transformRequest[0](formData)
    // 同一个引用 = 没被 JSON.stringify 过
    expect(transformed).toBe(formData)
    expect(typeof transformed).not.toBe('string')
  })

  it('上传超时放宽到 60 秒（与普通请求的 30 秒不同）', async () => {
    await adminFileApi.uploadProductMedia(pngFile())
    const config = mocks.post.mock.calls[0][2] as { timeout: number }
    expect(config.timeout).toBe(60000)
  })

  it('返回信封解包后的上传结果（status 为 ACTIVE 才可被商品关联）', async () => {
    const result = await adminFileApi.uploadProductMedia(pngFile())
    expect(result).toMatchObject({ fileId: '88030001', status: 'ACTIVE', contentType: 'image/png' })
    expect(result).not.toHaveProperty('code')
  })
})

describe('PRODUCT_MEDIA_UPLOAD —— 与后端 ProductMediaUploadService 对齐的前置限制', () => {
  it('单文件上限 10 MiB', () => {
    expect(PRODUCT_MEDIA_UPLOAD.maxBytes).toBe(10 * 1024 * 1024)
  })

  it('扩展名白名单与后端一致', () => {
    expect([...PRODUCT_MEDIA_UPLOAD.extensions]).toEqual([
      '.png',
      '.jpg',
      '.jpeg',
      '.webp',
      '.mp4',
      '.pdf',
    ])
  })

  it('accept 字符串逐项覆盖白名单（供 input/el-upload 使用）', () => {
    for (const ext of PRODUCT_MEDIA_UPLOAD.extensions) {
      expect(PRODUCT_MEDIA_UPLOAD.accept).toContain(ext)
    }
  })
})
