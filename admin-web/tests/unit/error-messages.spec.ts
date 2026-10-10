import { beforeEach, describe, expect, it, vi } from 'vitest'
import {
  API_ERROR_MESSAGES,
  BACKEND_MESSAGE_MESSAGES,
  HTTP_ERROR_MESSAGES,
  isStateConflictError,
  resolveApiErrorMessage,
} from '@/api/error-messages'

/**
 * `resolveApiErrorMessage` 的单测。
 *
 * 这是「后端英文 message → 中文提示」的唯一入口，调用方散布在所有页面。
 * 它出错的形态很隐蔽：不抛异常、不白屏，只是**弹一句英文或一句泛泛的通用文案**，
 * 用户以为是"功能坏了"，实际是映射表没命中。因此这里覆盖：
 * 分层优先级、带变量 message 的前缀识别、BusinessError 与 axios 两种错误形状。
 */
beforeEach(() => {
  // 命中映射时函数会 console.warn 打印原文（便于联调），测试里静音以免污染输出
  vi.spyOn(console, 'warn').mockImplementation(() => {})
})

/** apiClient 的 assertBusinessSuccess 抛出的形状：code 挂在 error 顶层 */
function businessError(code: string, message: string, traceId = 'trace_1') {
  return Object.assign(new Error(message), { name: 'BusinessError', code, traceId })
}

/** HTTP 4xx/5xx：信封在 response.data 里 */
function httpError(status: number, code: string, message: string) {
  return Object.assign(new Error('Request failed with status code ' + status), {
    response: { status, data: { code, message, traceId: 'trace_2' } },
  })
}

