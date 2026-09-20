/** Display only — never compute final payable amounts on the client for real checkout. */
export function formatYuan(value: string | number) {
  const n = typeof value === 'number' ? value : Number(value)
  if (Number.isNaN(n)) return '¥—'
  return `¥${n.toLocaleString('zh-CN', {
    minimumFractionDigits: Number.isInteger(n) ? 0 : 2,
    maximumFractionDigits: 2,
  })}`
}

export function formatRmb(value: string | number) {
  const n = typeof value === 'number' ? value : Number(value)
  if (Number.isNaN(n)) return 'RMB —'
  return `RMB ${Math.round(n).toLocaleString('en-US')}`
}
