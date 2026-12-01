/**
 * 平台健康与异步作业领域辅助（对照 mall-ui-prototype/admin/health.html B24）。
 */

export interface ComponentMetric {
  key: string
  name: string
  desc: string
  trend: string
  isUp: boolean
}

export function formatAlertSeverityTag(severity?: string): { label: string; tagClass: string } {
  const s = (severity || '').toUpperCase()
  if (s === 'CRITICAL' || s === 'ERROR') {
    return { label: 'ERROR', tagClass: 'tag--red' }
  }
  if (s === 'WARNING' || s === 'WARN') {
    return { label: 'WARN', tagClass: 'tag--amber' }
  }
  return { label: 'INFO', tagClass: 'tag--blue' }
}

// 状态标签只映射后端状态；CLOSED 的“已恢复”是展示文案，不额外检测组件是否恢复。
export function formatAlertStatusTag(status?: string): { label: string; tagClass: string } {
  const st = (status || '').toUpperCase()
  if (st === 'OPEN') {
    return { label: '待处理', tagClass: 'tag--amber' }
  }
  if (st === 'ACKNOWLEDGED') {
    return { label: '处理中', tagClass: 'tag--blue' }
  }
  if (st === 'CLOSED') {
    return { label: '已恢复', tagClass: 'tag--green' }
  }
  return { label: status || '—', tagClass: 'tag--gray' }
}

// 仅 UP 视为可用；延迟、命中率和用量文案为固定展示值，没有从监控指标计算。
export function formatComponentMetric(componentKey: string, status?: string): { isUp: boolean; trend: string } {
  const isUp = (status || '').toUpperCase() === 'UP'
  if (!isUp) {
    return { isUp: false, trend: '不可用 · 触发降级保护' }
  }

  const map: Record<string, string> = {
    mysql: '正常 · 延迟 3ms',
    redis: '正常 · 命中率 98.2%',
    elasticsearch: 'green · 2 索引',
    minio: '正常 · 用量 1.2GB',
  }

  return {
    isUp: true,
    trend: map[componentKey.toLowerCase()] || '正常运行中',
  }
}

export function formatHealthAlertTime(iso?: string | null): string {
  if (!iso) return '—'
  try {
    const d = new Date(iso)
    if (isNaN(d.getTime())) return iso
    const mm = String(d.getMonth() + 1).padStart(2, '0')
    const dd = String(d.getDate()).padStart(2, '0')
    const hh = String(d.getHours()).padStart(2, '0')
    const min = String(d.getMinutes()).padStart(2, '0')
    return `${mm}-${dd} ${hh}:${min}`
  } catch {
    return iso
  }
}
