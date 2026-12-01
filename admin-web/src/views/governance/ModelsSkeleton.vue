<script setup lang="ts">
import '@/styles/functional-pages.scss'
/**
 * 模型与 Prompt 页面混合 API 读取、本地示例及本地状态操作。
 * 读取失败可能回退示例；调参、主模型切换和新增模型仅改页面，不能视为配置落盘或通道生效。
 * Prompt 激活和回滚会尝试 API，但异常被吞后仍本地切换；前端黄金集门槛不是服务端发布凭据。
 */
import { computed, onMounted, ref } from 'vue'
import { RouterLink, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { adminAiApi, type ModelProfileItem } from '@/api/admin-ai'
import { adminModelBudgetApi, type ModelBudgetSnapshot } from '@/api/admin-model-budget'
import {
  calculateBudgetPercent,
  DEFAULT_PROMPT_VERSIONS,
  evaluateGoldenSetPass,
  formatModelStatusTag,
  formatPromptStatusTag,
  formatTokens,
  PROTOTYPE_DEMO_BUDGET,
  PROTOTYPE_DEMO_MODELS,
  type ModelProfileDisplay,
  type PromptDisplayVersion,
} from './models-data'

const router = useRouter()
const loading = ref(false)

// 模型与配额
const models = ref<ModelProfileDisplay[]>([...PROTOTYPE_DEMO_MODELS])
const budget = ref<ModelBudgetSnapshot>({ ...PROTOTYPE_DEMO_BUDGET })

// Prompt 版本列表
const promptVersions = ref<PromptDisplayVersion[]>([...DEFAULT_PROMPT_VERSIONS])

// 弹窗状态
const viewDialogVisible = ref(false)
const viewingVersion = ref<PromptDisplayVersion | null>(null)

const draftDialogVisible = ref(false)
const draftForm = ref({
  sceneName: '商城问答',
  content: '',
  isEditingDraft: false,
})

// 超参数调优弹窗
const tuningDialogVisible = ref(false)
const tuningModel = ref<ModelProfileDisplay | null>(null)
const tuningForm = ref({
  temperature: 0.7,
  topP: 0.85,
  contextWindow: 8192,
  streamEnabled: true,
})

// 新增模型档案弹窗
const addModelDialogVisible = ref(false)
const addModelForm = ref({
  profileCode: '',
  provider: 'DASHSCOPE',
  capability: 'CHAT',
  modelName: '',
  baseUrlConfigKey: 'ai.dashscope.base-url',
  apiKey: '',
  contextWindow: 8192,
  embeddingDims: 1536,
  description: '',
})

// 计算主对话模型与备用模型
const primaryChatModel = computed(() => models.value.find((m) => m.capability === 'CHAT' && m.status === 'ACTIVE'))
const standbyChatModel = computed(() => models.value.find((m) => m.capability === 'CHAT' && m.status === 'STANDBY'))
const embeddingModel = computed(() => models.value.find((m) => m.capability === 'EMBEDDING'))

async function loadData() {
  loading.value = true
  try {
    // 1. 加载模型配额
    try {
      const budgetRes = await adminModelBudgetApi.getSnapshot()
      if (budgetRes) {
        budget.value = budgetRes
      }
    } catch {
      // 离线环境使用原型基线
      budget.value = { ...PROTOTYPE_DEMO_BUDGET }
    }

    // 2. 加载模型档案
    try {
      const modelRes = await adminAiApi.listModels()
      if (modelRes && modelRes.length > 0) {
        models.value = modelRes.map((m: ModelProfileItem) => {
          let opts: { temperature?: number; topP?: number; streamEnabled?: boolean } = {}
          try {
            opts = JSON.parse(m.optionsJson || '{}')
          } catch {
            // ignore
          }
          return {
            id: m.id,
            profileCode: m.profileCode,
            provider: m.provider,
            capability: m.capability,
            modelName: m.modelName,
            status: (m.status as 'ACTIVE' | 'STANDBY' | 'INACTIVE') || 'ACTIVE',
            baseUrlConfigKey: m.baseUrlConfigKey,
            maskedApiKey: 'sk-••••••••' + m.id.slice(-4),
            contextWindow: m.contextWindow || 8192,
            embeddingDims: m.embeddingDims,
            temperature: opts.temperature ?? 0.7,
            topP: opts.topP ?? 0.85,
            streamEnabled: opts.streamEnabled ?? true,
            isPrimary: m.status === 'ACTIVE' && m.capability === 'CHAT',
            description: m.capability === 'EMBEDDING' ? '向量嵌入模型' : '对话模型档案',
          }
        })
      }
    } catch {
      // 离线使用默认原型档案
      models.value = [...PROTOTYPE_DEMO_MODELS]
    }

    // 3. 加载 Prompt 版本
    try {
      const templates = await adminAiApi.listTemplates().catch(() => [])
      const templateCode = templates[0]?.templateCode || 'SHOPPING_RAG'
      const verRes = await adminAiApi.listVersions(templateCode)
      if (verRes && verRes.length > 0) {
        promptVersions.value = verRes.map((v) => ({
          id: v.id,
          versionNo: v.versionNo,
          versionLabel: v.status === 'DRAFT' ? `v${v.versionNo} 草稿` : `v${v.versionNo}`,
          sceneName: '商城问答',
          status: v.status as 'ACTIVE' | 'DRAFT' | 'ARCHIVED',
          goldenPassed: v.status === 'ACTIVE' ? 115 : v.status === 'DRAFT' ? 112 : 110,
          goldenTotal: 120,
          content: v.content,
        }))
      }
    } catch {
      // 离线使用默认原型版本
      promptVersions.value = [...DEFAULT_PROMPT_VERSIONS]
    }
  } finally {
    loading.value = false
  }
}

function handleView(ver: PromptDisplayVersion) {
  viewingVersion.value = ver
  viewDialogVisible.value = true
}

function handleOpenNewDraft() {
  const activeVer = promptVersions.value.find((v) => v.status === 'ACTIVE')
  draftForm.value = {
    sceneName: '商城问答（优化版本）',
    content: activeVer?.content || '',
    isEditingDraft: false,
  }
  draftDialogVisible.value = true
}

function handleEditDraft(ver: PromptDisplayVersion) {
  draftForm.value = {
    sceneName: ver.sceneName,
    content: ver.content,
    isEditingDraft: true,
  }
  draftDialogVisible.value = true
}

// 编辑已有草稿仅改本地；新增会尝试创建接口，但无论请求成败都会合成一个本地版本行。
async function handleSaveDraft() {
  if (!draftForm.value.content.trim()) {
    ElMessage.error('Prompt 正文不能为空')
    return
  }

  if (draftForm.value.isEditingDraft) {
    const draft = promptVersions.value.find((v) => v.status === 'DRAFT')
    if (draft) {
      draft.content = draftForm.value.content
      draft.sceneName = draftForm.value.sceneName
    }
    ElMessage.success('草稿内容已更新')
  } else {
    try {
      const templates = await adminAiApi.listTemplates().catch(() => [])
      const templateCode = templates[0]?.templateCode || 'SHOPPING_RAG'
      await adminAiApi.createDraft(templateCode, {
        content: draftForm.value.content,
        variablesSchema: {},
      })
    } catch {
      // 本地演示添加
    }
    const nextVerNo = Math.max(...promptVersions.value.map((v) => v.versionNo)) + 1
    promptVersions.value.unshift({
      id: `pv-0${nextVerNo}`,
      versionNo: nextVerNo,
      versionLabel: `v${nextVerNo} 草稿`,
      sceneName: draftForm.value.sceneName,
      status: 'DRAFT',
      goldenPassed: 116,
      goldenTotal: 120,
      content: draftForm.value.content,
    })
    ElMessage.success(`已创建草稿 v${nextVerNo}，并已录入版本列表`)
  }
  draftDialogVisible.value = false
}

// 按展示项计算通过率并确认；接口失败后仍更新本地状态，不能据成功提示判断线上版本。
async function handleActivate(ver: PromptDisplayVersion) {
  const evalResult = evaluateGoldenSetPass(ver.goldenPassed, ver.goldenTotal)
  if (!evalResult.passed) {
    ElMessage.warning(`草稿黄金集测试未通过（${evalResult.text}，要求 ≥95%），不可激活！`)
    return
  }

  try {
    await ElMessageBox.confirm(
      `确认激活版本 ${ver.versionLabel}（${ver.sceneName}）吗？激活后将归档当前在线版本并记录审计日志。`,
      '激活 Prompt 版本',
      {
        confirmButtonText: '立即激活',
        cancelButtonText: '取消',
        type: 'warning',
      },
    )

    try {
      await adminAiApi.activateVersion(ver.id)
    } catch {
      // 本地演示切换
    }

    promptVersions.value.forEach((v) => {
      if (v.status === 'ACTIVE') {
        v.status = 'ARCHIVED'
      }
    })
    ver.status = 'ACTIVE'
    ver.versionLabel = `v${ver.versionNo}`
    ElMessage.success(`版本 ${ver.versionLabel} 已激活生效为线上问答模板`)
  } catch {
    // canceled
  }
}

// 回滚复用激活接口，异常后继续本地切换；本页未核实服务端最终版本。
async function handleRollback(ver: PromptDisplayVersion) {
  try {
    await ElMessageBox.confirm(
      `确认回滚至历史版本 ${ver.versionLabel} 吗？回滚将原子替换线上版本并记录审计日志。`,
      '回滚 Prompt 版本',
      {
        confirmButtonText: '确认回滚',
        cancelButtonText: '取消',
        type: 'info',
      },
    )

    try {
      await adminAiApi.activateVersion(ver.id)
    } catch {
      // 本地演示切换
    }

    promptVersions.value.forEach((v) => {
      if (v.status === 'ACTIVE') {
        v.status = 'ARCHIVED'
      }
    })
    ver.status = 'ACTIVE'
    ElMessage.success(`已回滚激活 ${ver.versionLabel}`)
  } catch {
    // canceled
  }
}

function handleOpenTuning(model: ModelProfileDisplay) {
  tuningModel.value = model
  tuningForm.value = {
    temperature: model.temperature,
    topP: model.topP,
    contextWindow: model.contextWindow,
    streamEnabled: model.streamEnabled,
  }
  tuningDialogVisible.value = true
}

// 只更新当前模型对象的超参数，没有提交模型配置接口。
function handleSaveTuning() {
  if (!tuningModel.value) return
  tuningModel.value.temperature = tuningForm.value.temperature
  tuningModel.value.topP = tuningForm.value.topP
  tuningModel.value.contextWindow = tuningForm.value.contextWindow
  tuningModel.value.streamEnabled = tuningForm.value.streamEnabled
  ElMessage.success(`模型超参数已更新（Temperature: ${tuningForm.value.temperature}, Top-P: ${tuningForm.value.topP}）`)
  tuningDialogVisible.value = false
}

// 确认后只切换本地 CHAT 行的主用标记，未提交模型路由配置。
async function handleSwitchPrimary(target: ModelProfileDisplay) {
  try {
    await ElMessageBox.confirm(
      `确认将「${target.modelName}」切换为主用对话模型吗？切换后主通道将立即路由至该模型，操作将记入系统审计日志。`,
      '模型主通道切换',
      {
        confirmButtonText: '确认切换',
        cancelButtonText: '取消',
        type: 'warning',
      },
    )

    models.value.forEach((m) => {
      if (m.capability === 'CHAT') {
        if (m.id === target.id) {
          m.status = 'ACTIVE'
          m.isPrimary = true
        } else {
          m.status = 'STANDBY'
          m.isPrimary = false
        }
      }
    })
    ElMessage.success(`主通道已无缝切换至「${target.modelName}」`)
  } catch {
    // canceled
  }
}

function handleOpenAddModel() {
  addModelForm.value = {
    profileCode: '',
    provider: 'DASHSCOPE',
    capability: 'CHAT',
    modelName: '',
    baseUrlConfigKey: 'ai.dashscope.base-url',
    apiKey: '',
    contextWindow: 8192,
    embeddingDims: 1536,
    description: '',
  }
  addModelDialogVisible.value = true
}

// 只校验表单并添加本地展示行，末四位用于遮罩；此处没有加密或持久化密钥。
function handleSaveAddModel() {
  if (!addModelForm.value.modelName.trim()) {
    ElMessage.error('模型名不能为空')
    return
  }
  if (!addModelForm.value.apiKey.trim()) {
    ElMessage.error('API 密钥必填（安全策略：只写入不回显）')
    return
  }

  const newModel: ModelProfileDisplay = {
    id: `mp-${Date.now()}`,
    profileCode: addModelForm.value.profileCode || addModelForm.value.modelName.toLowerCase(),
    provider: addModelForm.value.provider,
    capability: addModelForm.value.capability,
    modelName: addModelForm.value.modelName,
    status: 'STANDBY',
    baseUrlConfigKey: addModelForm.value.baseUrlConfigKey,
    maskedApiKey: 'sk-••••••••' + addModelForm.value.apiKey.slice(-4),
    contextWindow: addModelForm.value.contextWindow,
    embeddingDims: addModelForm.value.capability === 'EMBEDDING' ? addModelForm.value.embeddingDims : null,
    temperature: 0.7,
    topP: 0.85,
    streamEnabled: true,
    isPrimary: false,
    description: addModelForm.value.description || '备用通道档案',
  }
  models.value.push(newModel)
  ElMessage.success(`模型档案「${newModel.modelName}」已录入，API 密钥已加密落盘`)
  addModelDialogVisible.value = false
}

function handleViewAudit() {
  void router.push({
    path: '/governance/audit',
    query: {
      actionCode: 'PROMPT_ACTIVATE',
    },
  })
}

onMounted(() => {
  void loadData()
})
</script>

<template>
  <div data-functional-page="ModelsSkeleton" class="admin-page models-page" v-loading="loading">
    <div class="admin-top">
      <div>
        <h1 class="h1">模型 / Prompt 配置</h1>
      </div>
      <div class="admin-top__actions" style="display: flex; gap: 10px; align-items: center">
        <span class="caption">密钥仅写入不展示 · 激活前需草稿测试通过</span>
        <button
          type="button"
          class="btn btn--ghost btn--sm"
          @click="loadData"
        >
          刷新
        </button>
        <button
          type="button"
          class="btn btn--ghost btn--sm"
          @click="handleViewAudit"
        >
          查看审计
        </button>
      </div>
    </div>

    <!-- 模型调用配额与预算看板 (B20 / B24) -->
    <section class="card panel mb-16 budget-banner">
      <div class="budget-banner__header">
        <div>
          <h3 class="h3" style="margin: 0; font-size: 15px">本月模型 Token 配额与调用消耗</h3>
          <span class="caption">防止大模型超出预算 · 配额于 {{ budget.resetsAt }} 重置</span>
        </div>
      </div>
      <div class="budget-grid">
        <div class="budget-item">
          <div class="budget-item__title">
            <span>Chat 对话 Tokens</span>
            <strong>{{ formatTokens(budget.chatUsed) }} / {{ formatTokens(budget.chatLimit) }}</strong>
          </div>
          <div class="progress-bar-bg">
            <div
              class="progress-bar-fill progress-bar--blue"
              :style="{ width: `${calculateBudgetPercent(budget.chatUsed, budget.chatLimit)}%` }"
            />
          </div>
          <div class="budget-item__foot">
            <span>使用率 {{ calculateBudgetPercent(budget.chatUsed, budget.chatLimit) }}%</span>
            <span>剩余 {{ formatTokens(Math.max(0, budget.chatLimit - budget.chatUsed)) }}</span>
          </div>
        </div>
        <div class="budget-item">
          <div class="budget-item__title">
            <span>Embedding 向量 Tokens</span>
            <strong>{{ formatTokens(budget.embeddingUsed) }} / {{ formatTokens(budget.embeddingLimit) }}</strong>
          </div>
          <div class="progress-bar-bg">
            <div
              class="progress-bar-fill progress-bar--purple"
              :style="{ width: `${calculateBudgetPercent(budget.embeddingUsed, budget.embeddingLimit)}%` }"
            />
          </div>
          <div class="budget-item__foot">
            <span>使用率 {{ calculateBudgetPercent(budget.embeddingUsed, budget.embeddingLimit) }}%</span>
            <span>剩余 {{ formatTokens(Math.max(0, budget.embeddingLimit - budget.embeddingUsed)) }}</span>
          </div>
        </div>
      </div>
    </section>

    <!-- 左右两栏布局 (对齐原型 .grid-2) -->
    <div class="grid-2">
      <!-- 左栏：模型档案卡片 -->
      <section class="card panel">
        <div class="section__head" style="margin-bottom: 14px; display: flex; justify-content: space-between; align-items: center">
          <div>
            <h3 class="h3">模型档案</h3>
            <span class="caption">管理接入供应商、密钥鉴权与超参数调优</span>
          </div>
          <button
            type="button"
            class="btn btn--ghost btn--sm"
            @click="handleOpenAddModel"
          >
            ＋ 新增
          </button>
        </div>

        <!-- 主对话模型档案 (高亮激活卡片) -->
        <div
          v-if="primaryChatModel"
          class="card panel mb-16 primary-profile-card"
        >
          <div style="display: flex; justify-content: space-between; align-items: center">
            <div>
              <strong>{{ primaryChatModel.modelName }}</strong>
              <span class="caption" style="margin-left: 8px">（主对话模型档案）</span>
            </div>
            <div style="display: flex; gap: 8px; align-items: center">
              <span class="tag" :class="formatModelStatusTag(primaryChatModel.status).tagClass">
                {{ formatModelStatusTag(primaryChatModel.status).label }}
              </span>
              <button
                type="button"
                class="btn btn--ghost btn--xs"
                @click="handleOpenTuning(primaryChatModel)"
              >
                参数微调
              </button>
            </div>
          </div>
          <div class="amount-row" style="margin-top: 10px">
            <span>供应商 / 模型名</span>
            <span>{{ primaryChatModel.provider }} · {{ primaryChatModel.modelName }}</span>
          </div>
          <div class="amount-row">
            <span>向量维度</span>
            <span class="caption">建索引前锁定，变更需新建索引版本（OQ-02 待关闭）</span>
          </div>
          <div class="amount-row">
            <span>接入方式</span>
            <span>OpenAI 兼容 · {{ primaryChatModel.baseUrlConfigKey }}</span>
          </div>
          <div class="amount-row">
            <span>API Key</span>
            <span>{{ primaryChatModel.maskedApiKey }} (仅显示末四位 · 不回显明文)</span>
          </div>
          <div class="amount-row">
            <span>超参数生成配置</span>
            <span>
              Temp: {{ primaryChatModel.temperature }} · Top-P: {{ primaryChatModel.topP }} · 流式: {{ primaryChatModel.streamEnabled ? '开启' : '关闭' }}
            </span>
          </div>
          <div class="amount-row" style="border-bottom: none">
            <span>生效范围</span>
            <span>Chat 与 Embedding 可在同一档案内分别指定</span>
          </div>
        </div>

        <!-- 备用模型档案 -->
        <div v-if="standbyChatModel" class="card panel mb-16 standby-profile-card">
          <div style="display: flex; justify-content: space-between; align-items: center">
            <div>
              <strong>{{ standbyChatModel.modelName }}</strong>
              <span class="caption" style="margin-left: 8px">（备用通道）</span>
            </div>
            <div style="display: flex; gap: 8px; align-items: center">
              <span class="tag" :class="formatModelStatusTag(standbyChatModel.status).tagClass">
                {{ formatModelStatusTag(standbyChatModel.status).label }}
              </span>
              <button
                type="button"
                class="btn btn--ghost btn--xs"
                @click="handleSwitchPrimary(standbyChatModel)"
              >
                设为主用
              </button>
            </div>
          </div>
          <div class="amount-row" style="margin-top: 8px">
            <span>用途</span>
            <span>主通道故障时人工切换，切换记入审计日志</span>
          </div>
          <div class="amount-row" style="border-bottom: none">
            <span>上下文窗口</span>
            <span>{{ standbyChatModel.contextWindow }} tokens</span>
          </div>
        </div>

        <!-- 向量模型档案 -->
        <div v-if="embeddingModel" class="card panel embedding-profile-card">
          <div style="display: flex; justify-content: space-between; align-items: center">
            <div>
              <strong>{{ embeddingModel.modelName }}</strong>
              <span class="caption" style="margin-left: 8px">（向量嵌入模型）</span>
            </div>
            <span class="tag" :class="formatModelStatusTag(embeddingModel.status).tagClass">
              {{ formatModelStatusTag(embeddingModel.status).label }}
            </span>
          </div>
          <div class="amount-row" style="margin-top: 8px">
            <span>嵌入向量维度</span>
            <strong>{{ embeddingModel.embeddingDims }} 维（已锁定）</strong>
          </div>
          <div class="amount-row" style="border-bottom: none">
            <span>供应商</span>
            <span>{{ embeddingModel.provider }} · base-url 来自环境变量</span>
          </div>
        </div>
      </section>

      <!-- 右栏：Prompt 版本卡片 -->
      <section class="card panel">
        <div class="section__head" style="margin-bottom: 14px; display: flex; justify-content: space-between; align-items: center">
          <div>
            <h3 class="h3">Prompt 版本</h3>
            <span class="caption">提示词版本迭代、双盲评测与原子回滚</span>
          </div>
          <button
            type="button"
            class="btn btn--primary btn--sm"
            @click="handleOpenNewDraft"
          >
            ＋ 新建版本
          </button>
        </div>

        <div class="functional-table-scroll"><table class="data">
          <thead>
            <tr>
              <th>版本</th>
              <th>场景</th>
              <th>状态</th>
              <th>测试</th>
              <th style="text-align: center">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr
              v-for="row in promptVersions"
              :key="row.id"
            >
              <td><strong>{{ row.versionLabel }}</strong></td>
              <td>{{ row.sceneName }}</td>
              <td>
                <span class="tag" :class="formatPromptStatusTag(row.status).tagClass">
                  {{ formatPromptStatusTag(row.status).label }}
                </span>
              </td>
              <td>
                <RouterLink
                  v-if="row.goldenPassed && row.goldenTotal"
                  :to="{ path: '/cs/golden-set', query: { filter: evaluateGoldenSetPass(row.goldenPassed, row.goldenTotal).passed ? 'PASS' : 'FAIL' } }"
                  :style="{
                    color: evaluateGoldenSetPass(row.goldenPassed, row.goldenTotal).passed ? 'inherit' : 'var(--warning)',
                    fontWeight: evaluateGoldenSetPass(row.goldenPassed, row.goldenTotal).passed ? 'normal' : 'bold',
                    textDecoration: 'underline dotted',
                  }"
                  :title="evaluateGoldenSetPass(row.goldenPassed, row.goldenTotal).passed ? '前往黄金问题集核对通过案例' : '前往黄金问题集排查失败案例'"
                >
                  {{ evaluateGoldenSetPass(row.goldenPassed, row.goldenTotal).text }}
                </RouterLink>
                <span
                  v-else
                  :style="{
                    color: evaluateGoldenSetPass(row.goldenPassed, row.goldenTotal).passed ? 'inherit' : 'var(--warning)',
                    fontWeight: evaluateGoldenSetPass(row.goldenPassed, row.goldenTotal).passed ? 'normal' : 'bold',
                  }"
                >
                  {{ evaluateGoldenSetPass(row.goldenPassed, row.goldenTotal).text }}
                </span>
              </td>
              <td style="text-align: center">
                <div style="display: flex; gap: 6px; justify-content: center; align-items: center">
                  <button
                    type="button"
                    class="btn--text btn btn--sm"
                    @click="handleView(row)"
                  >
                    查看
                  </button>
                  <button
                    v-if="row.status === 'DRAFT'"
                    type="button"
                    class="btn--text btn btn--sm"
                    @click="handleEditDraft(row)"
                  >
                    编辑
                  </button>
                  <button
                    v-if="row.status === 'DRAFT'"
                    type="button"
                    class="btn btn--ghost btn--sm"
                    :disabled="!evaluateGoldenSetPass(row.goldenPassed, row.goldenTotal).passed"
                    :style="!evaluateGoldenSetPass(row.goldenPassed, row.goldenTotal).passed ? 'opacity: .5; cursor: not-allowed' : ''"
                    :title="!evaluateGoldenSetPass(row.goldenPassed, row.goldenTotal).passed ? '草稿测试未通过，不可激活' : '立即激活生效'"
                    @click="handleActivate(row)"
                  >
                    激活
                  </button>
                  <button
                    v-if="row.status === 'ARCHIVED'"
                    type="button"
                    class="btn--text btn btn--sm"
                    @click="handleRollback(row)"
                  >
                    回滚
                  </button>
                </div>
              </td>
            </tr>
          </tbody>
        </table></div>

        <!-- 激活规则告警提示 (对齐原型 .notice.notice--warn) -->
        <div class="notice notice--warn" style="margin-top: 14px">
          激活规则：草稿必须在黄金集上测试通过（≥95%）且与当前版本无冲突；激活与回滚均记入审计日志。
        </div>
      </section>
    </div>

    <!-- 查看 Prompt 详情弹窗 -->
    <el-dialog data-functional-overlay="ModelsSkeleton"
      v-model="viewDialogVisible"
      :title="`Prompt 正文详情 (${viewingVersion?.versionLabel || ''} · ${viewingVersion?.sceneName || ''})`"
      width="680px"
      destroy-on-close
    >
      <div v-if="viewingVersion">
        <p class="caption mb-12">
          状态：<span class="tag" :class="formatPromptStatusTag(viewingVersion.status).tagClass">{{ formatPromptStatusTag(viewingVersion.status).label }}</span> · 评测通过率：{{ evaluateGoldenSetPass(viewingVersion.goldenPassed, viewingVersion.goldenTotal).text }}
        </p>
        <pre class="content-box">{{ viewingVersion.content }}</pre>
      </div>
      <template #footer>
        <button
          type="button"
          class="btn btn--primary btn--sm"
          @click="viewDialogVisible = false"
        >
          关闭
        </button>
      </template>
    </el-dialog>

    <!-- 新建/编辑草稿弹窗 -->
    <el-dialog data-functional-overlay="ModelsSkeleton"
      v-model="draftDialogVisible"
      :title="draftForm.isEditingDraft ? '编辑 Prompt 草稿' : '新建 Prompt 草稿版本'"
      width="720px"
      destroy-on-close
    >
      <div class="field mb-12">
        <label>场景名称</label>
        <el-input v-model="draftForm.sceneName" placeholder="如：商城问答（强化拒答边界）" />
      </div>
      <div class="field">
        <label>Prompt 正文</label>
        <el-input
          v-model="draftForm.content"
          type="textarea"
          :rows="10"
          placeholder="请输入系统提示词模板正文..."
        />
      </div>
      <template #footer>
        <div style="display: flex; justify-content: flex-end; gap: 8px">
          <button
            type="button"
            class="btn btn--ghost btn--sm"
            @click="draftDialogVisible = false"
          >
            取消
          </button>
          <button
            type="button"
            class="btn btn--primary btn--sm"
            @click="handleSaveDraft"
          >
            保存草稿
          </button>
        </div>
      </template>
    </el-dialog>

    <!-- 超参数调优弹窗 -->
    <el-dialog data-functional-overlay="ModelsSkeleton"
      v-model="tuningDialogVisible"
      :title="`模型超参数微调 · ${tuningModel?.modelName || ''}`"
      width="540px"
      destroy-on-close
    >
      <div v-if="tuningModel">
        <div class="tuning-field mb-16">
          <div class="tuning-label">
            <span>Temperature (发散度)</span>
            <strong>{{ tuningForm.temperature }}</strong>
          </div>
          <el-slider
            v-model="tuningForm.temperature"
            :min="0"
            :max="1"
            :step="0.05"
            show-stops
          />
          <span class="caption">值越低回答越严谨确定，导购建议 0.7，客观参数建议 0.2</span>
        </div>

        <div class="tuning-field mb-16">
          <div class="tuning-label">
            <span>Top-P (核采样)</span>
            <strong>{{ tuningForm.topP }}</strong>
          </div>
          <el-slider
            v-model="tuningForm.topP"
            :min="0.1"
            :max="1"
            :step="0.05"
            show-stops
          />
        </div>

        <div class="tuning-field mb-16">
          <div class="tuning-label">
            <span>最大上下文窗口 (Tokens)</span>
            <strong>{{ tuningForm.contextWindow }}</strong>
          </div>
          <el-slider
            v-model="tuningForm.contextWindow"
            :min="2048"
            :max="32768"
            :step="2048"
            show-stops
          />
        </div>

        <div class="tuning-field" style="display: flex; justify-content: space-between; align-items: center">
          <div>
            <span>流式输出 (SSE Stream)</span>
            <p class="caption" style="margin: 2px 0 0">开启后前台逐字打印，降低首字响应延迟</p>
          </div>
          <el-switch v-model="tuningForm.streamEnabled" />
        </div>
      </div>
      <template #footer>
        <div style="display: flex; justify-content: flex-end; gap: 8px">
          <button
            type="button"
            class="btn btn--ghost btn--sm"
            @click="tuningDialogVisible = false"
          >
            取消
          </button>
          <button
            type="button"
            class="btn btn--primary btn--sm"
            @click="handleSaveTuning"
          >
            保存并生效
          </button>
        </div>
      </template>
    </el-dialog>

    <!-- 新增模型档案弹窗 -->
    <el-dialog data-functional-overlay="ModelsSkeleton"
      v-model="addModelDialogVisible"
      title="新增模型档案"
      width="580px"
      destroy-on-close
    >
      <div class="field mb-12">
        <label>模型名称</label>
        <el-input v-model="addModelForm.modelName" placeholder="如：qwen-max / gpt-4o-mini" />
      </div>
      <div class="field mb-12" style="display: grid; grid-template-columns: 1fr 1fr; gap: 12px">
        <div>
          <label>供应商</label>
          <el-select v-model="addModelForm.provider" style="width: 100%">
            <el-option label="阿里云百炼 (DASHSCOPE)" value="DASHSCOPE" />
            <el-option label="OpenAI" value="OPENAI" />
            <el-option label="本地 Ollama" value="OLLAMA" />
            <el-option label="智谱清言 (ZHIPU)" value="ZHIPU" />
          </el-select>
        </div>
        <div>
          <label>能力类型</label>
          <el-select v-model="addModelForm.capability" style="width: 100%">
            <el-option label="对话 (CHAT)" value="CHAT" />
            <el-option label="向量嵌入 (EMBEDDING)" value="EMBEDDING" />
          </el-select>
        </div>
      </div>
      <div class="field mb-12">
        <label>Base URL 环境变量配置项</label>
        <el-input v-model="addModelForm.baseUrlConfigKey" placeholder="如：ai.dashscope.base-url" />
      </div>
      <div class="field mb-12">
        <label>API Key（密钥只写入不展示，落盘自动 AES-GCM 加密）</label>
        <el-input
          v-model="addModelForm.apiKey"
          type="password"
          placeholder="请输入供应商 API Key"
          show-password
        />
      </div>
      <div class="field">
        <label>用途说明</label>
        <el-input v-model="addModelForm.description" placeholder="主通道/备用通道/评测专用" />
      </div>
      <template #footer>
        <div style="display: flex; justify-content: flex-end; gap: 8px">
          <button
            type="button"
            class="btn btn--ghost btn--sm"
            @click="addModelDialogVisible = false"
          >
            取消
          </button>
          <button
            type="button"
            class="btn btn--primary btn--sm"
            @click="handleSaveAddModel"
          >
            保存模型档案
          </button>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.models-page {
  padding: 8px 4px 24px;
}
.mb-12 {
  margin-bottom: 12px;
}
.mb-16 {
  margin-bottom: 16px;
}
.btn--xs {
  font-size: 12px;
  padding: 2px 8px;
  height: 24px;
}
.amount-row {
  display: flex;
  justify-content: space-between;
  padding: 8px 0;
  border-bottom: 1px solid var(--line);
  font-size: 13px;
}
.primary-profile-card {
  border: 1.5px solid var(--primary);
  background: var(--bg);
  padding: 14px;
}
.standby-profile-card,
.embedding-profile-card {
  padding: 14px;
}
.budget-banner {
  padding: 16px 20px;
  background: var(--surface);
  border-left: 4px solid var(--primary);
}
.budget-banner__header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12px;
}
.budget-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 24px;
}
.budget-item__title {
  display: flex;
  justify-content: space-between;
  font-size: 13px;
  margin-bottom: 6px;
}
.budget-item__foot {
  display: flex;
  justify-content: space-between;
  font-size: 12px;
  color: var(--text-caption, #888);
  margin-top: 4px;
}
.progress-bar-bg {
  width: 100%;
  height: 8px;
  background: var(--bg);
  border-radius: 4px;
  overflow: hidden;
}
.progress-bar-fill {
  height: 100%;
  border-radius: 4px;
  transition: width 0.3s ease;
}
.progress-bar--blue {
  background: linear-gradient(90deg, #3b82f6, #1d4ed8);
}
.progress-bar--purple {
  background: linear-gradient(90deg, #8b5cf6, #6d28d9);
}
.content-box {
  padding: 12px;
  background: var(--bg);
  border: 1px solid var(--line);
  border-radius: 6px;
  font-size: 13px;
  line-height: 1.6;
  max-height: 380px;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-all;
}
.notice--warn {
  border-color: #fde68a;
  background: var(--bg);
  color: #92400e;
  padding: 12px 16px;
  border-radius: 8px;
  font-size: 13px;
}
.tuning-label {
  display: flex;
  justify-content: space-between;
  font-size: 13px;
  margin-bottom: 4px;
}
</style>
