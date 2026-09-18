/** Display only — never compute final payable amounts on the client for real checkout. */
export function formatYuan(value: string | number) {
  const n = typeof value === 'number' ? value : Number(value)
  if (Number.isNaN(n)) return '¥—'
  return `¥${n.toFixed(2)}`
}
