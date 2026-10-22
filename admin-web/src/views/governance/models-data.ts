/**
 * 模型档案与 Prompt 版本管理领域辅助（对照 mall-ui-prototype/admin/models.html B22）。
 */

export interface PromptDisplayVersion {
  id: string
  versionNo: number
  versionLabel: string
  sceneName: string
  status: 'ACTIVE' | 'DRAFT' | 'ARCHIVED'
  goldenPassed: number
  goldenTotal: number
  content: string
}

export const GOLDEN_SET_PASS_THRESHOLD = 0.95 // 95% 通过率方可激活

export const DEFAULT_PROMPT_VERSIONS: PromptDisplayVersion[] = [
  {
    id: 'pv-05',
    versionNo: 5,
    versionLabel: 'v5',
    sceneName: '商城问答系统提示词',
    status: 'ACTIVE',
    goldenPassed: 115,
    goldenTotal: 120,
    content: `你是一个智能商城导购与售后客服助手「智购 AI」。
1. 依据提供的检索上下文回答用户咨询；
2. 若涉及价格、库存、订单等实时信息，必须调用对应的 MCP 只读工具获取实时事实；
3. 知识库未命中且超出商城经营范围的问题，礼貌拒答并推荐联系人工客服。`,
  },
  {
    id: 'pv-06',
    versionNo: 6,
    versionLabel: 'v6 草稿',
    sceneName: '商城问答（强化拒答边界）',
    status: 'DRAFT',
    goldenPassed: 112,
    goldenTotal: 120,
    content: `你是一个智能商城导购与售后客服助手「智购 AI」（实验性草稿）。
在拒答边界上严格执行安全合规策略，对涉政、涉黄或与商城无关的提问坚决拒答。`,
  },
  {
    id: 'pv-04',
    versionNo: 4,
    versionLabel: 'v4',
    sceneName: '商城问答',
    status: 'ARCHIVED',
    goldenPassed: 110,
    goldenTotal: 120,
    content: `旧版商城问答系统基础提示词（v4 归档）。`,
  },
]

export function formatPromptStatusTag(status: string): { label: string; tagClass: string } {
  const s = (status || '').toUpperCase()
  if (s === 'ACTIVE') return { label: '已激活', tagClass: 'tag--green' }
  if (s === 'DRAFT') return { label: '草稿', tagClass: 'tag--amber' }
  if (s === 'ARCHIVED') return { label: '已归档', tagClass: 'tag--gray' }
  return { label: status, tagClass: 'tag--blue' }
}

export function evaluateGoldenSetPass(passed: number, total: number): {
  passed: boolean
  rate: number
  text: string
} {
  if (total <= 0) return { passed: false, rate: 0, text: '无测试用例' }
  const rate = passed / total
  const percent = (rate * 100).toFixed(1) + '%'
  const isPass = rate >= GOLDEN_SET_PASS_THRESHOLD

  if (isPass) {
    return {
      passed: true,
      rate,
      text: `黄金集 ${passed}/${total} 通过`,
    }
  }
  return {
    passed: false,
    rate,
    text: `未通过（${passed}/${total}，${percent}）`,
  }
}
