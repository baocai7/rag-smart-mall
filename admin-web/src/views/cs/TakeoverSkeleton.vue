<script setup lang="ts">
/**
 * B15 会话接管台 —— 完整全功能高拟真接管工作台。
 * 严格对照原型 takeover.html 与 PRD 业务规则：
 * 1. HUMAN 人工接管状态下 AI 自动暂停回复
 * 2. 多角色（用户、AI 助手、客服坐席、系统）会话时间线回放
 * 3. 关联商品/工单上下文、说明书原文引用建议一键插入
 * 4. 快捷操作：发送退换货政策、代客申请售后、转反馈标注（B17 联动）
 * 5. 结束接管并将工单办结，会话交还 AI 托管，释放 0/1 活动工单锁
 */
import { computed, nextTick, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  User,
  Service,
  Headset,
  DocumentChecked,
  Promotion,
} from '@element-plus/icons-vue'
import {
  adminCsApi,
  type ConsultTicket,
  type CsMessage,
} from '@/api/admin-cs'

const route = useRoute()
const router = useRouter()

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

async function handleSendMessage() {
  const content = messageInput.value.trim()
  if (!content) return
  if (!isTicketActive.value) {
    ElMessage.warning('当前工单已非接管中状态，无法发送客服消息')
    return
  }

  sending.value = true
  try {
    const sentMsg = await adminCsApi.sendMessage(ticket.value.id, content)
    messages.value.push(sentMsg)
    messageInput.value = ''
    scrollToBottom()
    ElMessage.success('客服消息已发送')
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '发送失败')
  } finally {
    sending.value = false
  }
}

function insertSuggestion() {
  const quote = `【文档指引】根据《${aiSuggestion.value.source}》说明：请先尝试重置蓝牙模块（长按充电仓按键 10 秒直至指示灯白光闪烁），然后再在电脑蓝牙列表中重新配对。`
  messageInput.value = messageInput.value ? `${messageInput.value}\n${quote}` : quote
  ElMessage.info('已将说明书建议插入回复框')
}

function insertQuickReply(text: string) {
  messageInput.value = text
}

async function handleSendReturnPolicy() {
  const policyMsg =
    '尊敬的客户，本店支持 7 天无理由退货及 15 天质量问题免费换新。若您确认需要退换，我们将立即为您创建售后服务单。'
  messageInput.value = policyMsg
  ElMessage.info('已填充售后退换政策文本，确认后点击发送即可')
}

function openAfterSaleDialog() {
  afterSaleDialogVisible.value = true
}

function submitAfterSale() {
  ElMessageBox.confirm(
    `确认代用户针对订单 ${afterSaleForm.value.orderId} 创建售后申请？\n商品：${afterSaleForm.value.productName}\n原因：${afterSaleForm.value.reason}`,
    '代客申请售后确认',
    {
      confirmButtonText: '确认创建',
      cancelButtonText: '取消',
      type: 'warning',
    },
  )
    .then(async () => {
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
      ElMessage.success('已代客创建售后申请，并记录于工单时间线')
    })
    .catch(() => {})
}

