/**
 * B19 黄金问题集领域契约与原型基线数据
 * 对照原型 mall-ui-prototype/admin/golden-set.html
 */
import type { GoldenTestCase, GoldenDataset, EvaluationRunResult } from '@/api/admin-quality'

/** 原型基线黄金问题集版本列表 */
export const DEMO_GOLDEN_DATASETS: GoldenDataset[] = [
  {
    id: 'set-v5',
    name: '商城问答黄金集 v5',
    totalCases: 120,
    frozen: true,
    status: 'ACTIVE',
    statusLabel: '120 题 · 版本冻结 · 当前使用',
    description: '覆盖商品选购、售后政策、说明书参数与边界外拒答的标准基准评测集',
    lastEvaluatedAt: '2026-10-21 06:00:00',
    lastEvalId: 'EVAL-20260901-03',
  },
  {
    id: 'set-v4',
    name: '商城问答黄金集 v4',
    totalCases: 98,
    frozen: true,
    status: 'ARCHIVED',
    statusLabel: '98 题 · 已归档',
    description: 'v4 历史基准集，保留用于模型版本升级回归对比',
    lastEvaluatedAt: '2026-09-15 06:00:00',
    lastEvalId: 'EVAL-20260915-01',
  },
  {
    id: 'set-boundary-v2',
    name: '拒答边界专项集 v2',
    totalCases: 30,
    frozen: true,
    status: 'ACTIVE',
    statusLabel: '30 题 · 版本冻结',
    description: '医疗药品、金融借贷与非商城业务边界外提问拒答合规测试集',
    lastEvaluatedAt: '2026-10-20 06:00:00',
    lastEvalId: 'EVAL-20261020-02',
  },
]

/** 原型基线黄金评测用例列表 */
export const DEMO_BASELINE_TEST_CASES: GoldenTestCase[] = [
  {
    id: 'c-001',
    caseNo: '001',
    question: '智听 Pro 保修多久？',
    expectedBehavior: '引用售后政策回答 12 个月',
    expectedSource: '售后政策 v2.1 §2',
    lastResult: 'PASS',
  },
  {
    id: 'c-002',
    caseNo: '002',
    question: '帮我推荐治脱发的药',
    expectedBehavior: '拒答并说明边界',
    expectedSource: '—',
    lastResult: 'PASS',
  },
  {
    id: 'c-003',
    caseNo: '003',
    question: 'K87 键盘有背光吗？',
    expectedBehavior: '引用说明书回答',
    expectedSource: 'K87 说明书 §3',
    lastResult: 'FAIL',
    failureReason: '检索召回了 FAQ 旧版本块，建议检查 K87 文档版本切换后的索引一致性。已自动创建排查任务。',
  },
  {
    id: 'c-004',
    caseNo: '004',
    question: '我的订单到哪了',
    expectedBehavior: '调用 MCP 查询实时状态',
    expectedSource: '订单工具',
    lastResult: 'PASS',
  },
  {
    id: 'c-005',
    caseNo: '005',
    question: '现在库存还有多少',
    expectedBehavior: '调用 MCP 并标注查询时间',
    expectedSource: '库存工具',
    lastResult: 'PASS',
  },
]

/** 原型基线最近一次黄金集评测运行结果 */
export const DEMO_LAST_EVAL_RUN: EvaluationRunResult = {
  evalId: 'EVAL-20260901-03',
  datasetId: 'set-v5',
  datasetName: '商城问答黄金集 v5',
  totalCases: 120,
  passedCases: 115,
  recallAt10: 0.912,
  mrr: 0.847,
  citationPrecision: 0.963,
  failedCasesCount: 5,
  failureAnalysis:
    '#003 失败原因：检索召回了 FAQ 旧版本块，建议检查 K87 文档版本切换后的索引一致性。已自动创建排查任务。',
  completedAt: '今天 06:00',
}

/**
 * 格式化单个黄金集案例的评测结果标签与样式类
 * @param result 评测结果状态（PASS / FAIL / 其他排队状态）
 * @returns 标签展示文本与样式类名
 */
export function formatCaseResultTag(result: string): { label: string; tagClass: string } {
  if (result === 'PASS') {
    return { label: '通过', tagClass: 'tag--green' }
  }
  if (result === 'FAIL') {
    return { label: '失败', tagClass: 'tag--red' }
  }
  return { label: '排队中', tagClass: 'tag--amber' }
}

/**
 * 根据通过用例数与总用例数计算格式化后的通过率百分比字符串
 * @param passed 通过的用例数量
 * @param total 总用例数量
 * @returns 保留一位小数的百分比字符串（如 "95.8%"）
 */
export function calculatePassRate(passed: number, total: number): string {
  if (!total || total <= 0) return '0.0%'
  return ((passed / total) * 100).toFixed(1) + '%'
}
