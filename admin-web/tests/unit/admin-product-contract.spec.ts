import { describe, expect, it } from 'vitest'
import {
  PRODUCT_EDITABLE_STATUSES,
  PRODUCT_MEDIA_TYPES,
  PRODUCT_STATUS_ACTION_LABELS,
  PRODUCT_STATUS_LABELS,
  PRODUCT_STATUS_TRANSITIONS,
  PRODUCT_STATUSES,
  isProductEditable,
  mediaTypeFromContentType,
  mediaTypeLabel,
  productStatusLabel,
} from '@/api/admin-product'

/**
 * 契约常量与纯函数的单测。
 *
 * 这些值都是**照抄后端**的（状态机 4 条边、可写状态、媒体类型、content type 判据），
 * 前端不承担校验职责、只负责"如实渲染"。所以测试的目标不是"验证我实现对了"，
 * 而是**把「前端与后端一致」这件事固定下来**：后端改了这里没跟着改时，
 * 这些用例会失败并指出具体是哪一条契约漂移了。
 */
describe('商品状态机（照抄后端 ProductStatusService.ALLOWED_TRANSITIONS）', () => {
  it('只有 4 条边，与后端逐条一致', () => {
    expect(PRODUCT_STATUS_TRANSITIONS).toEqual({
      DRAFT: ['PENDING_REVIEW'],
      PENDING_REVIEW: ['ON_SALE'],
      ON_SALE: ['OFF_SALE'],
      OFF_SALE: ['PENDING_REVIEW'],
    })
  })

  it('状态标签覆盖全部 4 个状态', () => {
    expect(PRODUCT_STATUS_LABELS).toEqual({
      DRAFT: '草稿',
      PENDING_REVIEW: '待审核',
      ON_SALE: '在售',
      OFF_SALE: '已下架',
    })
  })

  it('每个状态都有且只有一条出边，且不会流转到自己', () => {
    for (const [from, targets] of Object.entries(PRODUCT_STATUS_TRANSITIONS)) {
      expect(targets, `状态 ${from} 的出边数`).toHaveLength(1)
      expect(targets).not.toContain(from)
    }
  })

  it('流转目标都是合法状态（不会指向不存在的状态）', () => {
    const valid = Object.keys(PRODUCT_STATUS_LABELS)
    for (const targets of Object.values(PRODUCT_STATUS_TRANSITIONS)) {
      for (const target of targets) expect(valid).toContain(target)
    }
  })

  it('每个状态都有对应的按钮动作名，且与流转表一一对应', () => {
    expect(Object.keys(PRODUCT_STATUS_ACTION_LABELS).sort()).toEqual(
      Object.keys(PRODUCT_STATUS_TRANSITIONS).sort(),
    )
    // OFF_SALE 与 DRAFT 目标相同但动作名不同（重新提交审核 vs 提交审核）
    expect(PRODUCT_STATUS_ACTION_LABELS.OFF_SALE).toBe('重新提交审核')
    expect(PRODUCT_STATUS_ACTION_LABELS.DRAFT).toBe('提交审核')
  })

  it('状态下拉选项由标签派生，顺序与后端枚举一致（DRAFT 起）', () => {
    expect(PRODUCT_STATUSES).toEqual([
      { value: 'DRAFT', label: '草稿' },
      { value: 'PENDING_REVIEW', label: '待审核' },
      { value: 'ON_SALE', label: '在售' },
      { value: 'OFF_SALE', label: '已下架' },
    ])
  })

  it('状态码转中文：已知值出中文，未知值原样回显（便于排查）', () => {
    expect(productStatusLabel('ON_SALE')).toBe('在售')
    expect(productStatusLabel('SOMETHING_NEW')).toBe('SOMETHING_NEW')
  })
})

describe('可写状态门禁（后端 EDITABLE_PRODUCT_STATUSES）', () => {
  it('只有 DRAFT / OFF_SALE 可写', () => {
    expect(PRODUCT_EDITABLE_STATUSES).toEqual(['DRAFT', 'OFF_SALE'])
    expect(isProductEditable('DRAFT')).toBe(true)
    expect(isProductEditable('OFF_SALE')).toBe(true)
    expect(isProductEditable('PENDING_REVIEW')).toBe(false)
    expect(isProductEditable('ON_SALE')).toBe(false)
  })

  it('大小写敏感、空值不通过（避免误放开写权限）', () => {
    expect(isProductEditable('draft')).toBe(false)
    expect(isProductEditable('')).toBe(false)
  })
})

describe('媒体类型', () => {
  it('三种媒体类型与后端取值一致', () => {
    expect(PRODUCT_MEDIA_TYPES.map((t) => t.value)).toEqual(['IMAGE', 'VIDEO', 'DOCUMENT'])
  })

  it('类型码转中文，未知码原样回显', () => {
    expect(mediaTypeLabel('IMAGE')).toBe('图片')
    expect(mediaTypeLabel('VIDEO')).toBe('视频')
    expect(mediaTypeLabel('DOCUMENT')).toBe('文档（PDF）')
    expect(mediaTypeLabel('AUDIO')).toBe('AUDIO')
  })

  it('由 content type 推断媒体类型（与后端 contentTypeMatches 判据一致）', () => {
    expect(mediaTypeFromContentType('image/png')).toBe('IMAGE')
    expect(mediaTypeFromContentType('image/jpeg')).toBe('IMAGE')
    expect(mediaTypeFromContentType('image/webp')).toBe('IMAGE')
    expect(mediaTypeFromContentType('video/mp4')).toBe('VIDEO')
    expect(mediaTypeFromContentType('application/pdf')).toBe('DOCUMENT')
  })

  it('大小写与首尾空格不影响推断', () => {
    expect(mediaTypeFromContentType('IMAGE/PNG')).toBe('IMAGE')
    expect(mediaTypeFromContentType('  image/png  ')).toBe('IMAGE')
    expect(mediaTypeFromContentType('Application/PDF')).toBe('DOCUMENT')
  })

  it('推断不出来时返回 null（由界面让用户手选，不猜）', () => {
    expect(mediaTypeFromContentType('text/plain')).toBeNull()
    expect(mediaTypeFromContentType('')).toBeNull()
    expect(mediaTypeFromContentType('application/octet-stream')).toBeNull()
    expect(mediaTypeFromContentType(undefined as unknown as string)).toBeNull()
  })

  it('⚠️ 已知窄点：带参数或带前导空格的 PDF content type 推不出来', () => {
    // 后端上传响应里的 contentType 实测是不带参数的裸值，故当前够用。
    // 这里把行为钉住：一旦后端改成回带参数的 content type，这些用例会失败，
    // 提醒去放宽判据（而不是悄悄让用户面对一个空的下拉）。
    expect(mediaTypeFromContentType('application/pdf; charset=utf-8')).toBeNull()
    expect(mediaTypeFromContentType('application/octet-stream; name=a.pdf')).toBeNull()
  })
})