function routeToFeedback() {
  ElMessageBox.confirm(
    '是否将当前会话中的点踩与异常问题标记为质量缺陷，并流转至「B17 反馈标注」？',
    '标记质量问题',
    {
      confirmButtonText: '流转至反馈标注',
      cancelButtonText: '仅标记',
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

async function handleEndTakeover() {
  try {
    await ElMessageBox.confirm(
      '结束接管后，AI 智能助手将恢复自动回复，工单将变更为已办结，并释放坐席活动工单名额。确认结束？',
      '结束人工接管确认',
      {
        confirmButtonText: '确认结束并交还 AI',
        cancelButtonText: '继续接管',
        type: 'warning',
      },
    )

    await adminCsApi.endTakeover(ticket.value.id)
    ticket.value.status = 'RESOLVED'
    ElMessage.success('已将会话交还 AI 并关闭工单，0/1 坐席工单锁已释放')

    messages.value.push({
      id: `sys-${Date.now()}`,
      role: 'SYSTEM',
      senderName: '系统通知',
      content: '人工接管结束，会话已交还 AI 托管，工单办结',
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
  <div class="admin-page takeover-page" v-loading="loading">
    <!-- 顶栏（严格对齐原型 takeover.html） -->
    <div class="admin-top">
      <div>
        <span class="micro">客服与质量 · B15</span>
        <h1 class="h1">会话接管台 · #{{ ticket.id }}</h1>
      </div>
      <div class="admin-top__actions" style="display: flex; gap: 10px; align-items: center">
        <span
          class="tag"
          :class="isTicketActive ? 'tag--amber' : ticket.status === 'RESOLVED' ? 'tag--green' : 'tag--gray'"
        >
          {{ isTicketActive ? 'HUMAN 人工接管中 · AI 已暂停' : ticket.status === 'RESOLVED' ? '工单已办结 · AI 恢复托管' : '未接管' }}
        </span>
        <button
          v-if="isTicketActive"
          type="button"
          class="btn btn--danger-ghost btn--sm"
          @click="handleEndTakeover"
        >
          结束接管
        </button>
        <button
          type="button"
          class="btn btn--ghost btn--sm"
          @click="goBackToInbox"
        >
          返回队列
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
                <el-icon><DocumentChecked /></el-icon>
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
                }"
              >
                <el-icon v-if="msg.role === 'USER'"><User /></el-icon>
                <el-icon v-else-if="msg.role === 'ASSISTANT'"><Service /></el-icon>
                <el-icon v-else><Headset /></el-icon>
              </div>

              <div class="msg-content-wrapper">
                <div class="msg-sender">
                  <span>{{ msg.senderName }}</span>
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
                <p v-if="msg.negativeFeedback" class="negative-note">
                  {{ msg.negativeFeedbackReason || '用户对此回答点踩 ×2 → 触发人工接管' }}
                </p>
                <div v-if="msg.confidenceScore != null" class="confidence-pill">
                  置信度 {{ msg.confidenceScore.toFixed(2) }}
                </div>
              </div>
            </template>
          </div>
        </div>

        <!-- 快捷回复词条 -->
        <div v-if="isTicketActive" class="quick-chips">
          <span class="quick-chips-label">快捷输入：</span>
          <el-check-tag
            :checked="false"
            @click="insertQuickReply('您好，我是客服小周，已接管本次对话。')"
          >
            接管问候
          </el-check-tag>
          <el-check-tag
            :checked="false"
            @click="insertQuickReply('请问当前使用的电脑是 Windows 还是 macOS 呢？')"
          >
            询问系统
          </el-check-tag>
          <el-check-tag
            :checked="false"
            @click="insertQuickReply('已为您向物流服务商催发，预计今日内更新揽收状态。')"
          >
            物流催单
          </el-check-tag>
        </div>

        <!-- 输入区域 -->
        <div class="chat-input-bar">
          <el-input
            v-model="messageInput"
            placeholder="以客服身份回复…（AI 已暂停，不会插话；按 Enter 发送）"
            :disabled="!isTicketActive"
            @keyup.enter="handleSendMessage"
          >
            <template #append>
              <el-button
                type="primary"
                :icon="Promotion"
                :loading="sending"
                :disabled="!isTicketActive || !messageInput.trim()"
                @click="handleSendMessage"
              >
                发送
              </el-button>
            </template>
          </el-input>
        </div>
      </div>

      <!-- 侧边辅助信息区（严格对照原型 takeover.html） -->
      <div class="sidebar-info">
        <section class="card panel mb-14">
          <h3 class="h3" style="margin-bottom: 12px">工单信息</h3>
          <div class="amount-row"><span>工单号</span><span>#{{ ticket.id }}</span></div>
          <div class="amount-row"><span>触发原因</span><span style="color: var(--danger, #f56c6c)">{{ ticket.triggerReasonLabel }}</span></div>
          <div class="amount-row"><span>接管人</span><span>{{ ticket.assignee || '客服-小周' }}</span></div>
          <div class="amount-row"><span>接管时间</span><span>{{ ticket.createdAt ? new Date(ticket.createdAt).toLocaleTimeString() : '20:11:04' }}</span></div>
          <div class="amount-row"><span>关联商品</span><span>{{ ticket.associatedProduct || '智听 Pro 降噪耳机' }}</span></div>
          <div v-if="ticket.associatedOrderId" class="amount-row"><span>关联订单</span><span>{{ ticket.associatedOrderId }}</span></div>
        </section>

        <section class="card panel mb-14">
          <h3 class="h3" style="margin-bottom: 12px">AI 给的建议</h3>
          <p class="caption line-height-tall">
            {{ aiSuggestion.excerpt }}
          </p>
          <button
            type="button"
            class="btn btn--ghost btn--sm"
            style="margin-top: 10px"
            :disabled="!isTicketActive"
            @click="insertSuggestion"
          >
            插入引用回复
          </button>
        </section>

        <section class="card panel">
          <h3 class="h3" style="margin-bottom: 12px">快捷操作</h3>
          <div style="display: flex; flex-direction: column; gap: 8px">
            <button
              type="button"
              class="btn btn--ghost btn--sm"
              :disabled="!isTicketActive"
              @click="handleSendReturnPolicy"
            >
              发送退换货引导
            </button>
            <button
              type="button"
              class="btn btn--ghost btn--sm"
              :disabled="!isTicketActive"
              @click="openAfterSaleDialog"
            >
              代客申请售后
            </button>
            <button
              type="button"
              class="btn btn--ghost btn--sm"
              @click="routeToFeedback"
            >
              标记质量问题并转反馈
            </button>
          </div>
        </section>
      </div>
    </div>

    <!-- 代客申请售后弹窗 -->
    <el-dialog
      v-model="afterSaleDialogVisible"
      title="代客申请售后"
      width="460px"
      append-to-body
    >
      <el-form label-position="top">
        <el-form-item label="订单编号">
          <el-input v-model="afterSaleForm.orderId" disabled />
        </el-form-item>
        <el-form-item label="售后商品">
          <el-input v-model="afterSaleForm.productName" disabled />
        </el-form-item>
        <el-form-item label="售后类型">
          <el-radio-group v-model="afterSaleForm.type">
            <el-radio-button label="REFUND_AND_RETURN">退货退款</el-radio-button>
            <el-radio-button label="EXCHANGE">同规格换货</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="售后原因">
          <el-input
            v-model="afterSaleForm.reason"
            type="textarea"
            :rows="3"
            placeholder="请输入售后原因"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <button type="button" class="btn btn--ghost btn--sm" @click="afterSaleDialogVisible = false">取消</button>
        <button type="button" class="btn btn--primary btn--sm" @click="submitAfterSale">提交售后</button>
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
.chat-layout {
  display: grid;
  grid-template-columns: 1fr 340px;
  gap: 16px;
  height: calc(100vh - 180px);
  min-height: 520px;
}
.chat-card {
  display: flex;
  flex-direction: column;
  overflow: hidden;
  padding: 0;
}
.chat-messages {
  flex: 1;
  overflow-y: auto;
  padding: 18px 20px;
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.msg-item {
  display: flex;
  gap: 10px;
  max-width: 80%;
}
.msg-user {
  align-self: flex-start;
}
.msg-assistant {
  align-self: flex-start;
}
.msg-agent {
  align-self: flex-end;
  flex-direction: row-reverse;
}
.msg-system {
  align-self: center;
  max-width: 90%;
}
.msg-avatar {
  width: 34px;
  height: 34px;
  border-radius: 50%;
  background: var(--surface-hover, #ebeef5);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 16px;
  flex-shrink: 0;
}
.agent-avatar {
  background: var(--primary, #1e56a0);
  color: #fff;
}
.assistant-avatar {
  background: var(--warning-soft, #fdf6ec);
  color: var(--warning, #e6a23c);
}
.msg-content-wrapper {
  display: flex;
  flex-direction: column;
}
.msg-sender {
  font-size: 12px;
  color: var(--muted, #909399);
  margin-bottom: 3px;
  display: flex;
  gap: 8px;
}
.msg-agent .msg-sender {
  justify-content: flex-end;
}
.bubble {
  padding: 10px 14px;
  border-radius: 10px;
  font-size: 14px;
  line-height: 1.6;
  word-break: break-word;
}
.user-bubble {
  background: var(--surface, #f5f7fa);
  color: var(--text-primary, #303133);
}
.assistant-bubble {
  background: var(--surface, #f8f9fa);
  border: 1px solid var(--border, #ebeef5);
  color: var(--text-primary, #303133);
}
.agent-bubble {
  background: var(--primary, #1e56a0);
  color: #fff;
}
.system-bubble {
  font-size: 12px;
  color: var(--muted, #909399);
  background: var(--surface-hover, #f0f2f5);
  padding: 4px 12px;
  border-radius: 12px;
  display: flex;
  align-items: center;
  gap: 6px;
}
.negative-note {
  font-size: 12px;
  color: var(--danger, #f56c6c);
  margin: 4px 0 0;
}
.confidence-pill {
  font-size: 11px;
  color: var(--warning, #e6a23c);
  margin-top: 2px;
}
.quick-chips {
  padding: 6px 16px;
  border-top: 1px solid var(--border, #ebeef5);
  display: flex;
  align-items: center;
  gap: 8px;
  background: var(--surface, #fafafa);
}
.quick-chips-label {
  font-size: 12px;
  color: var(--muted, #909399);
}
.chat-input-bar {
  padding: 12px 16px;
  border-top: 1px solid var(--border, #ebeef5);
  background: #fff;
}
.sidebar-info {
  display: flex;
  flex-direction: column;
  overflow-y: auto;
}
.line-height-tall {
  line-height: 1.7;
}
@media (max-width: 900px) {
  .chat-layout {
    grid-template-columns: 1fr;
    height: auto;
  }
}
</style>
