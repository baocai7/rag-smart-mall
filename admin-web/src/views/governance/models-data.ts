/**
 * 模型档案与 Prompt 版本管理领域辅助（对照 mall-ui-prototype/admin/models.html B20/B22）。
 */

import type { ModelBudgetSnapshot } from '@/api/admin-model-budget'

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

export interface ModelProfileDisplay {
  id: string
  profileCode: string
  provider: 'DASHSCOPE' | 'OPENAI' | 'OLLAMA' | 'ZHIPU' | string
  capability: 'CHAT' | 'EMBEDDING' | 'RERANK' | string
  modelName: string
  status: 'ACTIVE' | 'STANDBY' | 'INACTIVE'
  baseUrlConfigKey: string
  maskedApiKey: string
  contextWindow: number
  embeddingDims: number | null
  temperature: number
  topP: number
  streamEnabled: boolean
  isPrimary?: boolean
  description?: string
}

export const GOLDEN_SET_PASS_THRESHOLD = 0.95 // 95% 通过率方可激活

// 本地 Prompt 示例及固定通过题数，供页面初值和失败回退；不是实际评测回执。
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

// 模型档案示例只含展示数据，不能据此认定通道已配置、可用或持有真实密钥。
export const PROTOTYPE_DEMO_MODELS: ModelProfileDisplay[] = [
  {
    id: 'mp-chat-01',
    profileCode: 'qwen-turbo-chat',
    provider: 'DASHSCOPE',
    capability: 'CHAT',
    modelName: 'qwen-turbo',
    status: 'ACTIVE',
    baseUrlConfigKey: 'ai.dashscope.base-url',
    maskedApiKey: 'sk-••••••••98af',
    contextWindow: 8192,
    embeddingDims: null,
    temperature: 0.7,
    topP: 0.85,
    streamEnabled: true,
    isPrimary: true,
    description: '主对话模型档案（读取 ai_model_profile，OpenAI 兼容）',
  },
  {
    id: 'mp-chat-02',
    profileCode: 'qwen-plus-standby',
    provider: 'DASHSCOPE',
    capability: 'CHAT',
    modelName: 'qwen-plus',
    status: 'STANDBY',
    baseUrlConfigKey: 'ai.dashscope.base-url',
    maskedApiKey: 'sk-••••••••712c',
    contextWindow: 32768,
    embeddingDims: null,
    temperature: 0.5,
    topP: 0.9,
    streamEnabled: true,
    isPrimary: false,
    description: '备用档案：主通道故障时人工切换，切换记入审计',
  },
  {
    id: 'mp-emb-01',
    profileCode: 'text-embedding-v3',
    provider: 'DASHSCOPE',
    capability: 'EMBEDDING',
    modelName: 'text-embedding-v3',
    status: 'ACTIVE',
    baseUrlConfigKey: 'ai.dashscope.base-url',
    maskedApiKey: 'sk-••••••••98af',
    contextWindow: 4096,
    embeddingDims: 1536,
    temperature: 0,
    topP: 1,
    streamEnabled: false,
    isPrimary: true,
    description: '向量嵌入模型：建索引前锁定（1536维），变更需新建索引版本',
  },
]

// 预算与已用量固定示例，不代表当前用户或真实模型服务消耗。
export const PROTOTYPE_DEMO_BUDGET: ModelBudgetSnapshot = {
  chatLimit: 500000,
  chatUsed: 128450,
  embeddingLimit: 1000000,
  embeddingUsed: 421000,
  resetsAt: '2026-10-31 23:59:59',
}

export function formatPromptStatusTag(status: string): { label: string; tagClass: string } {
  const s = (status || '').toUpperCase()
  if (s === 'ACTIVE') return { label: '已激活', tagClass: 'tag--green' }
  if (s === 'DRAFT') return { label: '草稿', tagClass: 'tag--amber' }
  if (s === 'ARCHIVED') return { label: '已归档', tagClass: 'tag--gray' }
  return { label: status, tagClass: 'tag--blue' }
}

export function formatModelStatusTag(status: string): { label: string; tagClass: string } {
  const s = (status || '').toUpperCase()
  if (s === 'ACTIVE') return { label: 'ACTIVE', tagClass: 'tag--green' }
  if (s === 'STANDBY') return { label: '未启用', tagClass: 'tag--gray' }
  if (s === 'INACTIVE') return { label: '已停用', tagClass: 'tag--red' }
  return { label: status, tagClass: 'tag--blue' }
}

// 仅计算传入计数是否达到 95%，总题数不大于零直接失败；不触发黄金集评测。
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

// 展示进度上限截到 100%，超额不能从进度条长度单独判断，需同时查看原始数值。
export function calculateBudgetPercent(used: number, limit: number): number {
  if (limit <= 0) return 0
  const ratio = (used / limit) * 100
  return Math.min(100, Math.round(ratio * 10) / 10)
}

export function formatTokens(num: number): string {
  return num.toLocaleString('zh-CN')
}
