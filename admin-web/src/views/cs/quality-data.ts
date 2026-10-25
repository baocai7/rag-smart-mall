/**
 * B18 RAG 质量报表领域契约与原型基线数据
 * 对照原型 mall-ui-prototype/admin/quality.html
 */
import type {
  DegradationEvent,
  RAGQualityMetrics,
  UserIntentDistribution,
} from '@/api/admin-quality'

export const DEMO_RAG_METRICS: RAGQualityMetrics = {
  timeRange: 'today',
  totalAnswers: 1842,
  totalAnswersDisplay: '1,842',
  totalAnswersTrend: '↑ 环比 +6.1%',
  citationHitRate: 96.2,
  boundaryRejectionRate: 1.2,
  boundaryRejectionCount: 23,
  p95FirstTokenLatency: 1.8,
  recallAt10: 0.912,
  mrr: 0.847,
  citationPrecision: 0.963,
  lastEvalCode: 'EVAL-20260901-03',
}

export const DEMO_INTENT_DISTRIBUTIONS: UserIntentDistribution[] = [
  { intent: '商品选购建议', ratio: '38%', citationRate: '97%', dislikeRate: '0.4%' },
  { intent: '售后政策咨询', ratio: '24%', citationRate: '99%', dislikeRate: '0.1%' },
  { intent: '订单/物流查询（MCP）', ratio: '18%', citationRate: '—（实时数据）', dislikeRate: '0.0%' },
  { intent: '使用方法', ratio: '15%', citationRate: '94%', dislikeRate: '0.9%' },
  { intent: '边界外（拒答）', ratio: '5%', citationRate: '—', dislikeRate: '—' },
]

export const DEMO_DEGRADATION_EVENTS: DegradationEvent[] = [
  {
    id: 'evt-01',
    time: '09-01 03:12',
    eventName: 'Embedding API 超时率 > 5%',
    impact: '自动降级为关键词检索，回答标注「降级模式」',
    duration: '11 分钟',
    status: 'RESOLVED',
  },
  {
    id: 'evt-02',
    time: '08-30 22:40',
    eventName: 'ES 集群分片重平衡',
    impact: '检索延迟升高至 3.2s',
    duration: '24 分钟',
    status: 'RESOLVED',
  },
]

/**
 * 格式化降级与告警事件状态标签
 */
export function formatDegradationStatusTag(status: string): { label: string; tagClass: string } {
  if (status === 'RESOLVED') {
    return { label: '已恢复', tagClass: 'tag--green' }
  }
  return { label: '告警中', tagClass: 'tag--red' }
}

/**
 * 格式化小数分数为百分比宽度
 */
export function formatProgressWidth(score: number): string {
  if (!score || score <= 0) return '0%'
  if (score >= 1) return '100%'
  return (score * 100).toFixed(1) + '%'
}
