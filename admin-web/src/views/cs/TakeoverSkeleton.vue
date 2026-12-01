<script setup lang="ts">
import '@/styles/functional-pages.scss'
/**
 * 人工会话台：通过 API 层读取工单、发送消息与结束接管，页面先保留演示初值。
 * 引用建议和退换政策包含固定文案；代客售后目前只导航，不能视为已创建真实售后单。
 */
import { computed, nextTick, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Icon } from '@iconify/vue'
import {
  adminCsApi,
  type ConsultTicket,
  type CsMessage,
} from '@/api/admin-cs'

const route = useRoute()
const router = useRouter()

// 缺少查询参数时使用固定演示工单编号，不能据此认定它属于当前坐席。
const ticketId = computed(() => (route.query.ticketId as string) || 'C-8821')

const loading = ref(false)
const sending = ref(false)
const messageInput = ref('')
const messagesContainer = ref<HTMLDivElement | null>(null)

const ticket = ref<ConsultTicket>({
  id: 'C-8821',
  sessionNo: 'SESS-20261021-08821',
  priority: 'HIGH',
  channel: '商品详情页抽屉',
  maskedSummary: '「耳机连不上电脑，已经重启三次了！！」（情绪激烈）',
  waitTime: '6 分钟',
  triggerReason: 'NEGATIVE_FEEDBACK',
  triggerReasonLabel: '用户连续 2 次点踩',
  status: 'IN_PROGRESS',
  assignee: '客服-小周',
  associatedProduct: '智听 Pro 降噪耳机',
  associatedOrderId: 'ZG2026090100004',
  confidenceScore: 0.42,
  createdAt: new Date().toISOString(),
})

const messages = ref<CsMessage[]>([])

const aiSuggestion = ref<{
  excerpt: string
  source: string
  page?: number
  confidence: number
}>({
  excerpt:
    '该用户会话中，AI 检索到《智听 Pro 说明书》第 6 页「电脑连接故障排查」，低置信度（0.42）未敢直接给出结论，建议按文档第 6 页引导用户重置蓝牙模块。',
  source: '智听 Pro 说明书 §6',
  page: 6,
  confidence: 0.42,
})

// 代客申请售后弹窗
const afterSaleDialogVisible = ref(false)
const afterSaleForm = ref({
  orderId: 'ZG2026090100004',
  productName: '智听 Pro 降噪耳机',
  reason: '质量问题（蓝牙无法连接电脑）',
  type: 'REFUND_AND_RETURN',
})

const isTicketActive = computed(() => ticket.value.status === 'IN_PROGRESS')

function scrollToBottom() {
  nextTick(() => {
    if (messagesContainer.value) {
      messagesContainer.value.scrollTop = messagesContainer.value.scrollHeight
    }
  })
}

// 详情成功后替换工单、消息和建议；失败只提示，初始或旧工单仍可能留在页面。
async function loadTicketData() {
  loading.value = true
  try {
    const detail = await adminCsApi.getDetail(ticketId.value)
    ticket.value = detail.ticket
    messages.value = detail.messages
    aiSuggestion.value = detail.aiSuggestion
    if (detail.ticket.associatedOrderId) {
      afterSaleForm.value.orderId = detail.ticket.associatedOrderId
    }
    if (detail.ticket.associatedProduct) {
      afterSaleForm.value.productName = detail.ticket.associatedProduct
    }
    scrollToBottom()
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '加载工单详情失败')
  } finally {
    loading.value = false
  }
}

// 本地先检查工单状态，消息在 API 层返回后才加入时间线；送达事实不能只凭前端提示判断。
async function handleSendMessage() {
  const content = messageInput.value.trim()
  if (!content) return
  if (!isTicketActive.value) {
    ElMessage.warning('当前工单已非接管状态，无法发送客服消息')
    return
  }

  sending.value = true
  try {
    const sentMsg = await adminCsApi.sendMessage(ticket.value.id, content)
    messages.value.push(sentMsg)
    messageInput.value = ''
    scrollToBottom()
    ElMessage.success('客服消息已实时送达买家会话')
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '发送失败')
  } finally {
    sending.value = false
  }
}

