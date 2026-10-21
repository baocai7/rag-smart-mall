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
  ArrowLeft,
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
    ElMessage.warning('当前工单非人工接管中状态，无法发送客服回复')
    return
  }

  sending.value = true
  try {
    const newMsg = await adminCsApi.sendReply(ticket.value.id, content)
    messages.value.push(newMsg)
    messageInput.value = ''
    ElMessage.success('已作为客服身份回复，AI 保持静默')
    scrollToBottom()
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '发送回复失败')
  } finally {
    sending.value = false
  }
}

function insertSuggestion() {
  const insertText =
    '【知识引用·智听 Pro 说明书 §6】长按耳机电源键 5 秒直到指示灯红白交替闪烁，即可重置蓝牙配对列表，随后重新在电脑蓝牙列表搜索连接。'
  messageInput.value = insertText
  ElMessage.success('已将《智听 Pro 说明书》知识引用填入输入框')
}

function insertQuickReply(text: string) {
  messageInput.value = text
}

async function handleSendReturnPolicy() {
  const policyText =
    '您好，本店严格支持 7 天无理由退换货（商品完好配件齐全）及 1 年质保服务。如需办理退换货，稍后为您生成退货申请指引。'
  messageInput.value = policyText
}

function openAfterSaleDialog() {
  afterSaleDialogVisible.value = true
}

function submitAfterSale() {
  afterSaleDialogVisible.value = false
  ElMessage.success(`代客售后申请已成功提交，售后单号 AS-${Date.now().toString().slice(-6)}`)
  // 追加客服提示消息
  messages.value.push({
    id: `m-agent-${Date.now()}`,
    role: 'AGENT',
    senderName: '客服-小周',
    content: `已为您代办售后申请（售后单号 AS-${Date.now().toString().slice(-6)}），顺丰快递稍后上门取件，请保持电话畅通。`,
    time: new Date().toLocaleTimeString('zh-CN', { hour12: false }),
  })
  scrollToBottom()
}

function routeToFeedback() {
  ElMessage.info('正在前往反馈标注控制台…')
  router.push({
    path: '/cs/feedback',
    query: {
      ticketId: ticket.value.id,
      sessionNo: ticket.value.sessionNo,
    },
  })
}

