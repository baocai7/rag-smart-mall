import { describe, expect, it } from 'vitest'
import { ADMIN_FILE_ENDPOINTS, ADMIN_PRODUCT_ENDPOINTS } from '@/api/endpoints'

/**
 * 路径构造的单测。
 *
 * 这些字符串是前后端之间最容易「差一个字符就 404」的地方：
 * 比如删 SKU 少一个 `productVersion` 会得到 `ERR-001`，
 * 而「删媒体只带 productVersion」这种不对称正是我从后端源码里读出来的契约，
 * 一旦有人"顺手统一"成两个参数就会静默失败。所以逐条钉住。
 */
describe('ADMIN_PRODUCT_ENDPOINTS 路径构造', () => {
  describe('list —— 只在有值时才拼参数', () => {
    it('无参数时不带问号', () => {
      expect(ADMIN_PRODUCT_ENDPOINTS.list()).toBe('/admin/products')
      expect(ADMIN_PRODUCT_ENDPOINTS.list({})).toBe('/admin/products')
    })

    it('按 q / categoryId / status / page / size 顺序拼接', () => {
      expect(
        ADMIN_PRODUCT_ENDPOINTS.list({
          q: 'x',
          categoryId: '88001001',
          status: 'ON_SALE',
          page: 2,
          size: 50,
        }),
      ).toBe('/admin/products?q=x&categoryId=88001001&status=ON_SALE&page=2&size=50')
    })

    it('空字符串的关键词不拼进参数（避免 q= 触发后端全表扫描式查询语义）', () => {
      expect(ADMIN_PRODUCT_ENDPOINTS.list({ q: '' })).toBe('/admin/products')
    })

    it('page / size 用 `!= null` 判断：0 也会被拼出来（与后端语义一致）', () => {
      expect(ADMIN_PRODUCT_ENDPOINTS.list({ page: 0 })).toBe('/admin/products?page=0')
    })

    it('中文关键词被 URL 编码', () => {
      expect(ADMIN_PRODUCT_ENDPOINTS.list({ q: '耳机' })).toBe(
        '/admin/products?q=%E8%80%B3%E6%9C%BA',
      )
    })

    it('空格按表单规则编码为 +', () => {
      expect(ADMIN_PRODUCT_ENDPOINTS.list({ q: 'a b' })).toBe('/admin/products?q=a+b')
    })
  })

  describe('单商品路径', () => {
    it('detail / update / changeStatus', () => {
      expect(ADMIN_PRODUCT_ENDPOINTS.detail('88010001')).toBe('/admin/products/88010001')
      expect(ADMIN_PRODUCT_ENDPOINTS.update('88010001')).toBe('/admin/products/88010001')
      expect(ADMIN_PRODUCT_ENDPOINTS.changeStatus('88010001')).toBe(
        '/admin/products/88010001/status',
      )
    })

    it('id 会被转义，不会拼出越界路径', () => {
      expect(ADMIN_PRODUCT_ENDPOINTS.detail('a/b')).toBe('/admin/products/a%2Fb')
      expect(ADMIN_PRODUCT_ENDPOINTS.detail('a b')).toBe('/admin/products/a%20b')
    })

    it('创建商品是集合路径，不带 id', () => {
      expect(ADMIN_PRODUCT_ENDPOINTS.create).toBe('/admin/products')
    })
  })

  describe('SKU 路径', () => {
    it('新增 SKU 挂在商品下', () => {
      expect(ADMIN_PRODUCT_ENDPOINTS.createSku('88010001')).toBe('/admin/products/88010001/skus')
    })

    it('整体替换 SKU（PUT 用）', () => {
      expect(ADMIN_PRODUCT_ENDPOINTS.sku('88010001', '88020001')).toBe(
        '/admin/products/88010001/skus/88020001',
      )
    })

    it('删除 SKU 必须同时带 version 与 productVersion', () => {
      expect(ADMIN_PRODUCT_ENDPOINTS.removeSku('88010001', '88020001', 4, 9)).toBe(
        '/admin/products/88010001/skus/88020001?version=4&productVersion=9',
      )
    })
  })

  describe('媒体路径', () => {
    it('新增关联 / 整体替换', () => {
      expect(ADMIN_PRODUCT_ENDPOINTS.createMedia('88010001')).toBe(
        '/admin/products/88010001/media',
      )
      expect(ADMIN_PRODUCT_ENDPOINTS.media('88010001', '88030001')).toBe(
        '/admin/products/88010001/media/88030001',
      )
    })

    it('删除关联**只带 productVersion**（媒体项自身没有乐观锁版本）', () => {
      const url = ADMIN_PRODUCT_ENDPOINTS.removeMedia('88010001', '88030001', 9)
      expect(url).toBe('/admin/products/88010001/media/88030001?productVersion=9')
      expect(url).not.toContain('version=')
    })

    it('删除 SKU 与删除媒体的查询参数不对称 —— 这是后端契约，不要"统一"', () => {
      const sku = ADMIN_PRODUCT_ENDPOINTS.removeSku('1', '2', 3, 4)
      const media = ADMIN_PRODUCT_ENDPOINTS.removeMedia('1', '2', 4)
      expect(sku).toContain('version=3&productVersion=4')
      expect(media).toContain('?productVersion=4')
      expect(media).not.toContain('&version=')
    })
  })
})

describe('ADMIN_FILE_ENDPOINTS', () => {
  it('上传端点是固定的集合路径，方法为 POST（multipart）', () => {
    expect(ADMIN_FILE_ENDPOINTS.upload).toBe('/admin/files/product-media')
  })

  it('取内容按 fileId 拼路径', () => {
    expect(ADMIN_FILE_ENDPOINTS.content('88030001')).toBe('/admin/files/88030001/content')
  })
})