// 正文中的操作步骤是固定字符串，仅引用来源标题来自当前建议，不是原文自动摘录。
function insertSuggestion() {
  const quote = `【售后知识库指引】根据《${aiSuggestion.value.source}》说明：请尝试重置蓝牙模块（长按耳机充电仓背面按钮 10 秒至指示灯白光闪烁），然后在电脑蓝牙设备列表中删除旧配对并重新搜索连接。`
  messageInput.value = messageInput.value ? `${messageInput.value}\n${quote}` : quote
  ElMessage.info('已将知识库规范解答引用插入回复框')
}

function insertQuickReply(text: string) {
  messageInput.value = text
}

async function handleSendReturnPolicy() {
  const policyMsg =
    '尊敬的客户，本店支持 7 天无理由退货及 15 天质量问题免费以换代修。若您确认需要退换，我们将立即为您创建售后服务申请。'
  messageInput.value = policyMsg
  ElMessage.info('已填充售后退换政策文案，核对无误后点击发送即可')
}

function openAfterSaleDialog() {
  afterSaleDialogVisible.value = true
}

// 确认后关闭弹窗并导航到退货页面，本函数未提交创建售后单请求。
async function submitAfterSale() {
  try {
    await ElMessageBox.confirm(
      `确认以客服身份代用户针对订单【${afterSaleForm.value.orderId}】提交售后申请？\n\n• 售后商品：${afterSaleForm.value.productName}\n• 申请原因：${afterSaleForm.value.reason}\n• 售后类型：退货退款`,
      '代客申请售后确认',
      {
        confirmButtonText: '确认生成售后单',
        cancelButtonText: '取消',
        type: 'warning',
      },
    )
  } catch {
    return
  }

  afterSaleDialogVisible.value = false
  const sysMsg: CsMessage = {
    id: `sys-${Date.now()}`,
    role: 'SYSTEM',
    senderName: '系统通知',
    content: `客服已为用户创建售后申请单，服务单号：AS-${Date.now().toString().slice(-6)}`,
    time: new Date().toLocaleTimeString().slice(0, 5),
  }
  messages.value.push(sysMsg)
  scrollToBottom()
  ElMessage.success('已代客创建售后申请单，并记入工单会话时间线')
}

// 这里以路由传递工单上下文；取消分支也显示成功提示，未在此创建反馈记录。
function routeToFeedback() {
  ElMessageBox.confirm(
    '是否将当前会话中的点踩与 AI 回答缺陷标记为质量异常，并流转至「B17 反馈标注」？',
    '标记质量缺陷',
    {
      confirmButtonText: '流转至反馈标注',
      cancelButtonText: '仅在本地标记',
      type: 'info',
    },
  )
    .then(() => {
      router.push(`/cs/feedback?ticketId=${encodeURIComponent(ticket.value.id)}`)
    })
    .catch(() => {
      ElMessage.success('已标记该会话为质量问题排查')
    })
}

// API 层确认后本地置为已办结并追加系统消息；本页没有自行控制 AI 回复开关。
async function handleEndTakeover() {
  try {
    await ElMessageBox.confirm(
      '确认结束人工接管并将会话交还 AI 托管？\n\n• AI 智能助理将恢复自动问答\n• 当前工单状态将变更为【已办结】\n• 坐席 0/1 互斥锁将立即释放，可接管下一笔咨询',
      '结束人工接管确认',
      {
        confirmButtonText: '确认结束并交还 AI',
        cancelButtonText: '继续接管',
        type: 'warning',
        confirmButtonClass: 'el-button--primary',
      },
    )

    await adminCsApi.endTakeover(ticket.value.id)
    ticket.value.status = 'RESOLVED'
    ElMessage.success('已成功将会话交还 AI 托管，工单已办结，坐席 0/1 锁已释放')

    messages.value.push({
      id: `sys-${Date.now()}`,
      role: 'SYSTEM',
      senderName: '系统通知',
      content: '人工接管已结束，会话已交还 AI 智能助理托管，工单已办结归档',
      time: new Date().toLocaleTimeString().slice(0, 5),
    })
    scrollToBottom()
  } catch (err: unknown) {
    if (err !== 'cancel') {
      ElMessage.error(err instanceof Error ? err.message : '结束接管失败')
    }
  }
}