async function handleEndTakeover() {
  try {
    await ElMessageBox.confirm(
      '确定要结束对本次会话的人工接管吗？结束后工单将办结归档，会话交还 AI 智能助手托管，同时释放当前坐席活动工单配额（0/1）。',
      '结束人工接管确认',
      {
        confirmButtonText: '确认结束并交还 AI',
        cancelButtonText: '取消',
        type: 'warning',
      },
    )

    await adminCsApi.release(ticket.value.id, 'RESOLVED')
    ticket.value.status = 'RESOLVED'
    ElMessage.success('已结束接管并办结工单，会话已恢复 AI 托管')
    // 重新拉取消息追加系统通知
    const detail = await adminCsApi.getDetail(ticket.value.id)
    messages.value = detail.messages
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
  <div class="cs-page" v-loading="loading">
    <header class="page-head">
      <div class="head-left">
        <el-button link :icon="ArrowLeft" @click="goBackToInbox">返回队列</el-button>
        <div>
          <p class="micro">客服与质量 · B15</p>
          <h1>会话接管台 · #{{ ticket.id }}</h1>
          <p class="caption">
            设计骨架对照原型 takeover.html。人工接管状态下 AI 暂停插话，提供工单上下文与说明书知识引用辅助。
          </p>
        </div>
      </div>
      <div class="head-actions">
        <el-tag v-if="isTicketActive" type="warning" effect="dark" size="large">
          HUMAN 人工接管中 · AI 已暂停
        </el-tag>
        <el-tag v-else-if="ticket.status === 'RESOLVED'" type="success" size="large">
          工单已办结 · AI 恢复托管
        </el-tag>
        <el-tag v-else type="info" size="large">未接管</el-tag>

        <el-button
          v-if="isTicketActive"
          type="danger"
          plain
          size="small"
          @click="handleEndTakeover"
        >
          结束接管
        </el-button>
      </div>
    </header>

    <div class="chat-layout">
      <!-- 消息会话主区 -->
      <el-card shadow="never" class="chat-card">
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
      </el-card>

      <!-- 侧边辅助信息区 -->
      <div class="sidebar-info">
        <el-card shadow="never" class="mb-14">
          <template #header>
            <strong>工单信息</strong>
          </template>
          <div class="info-row">
            <span>工单号</span>
            <strong>#{{ ticket.id }}</strong>
          </div>
          <div class="info-row">
            <span>触发原因</span>
            <span class="text-danger">{{ ticket.triggerReasonLabel }}</span>
          </div>
          <div class="info-row">
            <span>接管人</span>
            <span>{{ ticket.assignee || '客服-小周' }}</span>
          </div>
          <div class="info-row">
            <span>会话渠道</span>
            <span>{{ ticket.channel }}</span>
          </div>
          <div class="info-row">
            <span>关联商品</span>
            <span>{{ ticket.associatedProduct || '—' }}</span>
          </div>
          <div class="info-row">
            <span>关联订单</span>
            <span>{{ ticket.associatedOrderId || '—' }}</span>
          </div>
        </el-card>

        <el-card shadow="never" class="mb-14">
          <template #header>
            <strong>AI 辅助建议</strong>
          </template>
          <p class="caption line-height-tall">
            {{ aiSuggestion.excerpt }}
          </p>
          <el-button
            size="small"
            style="margin-top: 10px"
            :disabled="!isTicketActive"
            @click="insertSuggestion"
          >
            插入引用回复
          </el-button>
        </el-card>

        <el-card shadow="never">
          <template #header>
            <strong>快捷操作</strong>
          </template>
          <div class="quick-actions">
            <el-button
              size="small"
              :disabled="!isTicketActive"
              @click="handleSendReturnPolicy"
            >
              发送退换货引导
            </el-button>
            <el-button
              size="small"
              :disabled="!isTicketActive"
              @click="openAfterSaleDialog"
            >
              代客申请售后
            </el-button>
            <el-button
              size="small"
              @click="routeToFeedback"
            >
              标记质量问题并转反馈
            </el-button>
          </div>
        </el-card>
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
        <el-button @click="afterSaleDialogVisible = false">取消</el-button>
        <el-button type="primary" @click="submitAfterSale">提交售后</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.cs-page {
  padding: 8px 4px 24px;
}
.page-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  margin-bottom: 16px;
}
.head-left {
  display: flex;
  align-items: flex-start;
  gap: 12px;
}
.page-head h1 {
  margin: 4px 0 8px;
  font-size: 22px;
}
.head-actions {
  display: flex;
  gap: 12px;
  align-items: center;
}
.micro {
  margin: 0;
  font-size: 12px;
  letter-spacing: 0.06em;
  color: #909399;
  text-transform: uppercase;
}
.caption {
  margin: 0;
  color: #909399;
  font-size: 13px;
}
.line-height-tall {
  line-height: 1.6;
}
.mb-14 {
  margin-bottom: 14px;
}
.text-danger {
  color: var(--el-color-danger);
}
.chat-layout {
  display: grid;
  grid-template-columns: 1fr 340px;
  gap: 16px;
}
.chat-card {
  display: flex;
  flex-direction: column;
  min-height: 560px;
}
.chat-messages {
  flex: 1;
  overflow-y: auto;
  max-height: 520px;
  padding: 12px 6px;
  display: flex;
  flex-direction: column;
  gap: 18px;
}
.msg-item {
  display: flex;
  gap: 10px;
  align-items: flex-start;
}
.msg-agent {
  flex-direction: row-reverse;
}
.msg-system {
  justify-content: center;
}
.system-bubble {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 4px 12px;
  border-radius: 12px;
  background: var(--el-fill-color-light);
  color: #909399;
  font-size: 12px;
}
.msg-avatar {
  width: 34px;
  height: 34px;
  border-radius: 50%;
  background: var(--el-fill-color);
  display: flex;
  align-items: center;
  justify-content: center;
  color: #606266;
  flex-shrink: 0;
}
.assistant-avatar {
  background: var(--el-color-primary-light-8);
  color: var(--el-color-primary);
}
.agent-avatar {
  background: #0071e3;
  color: #fff;
}
.msg-content-wrapper {
  max-width: 75%;
  display: flex;
  flex-direction: column;
}
.msg-agent .msg-content-wrapper {
  align-items: flex-end;
}
.msg-sender {
  font-size: 11px;
  color: #909399;
  margin-bottom: 4px;
  display: flex;
  gap: 8px;
}
.msg-time {
  color: #c0c4cc;
}
.bubble {
  padding: 10px 14px;
  border-radius: 12px;
  font-size: 14px;
  line-height: 1.5;
  word-break: break-word;
}
.user-bubble {
  background: var(--el-fill-color-light);
  color: var(--el-text-color-primary);
  border-top-left-radius: 2px;
}
.assistant-bubble {
  background: var(--el-fill-color-lighter);
  border: 1px solid var(--el-border-color-lighter);
  color: var(--el-text-color-primary);
  border-top-left-radius: 2px;
}
.agent-bubble {
  background: #0071e3;
  color: #fff;
  border-top-right-radius: 2px;
}
.negative-note {
  margin: 4px 0 0;
  font-size: 12px;
  color: var(--el-color-danger);
}
.confidence-pill {
  margin-top: 4px;
  font-size: 11px;
  color: #909399;
}
.quick-chips {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  padding: 8px 4px 0;
  border-top: 1px solid var(--el-border-color-lighter);
}
.quick-chips-label {
  font-size: 12px;
  color: #909399;
}
.chat-input-bar {
  margin-top: 10px;
}
.info-row {
  display: flex;
  justify-content: space-between;
  padding: 8px 0;
  font-size: 13px;
  border-bottom: 1px solid var(--el-border-color-lighter);
}
.info-row:last-child {
  border-bottom: none;
}
.quick-actions {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
@media (max-width: 900px) {
  .chat-layout {
    grid-template-columns: 1fr;
  }
}
</style>
