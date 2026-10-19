import { describe, expect, it } from 'vitest'
import { maskPhone, maskEmail, maskApiKey, maskName } from '@/utils/desensitize'
import { validators } from '@/utils/validators'
import { resolveApiErrorMessage } from '@/api/error-messages'

describe('Day 62 安全合规与脱敏单测', () => {
  describe('PII 脱敏工具', () => {
    it('maskPhone 正确脱敏 11 位手机号', () => {
      expect(maskPhone('13812345678')).toBe('138****5678')
      expect(maskPhone('15900009999')).toBe('159****9999')
      expect(maskPhone('')).toBe('')
      expect(maskPhone(null)).toBe('')
      expect(maskPhone('12345')).toBe('12345')
    })

    it('maskEmail 正确脱敏电子邮箱', () => {
      expect(maskEmail('zhangsan@example.com')).toBe('z***n@example.com')
      expect(maskEmail('li@example.com')).toBe('l***@example.com')
      expect(maskEmail('a@test.org')).toBe('a***@test.org')
      expect(maskEmail('invalid-email')).toBe('invalid-email')
      expect(maskEmail('')).toBe('')
      expect(maskEmail(null)).toBe('')
    })

    it('maskApiKey 正确掩码 API 密钥', () => {
      expect(maskApiKey('sk-ant-api03-abcdef1234')).toBe('sk-****1234')
      expect(maskApiKey('shortkey')).toBe('****')
      expect(maskApiKey('')).toBe('')
      expect(maskApiKey(null)).toBe('')
    })

    it('maskName 正确脱敏真实姓名', () => {
      expect(maskName('张三')).toBe('张*')
      expect(maskName('李四五')).toBe('李*五')
      expect(maskName('诸葛孔明')).toBe('诸**明')
      expect(maskName('王')).toBe('王')
      expect(maskName('')).toBe('')
      expect(maskName(null)).toBe('')
    })
  })

  describe('URL 校验安全防注入', () => {
    const urlRule = validators.url()
    const pattern = urlRule.pattern as RegExp

    it('仅允许 http:// 或 https:// 协议', () => {
      expect(pattern.test('https://example.com')).toBe(true)
      expect(pattern.test('http://127.0.0.1:8080')).toBe(true)
      expect(pattern.test('javascript:alert(1)')).toBe(false)
      expect(pattern.test('data:text/html,<script>alert(1)</script>')).toBe(false)
      expect(pattern.test('vbscript:msgbox(1)')).toBe(false)
      expect(pattern.test('file:///etc/passwd')).toBe(false)
    })
  })

  describe('错误文案安全与兜底', () => {
    it('已知业务错误码返回友好中文提示', () => {
      expect(resolveApiErrorMessage({ code: 'ERR-001' }, '操作失败')).toBe('请求参数校验失败，请检查填写内容后重试')
      expect(resolveApiErrorMessage({ code: 'ERR-003' }, '操作失败')).toBe('当前账号无权限执行该操作')
      expect(resolveApiErrorMessage({ code: 'ERR-008' }, '操作失败')).toBe('操作过于频繁，请稍后再试')
      expect(resolveApiErrorMessage({ code: 'ERR-009' }, '操作失败')).toBe('依赖服务暂不可用，请稍后重试')
      expect(resolveApiErrorMessage({ code: 'ERR-017' }, '操作失败')).toBe('服务器内部错误，请稍后重试')
    })

    it('未知错误码优先回退到 message，无 message 时安全兜底', () => {
      expect(resolveApiErrorMessage({ code: 'ERR-999', message: 'Custom boundary error' }, '操作失败')).toBe('Custom boundary error')
      expect(resolveApiErrorMessage({ code: 'ERR-999' }, '操作失败，请重试')).toBe('操作失败，请重试')
      expect(resolveApiErrorMessage(null, '网络连接异常')).toBe('网络连接异常')
    })
  })
})