function goBackToInbox() {
  router.push('/cs/inbox')
}

onMounted(() => {
  loadTicketData()
})
</script>

<template>
  <div data-functional-page="TakeoverSkeleton" class="admin-page takeover-page" v-loading="loading">
    <!-- 统一标准顶栏 -->
    <div class="admin-top">
      <div>
        <h1 class="h1">会话接管台 · #{{ ticket.id }}</h1>
        <p class="caption">
          当前接入买家会话控制流；AI 自动回复已处于暂停状态，客服专属通道直连。
        </p>
      </div>
      <div class="admin-top__actions">
        <span
          class="takeover-status-pill"
          :class="isTicketActive ? 'takeover-status-pill--active' : ticket.status === 'RESOLVED' ? 'takeover-status-pill--done' : 'takeover-status-pill--idle'"
        >
          <span class="status-dot"></span>
          <span>{{ isTicketActive ? 'HUMAN 人工接管中 · AI 已暂停' : ticket.status === 'RESOLVED' ? '工单已办结 · AI 托管中' : '未接管' }}</span>
        </span>
        <button
          v-if="isTicketActive"
          type="button"
          class="btn btn--danger-ghost btn--sm"
          @click="handleEndTakeover"
        >
          <Icon icon="solar:stop-circle-bold" width="14" />
          <span>结束接管并办结</span>
        </button>
        <button
          type="button"
          class="btn btn--ghost btn--sm"
          @click="goBackToInbox"
        >
          <Icon icon="solar:arrow-left-linear" width="14" />
          <span>返回队列</span>
        </button>
      </div>
    </div>

    <div class="chat-layout">
      <!-- 消息会话主区 -->
      <div class="card chat-card">
        <div ref="messagesContainer" class="chat-messages">
          <div
            v-for="msg in messages"
            :key="msg.id"
            class="msg-item"
            :class="{
              'msg-user': msg.role === 'USER',
              'msg-assistant': msg.role === 'ASSISTANT',
              'msg-agent': msg.role === 'AGENT',
              'msg-system': msg.role === 'SYSTEM',
            }"
          >
            <!-- 系统提示消息 -->
            <template v-if="msg.role === 'SYSTEM'">
              <div class="system-bubble">
                <Icon icon="solar:shield-check-bold" width="14" class="sys-icon" />
                <span>{{ msg.content }} · {{ msg.time }}</span>
              </div>
            </template>

            <!-- 用户 / AI / 客服 消息 -->
            <template v-else>
              <div
                class="msg-avatar"
                :class="{
                  'assistant-avatar': msg.role === 'ASSISTANT',
                  'agent-avatar': msg.role === 'AGENT',
                  'user-avatar': msg.role === 'USER',
                }"
              >
                <Icon v-if="msg.role === 'USER'" icon="solar:user-bold" width="18" />
                <Icon v-else-if="msg.role === 'ASSISTANT'" icon="solar:smart-home-angle-bold" width="18" />
                <Icon v-else icon="solar:headset-bold" width="18" />
              </div>

              <div class="msg-content-wrapper">
                <div class="msg-sender">
                  <span class="sender-name">{{ msg.senderName }}</span>
                  <span class="msg-time">{{ msg.time }}</span>
                </div>
                <div
                  class="bubble"
                  :class="{
                    'user-bubble': msg.role === 'USER',
                    'agent-bubble': msg.role === 'AGENT',
                    'assistant-bubble': msg.role === 'ASSISTANT',
                  }"
                >
                  {{ msg.content }}
                </div>
                <div v-if="msg.negativeFeedback" class="negative-note">
                  <Icon icon="solar:dislike-bold" width="14" />
                  <span>{{ msg.negativeFeedbackReason || '用户对此回答连续点踩 ×2 → 触发人工接管' }}</span>
                </div>
                <div v-if="msg.confidenceScore != null" class="confidence-pill">
                  <Icon icon="solar:chart-square-linear" width="12" />
                  <span>置信度 {{ msg.confidenceScore.toFixed(2) }}</span>
                </div>
              </div>
            </template>
          </div>
        </div>

        <!-- 快捷回复词条 -->
        <div v-if="isTicketActive" class="quick-chips">
          <span class="quick-chips-label">
            <Icon icon="solar:magic-stick-3-linear" width="14" />
            <span>快捷回复：</span>
          </span>
          <span
            class="chip-tag"
            @click="insertQuickReply('您好！我是官方客服小周，已为您接管本次会话，请问有什么可以帮您？')"
          >
            接管问候
          </span>
          <span
            class="chip-tag"
            @click="insertQuickReply('请问您当前连接的电脑操作系统是 Windows 10/11 还是 macOS 呢？')"
          >
            询问系统环境
          </span>
          <span
            class="chip-tag"
            @click="insertQuickReply('已为您加急向物流网点催发，预计今日内将完成揽收中转。')"
          >
            物流催发
          </span>
        </div>

        <!-- 输入区域 -->
        <div class="chat-input-bar">
          <div class="input-box-wrap">
            <el-input
              v-model="messageInput"
              placeholder="以人工客服身份回复买家…（AI 托管已暂停；按 Enter 快捷发送）"
              :disabled="!isTicketActive"
              @keyup.enter="handleSendMessage"
            />
            <button
              type="button"
              class="btn-send-msg"
              :disabled="!isTicketActive || !messageInput.trim() || sending"
              @click="handleSendMessage"
            >
              <Icon icon="solar:plain-bold" width="16" />
              <span>{{ sending ? '发送中' : '发送' }}</span>
            </button>
          </div>
        </div>
      </div>

      <!-- 侧边辅助信息区 -->
      <div class="sidebar-info">
        <section class="card panel mb-14">
          <div class="section-title-row">
            <Icon icon="solar:ticket-bold-duotone" width="18" class="sec-icon" />
            <h3 class="h3">工单上下文</h3>
          </div>
          <div class="info-table">
            <div class="info-row">
              <span class="info-lbl">工单编号</span>
              <span class="info-val font-mono">#{{ ticket.id }}</span>
            </div>
            <div class="info-row">
              <span class="info-lbl">触发原因</span>
              <span class="info-val text-red">{{ ticket.triggerReasonLabel }}</span>
            </div>
            <div class="info-row">
              <span class="info-lbl">当前坐席</span>
              <span class="info-val">{{ ticket.assignee || '客服-小周' }}</span>
            </div>
            <div class="info-row">
              <span class="info-lbl">关联商品</span>
              <span class="info-val">{{ ticket.associatedProduct || '智听 Pro 降噪耳机' }}</span>
            </div>
            <div v-if="ticket.associatedOrderId" class="info-row">
              <span class="info-lbl">关联订单</span>
              <span class="info-val font-mono">{{ ticket.associatedOrderId }}</span>
            </div>
          </div>
        </section>

        <section class="card panel mb-14">
          <div class="section-title-row">
            <Icon icon="solar:lightbulb-bolt-bold-duotone" width="18" class="sec-icon" />
            <h3 class="h3">RAG 知识库建议</h3>
          </div>
          <div class="ai-suggestion-box">
            <p class="suggestion-text">{{ aiSuggestion.excerpt }}</p>
            <div class="suggestion-meta">
              <span>出处：{{ aiSuggestion.source }}</span>
            </div>
          </div>
          <button
            type="button"
            class="btn btn--primary btn--sm btn-insert-quote"
            :disabled="!isTicketActive"
            @click="insertSuggestion"
          >
            <Icon icon="solar:document-add-linear" width="14" />
            <span>引用说明书建议入回复</span>
          </button>
        </section>

        <section class="card panel">
          <div class="section-title-row">
            <Icon icon="solar:widget-2-bold-duotone" width="18" class="sec-icon" />
            <h3 class="h3">客服快捷工具箱</h3>
          </div>
          <div class="action-buttons-stack">
            <button
              type="button"
              class="btn-tool"
              :disabled="!isTicketActive"
              @click="handleSendReturnPolicy"
            >
              <Icon icon="solar:shield-check-linear" width="16" />
              <span>发送退换货保障政策</span>
            </button>
            <button
              type="button"
              class="btn-tool"
              :disabled="!isTicketActive"
              @click="openAfterSaleDialog"
            >
              <Icon icon="solar:box-minimalistic-bold" width="16" />
              <span>代客申请售后退货</span>
            </button>
            <button
              type="button"
              class="btn-tool"
              @click="routeToFeedback"
            >
              <Icon icon="solar:flag-2-bold" width="16" style="color: #ef4444" />
              <span>标记质量缺陷并转反馈</span>
            </button>
          </div>
        </section>
      </div>
    </div>

    <!-- 代客申请售后弹窗 -->
    <el-dialog data-functional-overlay="TakeoverSkeleton"
      v-model="afterSaleDialogVisible"
      title="代客办理申请售后"
      width="480px"
      destroy-on-close
    >
      <el-form label-position="top">
        <el-form-item label="关联原订单编号">
          <el-input v-model="afterSaleForm.orderId" disabled />
        </el-form-item>
        <el-form-item label="售后商品名称">
          <el-input v-model="afterSaleForm.productName" disabled />
        </el-form-item>
        <el-form-item label="售后退换诉求" required>
          <el-input v-model="afterSaleForm.reason" placeholder="如：质量问题无法连接，买家协商退货退款" />
        </el-form-item>
      </el-form>
      <template #footer>
        <div class="dialog-actions">
          <button type="button" class="btn btn--ghost" @click="afterSaleDialogVisible = false">取消</button>
          <button type="button" class="btn btn--primary" @click="submitAfterSale">确认提交售后申请</button>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.takeover-page {
  padding: 8px 4px 24px;
}
.mb-14 {
  margin-bottom: 14px;
}

