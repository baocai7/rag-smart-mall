<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { RouterLink, useRoute } from 'vue-router'
import { fetchProductDetail } from '@/api/domains/catalog/catalog.api'
import { useAssistantChat } from '@/composables/useAssistantChat'
import { useAssistantUiStore } from '@/stores/assistantUi'
import { useAuthStore } from '@/stores/auth'
import type { ProductSummary } from '@/types/catalog'
import type { ChatMessage } from '@/types/assistant'
import { citationVersionLabel } from '@/utils/assistant-citations'
import {
  createAssistantSessionId,
  inferChatKind,
  upsertAssistantSession,
} from '@/utils/assistant-sessions'
import { displayPrice } from '@/utils/catalog'

const STARTERS = ['这款的保修政策是什么？', '现在有库存吗？', '能同时连两台设备吗？']

const FEEDBACK_REASONS = [
  { value: 'NOT_RELEVANT', label: '答非所问' },
  { value: 'FACTUAL_ERROR', label: '事实错误' },
  { value: 'OUTDATED', label: '信息过时' },
  { value: 'TOOL_ERROR', label: '检索错误' },
  { value: 'UNSAFE', label: '不安全内容' },
  { value: 'OTHER', label: '其他' },
] as const

const ui = useAssistantUiStore()
const auth = useAuthStore()
const route = useRoute()
const productId = computed(() => ui.productId)
const dialogEl = ref<HTMLDialogElement | null>(null)
const composer = ref('')
const scroller = ref<HTMLElement | null>(null)
const product = ref<ProductSummary | null>(null)
const persistId = ref(createAssistantSessionId())

const downvoteTargetId = ref<string | null>(null)
const selectedReason = ref<string>('NOT_RELEVANT')
const feedbackComment = ref('')

const { statusLabel, messages, sessionId, busy, send, stop, reset, submitFeedback } = useAssistantChat({
  productId,
})

function feedbackReasonLabel(reason?: string) {
  return FEEDBACK_REASONS.find((r) => r.value === reason)?.label || reason || ''
}

async function onFeedbackThumb(message: ChatMessage, rating: 1 | -1) {
  if (message.feedbackSubmitting) return
  if (rating === 1) {
    downvoteTargetId.value = null
    try {
      await submitFeedback(message.id, 1)
      persistChat()
    } catch {
      // handled
    }
  } else {
    if (downvoteTargetId.value === message.id) {
      downvoteTargetId.value = null
    } else {
      downvoteTargetId.value = message.id
      selectedReason.value = message.feedbackReason || 'NOT_RELEVANT'
      feedbackComment.value = message.feedbackComment || ''
    }
  }
}

async function submitDownvote(message: ChatMessage) {
  if (message.feedbackSubmitting) return
  try {
    await submitFeedback(message.id, -1, selectedReason.value, feedbackComment.value.trim() || undefined)
    downvoteTargetId.value = null
    persistChat()
  } catch {
    // handled
  }
}

const fullAssistantTo = computed(() =>
  productId.value ? `/assistant?productId=${encodeURIComponent(productId.value)}` : '/assistant',
)

function scrollBottom() {
  nextTick(() => {
    scroller.value?.scrollTo({
      top: scroller.value.scrollHeight,
      behavior: window.matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth',
    })
  })
}

async function loadProduct() {
  if (!productId.value) {
    product.value = null
    return
  }
  try {
    product.value = await fetchProductDetail(productId.value)
  } catch {
    product.value = null
  }
}

function persistChat() {
  const users = messages.value.filter((item) => item.role === 'user')
  if (!users.length) return
  const last = [...messages.value].reverse().find((item) => item.role === 'assistant')
  upsertAssistantSession(
    {
      id: sessionId.value || persistId.value,
      title: users[0].text.slice(0, 28),
      preview: last?.text?.slice(0, 80) || users[0].text,
      kind: inferChatKind(`${users[0].text}${last?.text || ''}`, last?.refused),
      mode: 'chat',
      updatedAt: new Date().toISOString(),
      messageCount: messages.value.length,
      citationCount: messages.value.reduce((sum, item) => sum + (item.citations?.length || 0), 0),
      messages: messages.value.map((item) => ({
        id: item.id,
        role: item.role,
        text: item.text,
        refused: item.refused,
        citations: item.citations,
        toolResult: item.toolResult,
        feedbackRating: item.feedbackRating,
        feedbackReason: item.feedbackReason,
        feedbackComment: item.feedbackComment,
      })),
    },
    auth.user?.id,
  )
}

