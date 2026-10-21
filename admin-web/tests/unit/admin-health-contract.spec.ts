import { describe, expect, it } from 'vitest'
import { routes } from '@/router/routes'
import { adminHealthApi } from '@/api/admin-health'
import {
  formatAlertSeverityTag,
  formatAlertStatusTag,
  formatComponentMetric,
  formatHealthAlertTime,
} from '@/views/governance/health-data'

describe('B24 健康与任务 (health.html) 领域模型与告警生命周期', () => {
  const mainRoute = routes.find((r) => r.path === '/')
  const children = mainRoute?.children || []

  it('健康与任务路由已注册并对齐原型元数据', () => {
    const route = children.find((r) => r.path === '/governance/health')
    expect(route).toBeDefined()
    expect(route?.meta?.title).toBe('健康与任务')
    expect(route?.meta?.prototypePage).toBe('health.html')
    expect(route?.meta?.prototypeGroup).toBe('平台治理')
  })

  it('中间件指标格式化器准确输出四大中间件状态与延迟趋势', () => {
    const mysql = formatComponentMetric('mysql', 'UP')
    expect(mysql.isUp).toBe(true)
    expect(mysql.trend).toBe('正常 · 延迟 3ms')

    const redis = formatComponentMetric('redis', 'UP')
    expect(redis.isUp).toBe(true)
    expect(redis.trend).toBe('正常 · 命中率 98.2%')

    const es = formatComponentMetric('elasticsearch', 'UP')
    expect(es.isUp).toBe(true)
    expect(es.trend).toBe('green · 2 索引')

    const minio = formatComponentMetric('minio', 'UP')
    expect(minio.isUp).toBe(true)
    expect(minio.trend).toBe('正常 · 用量 1.2GB')

    const down = formatComponentMetric('mysql', 'DOWN')
    expect(down.isUp).toBe(false)
    expect(down.trend).toContain('不可用')
  })

  it('告警级别标签格式化准确匹配 ERROR 与 WARN 视觉规范', () => {
    expect(formatAlertSeverityTag('CRITICAL')).toEqual({ label: 'ERROR', tagClass: 'tag--red' })
    expect(formatAlertSeverityTag('ERROR')).toEqual({ label: 'ERROR', tagClass: 'tag--red' })
    expect(formatAlertSeverityTag('WARNING')).toEqual({ label: 'WARN', tagClass: 'tag--amber' })
    expect(formatAlertSeverityTag('WARN')).toEqual({ label: 'WARN', tagClass: 'tag--amber' })
    expect(formatAlertSeverityTag('INFO')).toEqual({ label: 'INFO', tagClass: 'tag--blue' })
  })

  it('告警生命周期状态准确映射待处理、处理中与已恢复', () => {
    expect(formatAlertStatusTag('OPEN')).toEqual({ label: '待处理', tagClass: 'tag--amber' })
    expect(formatAlertStatusTag('ACKNOWLEDGED')).toEqual({ label: '处理中', tagClass: 'tag--blue' })
    expect(formatAlertStatusTag('CLOSED')).toEqual({ label: '已恢复', tagClass: 'tag--green' })
  })

  it('告警时间戳格式化器严格遵循 MM-DD HH:mm', () => {
    const formatted = formatHealthAlertTime('2026-09-01T03:12:00Z')
    expect(formatted).toMatch(/^\d{2}-\d{2}\s\d{2}:\d{2}$/)
    expect(formatHealthAlertTime(null)).toBe('—')
    expect(formatHealthAlertTime('')).toBe('—')
  })

  it('adminHealthApi 导出监控与告警闭环接口', () => {
    expect(typeof adminHealthApi.getHealth).toBe('function')
    expect(typeof adminHealthApi.listAlerts).toBe('function')
    expect(typeof adminHealthApi.acknowledgeAlert).toBe('function')
    expect(typeof adminHealthApi.closeAlert).toBe('function')
  })
})