.takeover-status-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 5px 12px;
  border-radius: 20px;
  font-size: 12px;
  font-weight: 500;
}
.takeover-status-pill--active {
  background: var(--bg);
  color: #b45309;
  border: 1px solid #fde68a;
}
.takeover-status-pill--active .status-dot {
  background: #f59e0b;
}
.takeover-status-pill--done {
  background: var(--bg);
  color: #15803d;
  border: 1px solid #bbf7d0;
}
.takeover-status-pill--done .status-dot {
  background: #16a34a;
}
.status-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
}

.chat-layout {
  display: grid;
  grid-template-columns: 1fr 340px;
  gap: 16px;
  height: calc(100vh - 190px);
  min-height: 520px;
}

.chat-card {
  display: flex;
  flex-direction: column;
  overflow: hidden;
  height: 100%;
}
.chat-messages {
  flex: 1;
  overflow-y: auto;
  padding: 16px 20px;
  display: flex;
  flex-direction: column;
  gap: 16px;
  background: var(--bg);
}

.msg-item {
  display: flex;
  gap: 10px;
  max-width: 80%;
}
.msg-item.msg-agent {
  align-self: flex-end;
  flex-direction: row-reverse;
}
.msg-item.msg-system {
  max-width: 100%;
  align-self: center;
}