describe('resolveApiErrorMessage', () => {
  describe('第一层：后端 message 精确匹配', () => {
    it('命中时给出具体中文（而不是该错误码的通用文案）', () => {
      // ERR-007 下有多条规则，必须靠 message 区分
      expect(
        resolveApiErrorMessage(businessError('ERR-007', 'Disable the category before deleting it.'), '删不掉'),
      ).toBe('请先停用该分类，再执行删除')

      expect(
        resolveApiErrorMessage(businessError('ERR-007', 'Disable the SKU before deleting it.'), '删不掉'),
      ).toBe('请先停用该 SKU，再执行删除')

      expect(
        resolveApiErrorMessage(businessError('ERR-006', 'Brand code already exists.'), '重复'),
      ).toBe('编码已存在，请更换后重试')
    })

    it('HTTP 错误形状（信封在 response.data）同样能命中', () => {
      expect(
        resolveApiErrorMessage(
          httpError(400, 'ERR-001', 'skuCode must match [A-Z0-9][A-Z0-9_-]{0,63}.'),
          '保存失败',
        ),
      ).toBe('SKU 编码只能包含大写字母、数字、下划线、连字符，最多 64 位')
    })
  })

  describe('第二层：带变量的 message 按前缀识别', () => {
    it('状态流转：变量（源/目标状态）变化不影响命中', () => {
      const expected = '该商品当前状态不允许这次流转，请刷新后重试'
      expect(
        resolveApiErrorMessage(
          businessError('ERR-007', 'Product status cannot change from DRAFT to ON_SALE.'),
          '失败',
        ),
      ).toBe(expected)
      // 换一组状态值仍然命中（这正是不能用精确匹配的原因）
      expect(
        resolveApiErrorMessage(
          businessError('ERR-007', 'Product status cannot change from OFF_SALE to DRAFT.'),
          '失败',
        ),
      ).toBe(expected)
    })

    it('发布前置校验：缺失项逐项中文化，保持后端顺序', () => {
      const raw =
        'Product cannot be published: category must be enabled; an active main image is required; at least one enabled SKU is required;'
      expect(resolveApiErrorMessage(businessError('ERR-007', raw), '失败')).toBe(
        '商品未满足发布前置校验，暂时无法上架：分类需处于启用状态；需要一张生效的主图；至少需要一个可售 SKU；',
      )
    })

    it('发布前置校验：只缺一项时只输出那一项', () => {
      const raw = 'Product cannot be published: an active main image is required;'
      expect(resolveApiErrorMessage(businessError('ERR-007', raw), '失败')).toBe(
        '商品未满足发布前置校验，暂时无法上架：需要一张生效的主图；',
      )
    })

    it('发布前置校验：未收录的片段**原样保留**，不丢信息', () => {
      const raw =
        'Product cannot be published: category must be enabled; a brand new rule from backend;'
      const text = resolveApiErrorMessage(businessError('ERR-007', raw), '失败')
      expect(text).toContain('分类需处于启用状态；')
      // 后端新增缺失项时不能把它吞掉
      expect(text).toContain('a brand new rule from backend;')
    })

    it('发布前置校验：冒号后为空时给可操作的兜底文案，而不是空串', () => {
      for (const raw of [
        'Product cannot be published:',
        'Product cannot be published:   ',
        'Product cannot be published: ;',
      ]) {
        expect(resolveApiErrorMessage(businessError('ERR-007', raw), '失败')).toBe(
          '商品未满足发布前置校验，暂时无法上架：请在商品详情页查看预检结果',
        )
      }
    })
  })

  describe('第三层：错误码 → 通用文案', () => {
    it('message 未收录时退回该码的通用文案', () => {
      expect(
        resolveApiErrorMessage(businessError('ERR-001', 'some new validation message'), '兜底'),
      ).toBe(API_ERROR_MESSAGES['ERR-001'])
      expect(
        resolveApiErrorMessage(businessError('ERR-017', 'Unexpected server error.'), '兜底'),
      ).toBe('服务器内部错误，请稍后重试')
    })

    it('已收录的码都有非空文案', () => {
      for (const [code, text] of Object.entries(API_ERROR_MESSAGES)) {
        expect(text, `错误码 ${code} 的文案不应为空`).toBeTruthy()
      }
    })
  })

  describe('第四层 / 第五层：HTTP 状态码与兜底', () => {
    it('无业务码时按 HTTP 状态码给文案', () => {
      const err = { response: { status: 503, data: {} } }
      expect(resolveApiErrorMessage(err, '兜底')).toBe(HTTP_ERROR_MESSAGES[503])
    })

    it('状态码未收录时，保留后端原始 message（便于联调排查）', () => {
      const err = {
        response: { status: 418, data: { message: 'I am a teapot.' } },
      }
      expect(resolveApiErrorMessage(err, '兜底')).toBe('I am a teapot.')
    })

    it('什么都没有时用调用方给的 fallback', () => {
      expect(resolveApiErrorMessage(new Error(''), '请稍后重试')).toBe('请稍后重试')
      expect(resolveApiErrorMessage(null, '请稍后重试')).toBe('请稍后重试')
      expect(resolveApiErrorMessage(undefined, '请稍后重试')).toBe('请稍后重试')
      expect(resolveApiErrorMessage({}, '请稍后重试')).toBe('请稍后重试')
    })

    it('空串 message 不算数（不能把空提示弹给用户）', () => {
      const err = Object.assign(new Error(''), { code: 'ERR-999' })
      expect(resolveApiErrorMessage(err, '请稍后重试')).toBe('请稍后重试')
    })
  })

  describe('优先级', () => {
    it('message 精确匹配 优先于 错误码通用文案', () => {
      // 同一个 ERR-007：命中 message 层给具体原因，而不是通用文案
      const specific = resolveApiErrorMessage(
        businessError('ERR-007', 'Media changes require a DRAFT or OFF_SALE product.'),
        '兜底',
      )
      expect(specific).not.toBe(API_ERROR_MESSAGES['ERR-007'])
      expect(specific).toContain('草稿')
    })

    it('前缀匹配 优先于 错误码通用文案', () => {
      const text = resolveApiErrorMessage(
        businessError('ERR-007', 'Product status cannot change from DRAFT to OFF_SALE.'),
        '兜底',
      )
      expect(text).not.toBe(API_ERROR_MESSAGES['ERR-007'])
    })
  })

  describe('履约 / 库存冲突文案与 isStateConflictError', () => {
    it('命中发货 / 库存 version 冲突的中文提示', () => {
      expect(
        resolveApiErrorMessage(
          businessError('ERR-006', 'Shipment state or version changed before shipping.'),
          '发货失败',
        ),
      ).toContain('version')
      expect(
        resolveApiErrorMessage(
          businessError('ERR-006', 'Inventory version changed before adjustment.'),
          '调整失败',
        ),
      ).toContain('version')
    })

    it('识别 ERR-006 与 HTTP 409', () => {
      expect(isStateConflictError(businessError('ERR-006', 'x'))).toBe(true)
      expect(isStateConflictError(httpError(409, 'ERR-006', 'x'))).toBe(true)
      expect(isStateConflictError(businessError('ERR-007', 'x'))).toBe(false)
    })
  })

  describe('映射表自身的守卫（防止手滑写坏 key 造成静默失配）', () => {
    it('所有 message 键都不含首尾空格', () => {
      const dirty = Object.keys(BACKEND_MESSAGE_MESSAGES).filter((k) => k !== k.trim())
      expect(dirty).toEqual([])
    })

    it('所有 message 键都以英文句点结尾（与后端原文一致）', () => {
      // 少一个句点就会静默失配 → 退化成通用文案，很难发现
      const missingDot = Object.keys(BACKEND_MESSAGE_MESSAGES).filter(
        (k) => !k.endsWith('.'),
      )
      expect(missingDot).toEqual([])
    })

    it('所有译文都非空', () => {
      const empty = Object.entries(BACKEND_MESSAGE_MESSAGES)
        .filter(([, v]) => !v.trim())
        .map(([k]) => k)
      expect(empty).toEqual([])
    })
  })
})