async function ask(prompt: string) {
  const q = prompt.trim()
  if (!q || busy.value) return
  composer.value = ''
  await send(q)
  persistChat()
  scrollBottom()
}

async function onSend() {
  await ask(composer.value)
}

function onClose() {
  persistChat()
  stop()
  if (ui.drawerOpen) ui.closeDrawer()
}

function requestClose() {
  if (dialogEl.value?.open) dialogEl.value.close()
  else onClose()
}

function onDialogClick(event: MouseEvent) {
  if (event.target === dialogEl.value) requestClose()
}

watch(
  () => ui.drawerOpen,
  async (open) => {
    if (open) {
      persistId.value = createAssistantSessionId()
      reset()
      composer.value = ui.draftQuestion
      ui.draftQuestion = ''
      await loadProduct()
      if (!ui.drawerOpen) return
      dialogEl.value?.showModal()
      await nextTick()
      if (composer.value.trim()) await onSend()
      else scrollBottom()
      return
    }
    if (dialogEl.value?.open) dialogEl.value.close()
  },
)

watch(
  () => messages.value.map((item) => `${item.id}:${item.text.length}:${item.streaming}`).join('|'),
  () => scrollBottom(),
)

watch(
  () => route.fullPath,
  () => {
    if (ui.drawerOpen) requestClose()
  },
)
</script>

<template>
  <dialog
    ref="dialogEl"
    class="assistant-drawer"
    aria-labelledby="assistant-drawer-title"
    @close="onClose"
    @click="onDialogClick"
  >
    <header class="assistant-drawer__head">
      <div>
        <p>商品问答</p>
        <h2 id="assistant-drawer-title">智购 AI</h2>
      </div>
      <button type="button" class="assistant-drawer__close" aria-label="关闭" @click="requestClose">×</button>
    </header>

    <RouterLink v-if="product" class="assistant-drawer__product" :to="`/product/${product.id}`">
      <img :src="product.cover" :alt="product.title" />
      <span>
        <strong>{{ product.title }}</strong>
        <small>{{ product.brand }} · ¥{{ displayPrice(product.price) }}</small>
      </span>
    </RouterLink>

    <p class="assistant-drawer__status" role="status">{{ statusLabel }}</p>

    <div ref="scroller" class="assistant-drawer__flow" aria-live="polite">
      <div v-if="!messages.length" class="assistant-drawer__welcome">
        <p>结合当前商品资料回答规格、售后与库存。没有依据时会明确拒答。</p>
        <div class="assistant-drawer__starters">
          <button v-for="item in STARTERS" :key="item" type="button" @click="ask(item)">
            {{ item }}
          </button>
        </div>
      </div>
      <article v-for="message in messages" :key="message.id" class="msg" :class="{ 'msg--user': message.role === 'user' }">
        <div class="msg__bubble" :class="{ msg__refuse: message.refused }">
          {{ message.text || (message.streaming ? '正在生成…' : '') }}
        </div>
        <p v-if="message.toolResult" class="caption">
          {{ message.toolResult.fields.map((field) => `${field.label} ${field.value}`).join('，') }}
        </p>
        <div v-if="message.citations?.length" class="msg__cite">
          <RouterLink
            v-for="(cite, index) in message.citations"
            :key="`${cite.sourceFile}-${index}`"
            :to="cite.productId ? `/product/${cite.productId}` : '/search'"
          >
            {{ cite.sourceFile }}{{ citationVersionLabel(cite.version) }}{{ cite.page ? ` · ${cite.page}` : '' }}
          </RouterLink>
        </div>
        <div
          v-if="message.role === 'assistant' && !message.streaming && message.text"
          class="msg__feedback"
        >
          <div class="msg__feedback-actions">
            <button
              type="button"
              class="msg__feedback-btn"
              :class="{ active: message.feedbackRating === 1 }"
              :disabled="message.feedbackSubmitting"
              aria-label="有帮助"
              @click="onFeedbackThumb(message, 1)"
            >
              <span aria-hidden="true">👍</span>
              <span>有帮助</span>
            </button>
            <button
              type="button"
              class="msg__feedback-btn"
              :class="{ active: message.feedbackRating === -1 }"
              :disabled="message.feedbackSubmitting"
              aria-label="不满意"
              @click="onFeedbackThumb(message, -1)"
            >
              <span aria-hidden="true">👎</span>
              <span>不满意</span>
            </button>
            <span v-if="message.feedbackRating" class="caption msg__feedback-tip">
              {{ message.feedbackRating === 1 ? '已感谢好评' : (message.feedbackReason ? `已反馈：${feedbackReasonLabel(message.feedbackReason)}` : '已点踩') }}
            </span>
          </div>

          <div v-if="downvoteTargetId === message.id" class="msg__feedback-popover">
            <p class="caption">请指出回答的问题（选填）：</p>
            <div class="msg__feedback-reasons">
              <button
                v-for="opt in FEEDBACK_REASONS"
                :key="opt.value"
                type="button"
                class="chip"
                :class="{ active: selectedReason === opt.value }"
                @click="selectedReason = opt.value"
              >
                {{ opt.label }}
              </button>
            </div>
            <div class="msg__feedback-submit-row">
              <input
                v-model="feedbackComment"
                maxlength="200"
                placeholder="补充说明（可选）"
                class="msg__feedback-input"
              />
              <button
                type="button"
                class="feedback-action-btn"
                :disabled="message.feedbackSubmitting"
                @click="submitDownvote(message)"
              >
                提交
              </button>
              <button
                type="button"
                class="feedback-cancel-btn"
                @click="downvoteTargetId = null"
              >
                取消
              </button>
            </div>
          </div>
        </div>
      </article>
    </div>

    <form class="assistant-drawer__input" @submit.prevent="onSend">
      <input
        v-model="composer"
        maxlength="240"
        :disabled="busy"
        :placeholder="product ? `询问${product.title}的规格、售后或库存` : '询问商品规格、售后或库存'"
        aria-label="向 AI 提问当前商品"
      />
      <button type="button" class="chat-send chat-send--ghost" :disabled="!busy" aria-label="停止生成" @click="stop">
        停
      </button>
      <button class="chat-send" type="submit" :disabled="busy || !composer.trim()" aria-label="发送">
        <span aria-hidden="true">↑</span>
      </button>
    </form>
    <RouterLink class="assistant-drawer__full" :to="fullAssistantTo" @click="requestClose">打开完整助手</RouterLink>
  </dialog>