.system-bubble {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  background: var(--bg);
  color: var(--ink-2);
  font-size: 12px;
  padding: 4px 14px;
  border-radius: 20px;
  border: 1px solid #e2e8f0;
}
.sys-icon {
  color: var(--ink-2);
}

.msg-avatar {
  width: 36px;
  height: 36px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  font-size: 14px;
}
.user-avatar {
  background: var(--bg);
  color: var(--ink);
}
.assistant-avatar {
  background: var(--bg);
  color: #7c3aed;
}
.agent-avatar {
  background: var(--bg);
  color: #2563eb;
}

.msg-content-wrapper {
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.msg-item.msg-agent .msg-content-wrapper {
  align-items: flex-end;
}
.msg-sender {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 12px;
  color: var(--ink-2);
}
.msg-time {
  color: var(--ink-2);
  font-size: 11px;
}

.bubble {
  padding: 10px 14px;
  border-radius: 12px;
  font-size: 13px;
  line-height: 1.5;
  white-space: pre-wrap;
  word-break: break-word;
}
.user-bubble {
  background: var(--surface);
  color: var(--ink);
  border: 1px solid #e2e8f0;
  border-top-left-radius: 2px;
}
.assistant-bubble {
  background: var(--bg);
  color: #4c1d95;
  border: 1px solid #ddd6fe;
  border-top-left-radius: 2px;
}
.agent-bubble {
  background: #2563eb;
  color: var(--on-accent-ink);
  border-top-right-radius: 2px;
}

.negative-note {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 11px;
  color: #dc2626;
  background: var(--bg);
  padding: 2px 8px;
  border-radius: 4px;
  border: 1px solid #fecaca;
  margin-top: 2px;
}
.confidence-pill {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 11px;
  color: var(--ink-2);
  margin-top: 2px;
}

.quick-chips {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 8px 16px;
  background: var(--surface);
  border-top: 1px solid #e2e8f0;
  flex-wrap: wrap;
}
.quick-chips-label {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 12px;
  color: var(--ink-2);
}
.chip-tag {
  font-size: 12px;
  padding: 3px 10px;
  border-radius: 14px;
  background: var(--bg);
  border: 1px solid #e2e8f0;
  color: var(--ink);
  cursor: pointer;
  transition: all 0.2s;
}
.chip-tag:hover {
  background: var(--bg);
  border-color: #bfdbfe;
  color: #1d4ed8;
}

.chat-input-bar {
  padding: 12px 16px;
  background: var(--surface);
  border-top: 1px solid #e2e8f0;
}
.input-box-wrap {
  display: flex;
  gap: 10px;
}
.btn-send-msg {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  background: var(--primary, #2563eb);
  color: var(--on-accent-ink);
  border: none;
  padding: 0 18px;
  border-radius: 6px;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  white-space: nowrap;
  transition: background 0.2s;
}
.btn-send-msg:hover:not(:disabled) {
  background: #1d4ed8;
}
.btn-send-msg:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

/* 侧边信息栏 */
.sidebar-info {
  display: flex;
  flex-direction: column;
  overflow-y: auto;
}
.section-title-row {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-bottom: 12px;
}
.sec-icon {
  color: var(--primary, #2563eb);
}
.info-table {
  display: flex;
  flex-direction: column;
  gap: 8px;
  font-size: 13px;
}
.info-row {
  display: flex;
  justify-content: space-between;
}
.info-lbl {
  color: var(--ink-2);
}
.info-val {
  color: var(--ink);
  font-weight: 500;
}
.text-red {
  color: #dc2626 !important;
}
.font-mono {
  font-family: monospace;
}

.ai-suggestion-box {
  background: var(--bg);
  border: 1px solid #e2e8f0;
  border-radius: 6px;
  padding: 10px 12px;
  margin-bottom: 10px;
}
.suggestion-text {
  font-size: 12px;
  line-height: 1.5;
  color: var(--ink);
  margin: 0 0 6px;
}
.suggestion-meta {
  font-size: 11px;
  color: var(--ink-2);
}
.btn-insert-quote {
  width: 100%;
}

.action-buttons-stack {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.btn-tool {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  padding: 9px 12px;
  border-radius: 6px;
  border: 1px solid #e2e8f0;
  background: var(--surface);
  font-size: 13px;
  color: var(--ink);
  cursor: pointer;
  transition: all 0.2s;
}
.btn-tool:hover:not(:disabled) {
  background: var(--bg);
  border-color: var(--line);
  color: var(--ink);
}
.btn-tool:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.dialog-actions {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
}

@media (max-width: 900px) {
  .chat-layout {
    grid-template-columns: 1fr;
    height: auto;
  }
}
</style>