</template>

<style scoped>
.msg__feedback {
  margin-top: 8px;
}
.msg__feedback-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}
.msg__feedback-btn {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 4px 8px;
  font-size: 12px;
  color: #6e6e73;
  background: transparent;
  border: 1px solid #e5e5ea;
  border-radius: 6px;
  cursor: pointer;
  transition: all 0.15s ease;
}
.msg__feedback-btn:hover {
  background: #f2f2f7;
  color: #1d1d1f;
}
.msg__feedback-btn.active {
  background: #0066cc;
  color: #fff;
  border-color: #0066cc;
}
.msg__feedback-tip {
  font-size: 12px;
  color: #86868b;
}
.msg__feedback-popover {
  margin-top: 8px;
  padding: 10px;
  background: #f5f5f7;
  border-radius: 8px;
}
.msg__feedback-reasons {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin: 6px 0;
}
.msg__feedback-reasons .chip {
  padding: 3px 10px;
  font-size: 12px;
  min-height: 28px;
  border-radius: 14px;
  cursor: pointer;
}
.msg__feedback-reasons .chip.active {
  background: #1d1d1f;
  color: #fff;
}
.msg__feedback-submit-row {
  display: flex;
  gap: 6px;
  margin-top: 8px;
}
.msg__feedback-input {
  flex: 1;
  padding: 4px 8px;
  font-size: 12px;
  border: 1px solid #d2d2d7;
  border-radius: 6px;
  background: #fff;
}
.feedback-action-btn {
  padding: 4px 10px;
  font-size: 12px;
  color: #fff;
  background: #0066cc;
  border: none;
  border-radius: 6px;
  cursor: pointer;
}
.feedback-action-btn:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}
.feedback-cancel-btn {
  padding: 4px 8px;
  font-size: 12px;
  color: #6e6e73;
  background: transparent;
  border: none;
  cursor: pointer;
}
</style>
