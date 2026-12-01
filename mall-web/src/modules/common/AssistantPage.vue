<script setup lang="ts">
/** 完整助手页协调问答、导购、商品上下文、反馈与本地会话恢复；回答生成和业务事实查询由组合函数/API 决定。 */
import { citationVersionLabel } from '@/utils/assistant-citations'
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import { fetchProductDetail } from '@/api/domains/catalog/catalog.api'
import { listOrders } from '@/api/domains/order/order.api'
import { fetchHomeRecommendations } from '@/api/domains/recommend/recommend.api'
import { notify } from '@/app/notify'
import { runtimeConfig } from '@/app/runtime-config'
import { useAddToCart } from '@/composables/useAddToCart'
import { useAssistantChat } from '@/composables/useAssistantChat'
import { useShoppingGuide, type GuideMessage, type GuideSlots } from '@/composables/useShoppingGuide'
import { useAuthStore } from '@/stores/auth'
import type { ProductSummary } from '@/types/catalog'
import type { ChatMessage } from '@/types/assistant'
import {
  createAssistantSessionId,
  getAssistantSession,
  inferChatKind,
  isToday,
  listAssistantSessions,
  seedDemoSessionsIfEmpty,
  upsertAssistantSession,
  type AssistantSessionRecord,
} from '@/utils/assistant-sessions'
import { isGuideMemoryEnabled } from '@/utils/privacy'
import { formatSessionStamp } from '@/utils/datetime'

function sessionStamp(value: string) {
  return formatSessionStamp(value)
}

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const { addProduct, addingId } = useAddToCart()
const addedIds = ref<Set<string>>(new Set())

/** 调用公共加购能力；成功后短暂标记已加购，定时标记不代表持续库存或购物车同步状态。 */
async function handleAddCart(product: ProductSummary) {
  const success = await addProduct(product)
  if (success) {
    addedIds.value.add(product.id)
    setTimeout(() => {
      addedIds.value.delete(product.id)
    }, 1800)
  }
}

const mode = ref<'chat' | 'guide'>(route.query.mode === 'guide' ? 'guide' : 'chat')
const sessionId = ref(createAssistantSessionId())
const composer = ref('')
const flowEl = ref<HTMLElement | null>(null)
const featured = ref<ProductSummary | null>(null)
const history = ref<AssistantSessionRecord[]>([])
const latestOrderNo = ref('')

/** 优先带入已查到的订单号；真实订单模式无数据时不填演示订单号，本地模式保留固定示例。 */
const orderPrompt = computed(() =>
  latestOrderNo.value
    ? `我的订单 ${latestOrderNo.value} 到哪了？`
    : runtimeConfig.VITE_USE_REAL_ORDER_API
      ? '我的订单到哪了？请先告诉我订单号，或去「我的订单」查看。'
      : '我的订单 ZG2026090100001 到哪了？',
)

const STARTERS = computed(() => [
  { title: '选购建议', text: '通勤降噪耳机怎么选？', prompt: '通勤降噪耳机怎么选？' },
  { title: '售后政策', text: '智听 Pro 保修多久？', prompt: '智听 Pro 的保修政策是什么？' },
  {
    title: '订单查询',
    text: latestOrderNo.value ? `订单 ${latestOrderNo.value} 物流` : '我的包裹到哪里了？',
    prompt: orderPrompt.value,
  },
])

const QUICK_ASKS = computed(() => [
  { label: '查询订单物流', prompt: orderPrompt.value },
  { label: '查看售后政策', prompt: '智听 Pro 的保修政策是什么？' },
  { label: '测试回答边界', prompt: '推荐一下治脱发的神药' },
])

const downvoteTargetId = ref<string | null>(null)
const selectedReason = ref<string>('NOT_RELEVANT')
const feedbackComment = ref('')

const FEEDBACK_REASONS = [
  { value: 'NOT_RELEVANT', label: '答非所问' },
  { value: 'FACTUAL_ERROR', label: '事实错误' },
  { value: 'OUTDATED', label: '信息过时' },
  { value: 'TOOL_ERROR', label: '检索错误' },
  { value: 'UNSAFE', label: '不安全内容' },
  { value: 'OTHER', label: '其他' },
] as const

function feedbackReasonLabel(reason?: string) {
  return FEEDBACK_REASONS.find((r) => r.value === reason)?.label || reason || ''
}

const productId = computed(() => {
  const raw = route.query.productId ?? route.query.product
  return typeof raw === 'string' && raw.trim() ? raw.trim() : undefined
})

const {
  status: chatStatus,
  statusLabel,
  messages: chatMessages,
  busy: chatBusy,
  send: sendChat,
  stop: stopChat,
  reset: resetChat,
  hydrate,
  submitFeedback,
} = useAssistantChat({ productId, sessionId })

/** 点赞直接提交并更新本地会话摘要；点踩先收集原因，防止正在提交同一消息时重复触发。 */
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

/** 提交原因和可选说明，成功后收起面板并保存本地会话；失败由反馈能力提供提示。 */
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

const {
  messages: guideMessages,
  slots: guideSlots,
  activeSlotItems: guideActiveSlots,
  busy: guideBusy,
  finished: guideFinished,
  round: guideRound,
  send: sendGuide,
  onChip,
  relaxConstraint: relaxGuideConstraint,
  reset: resetGuide,
  hydrate: hydrateGuide,
  MAX_ROUNDS,
} = useShoppingGuide()

/** 放宽指定导购约束并重新生成后保存快照；实际筛选变化由 useShoppingGuide 负责。 */
async function handleRelaxGuideSlot(key: 'budget' | 'category' | 'stock' | 'brands' | 'scenario' | 'preference' | 'all') {
  await relaxGuideConstraint(key)
  persistGuide()
}

const showWelcome = computed(() => mode.value === 'chat' && chatMessages.value.length === 0 && !chatBusy.value)
const todayHistory = computed(() => history.value.filter((item) => isToday(item.updatedAt)))
const recentHistory = computed(() => history.value.filter((item) => !isToday(item.updatedAt)))

const statusText = computed(() => {
  if (mode.value === 'guide') {
    if (guideBusy.value) return '正在解析需求并检索候选商品…'
    if (guideFinished.value) return '推荐完成 · Top-3（含理由与对比）'
    return `就绪 · 对话式引导推荐（最多 ${MAX_ROUNDS} 轮追问）`
  }
  if (chatStatus.value === 'IDLE') {
    if (runtimeConfig.VITE_USE_REAL_ORDER_API || runtimeConfig.VITE_USE_REAL_PRODUCT_API) {
      return '就绪 · 知识库仍演示；物流/库存问句走订单或商品详情'
    }
    return '就绪 · 基于商品知识库检索回答'
  }
  if (chatStatus.value === 'COMPLETED') return '就绪'
  if (chatStatus.value === 'CANCELLED') return '已停止'
  return statusLabel.value
})

const composerPlaceholder = computed(() => {
  if (mode.value === 'guide') return '描述你想买什么，如：想买通勤用的降噪耳机，预算一千以内'
  if (productId.value && featured.value?.title) {
    return `询问${featured.value.title}的规格、售后或库存`
  }
  return '问商品规格、使用方法、售后或购买建议…'
})

/** 按当前用户读取浏览器会话记录；为空时调用演示播种入口，不等同于从服务端恢复全部历史。 */
function loadHistory() {
  let list = listAssistantSessions(auth.user?.id)
  if (!list.length) {
    list = seedDemoSessionsIfEmpty(auth.user?.id)
  }
  history.value = list
}

/** 仅在有用户消息时存本地摘要、消息、引用和反馈；不提交服务端会话存储。 */
function persistChat() {
  const users = chatMessages.value.filter((item) => item.role === 'user')
  if (!users.length) return
  const last = [...chatMessages.value].reverse().find((item) => item.role === 'assistant')
  upsertAssistantSession(
    {
      id: sessionId.value,
      title: users[0].text.slice(0, 28),
      preview: last?.text?.slice(0, 80) || users[0].text,
      kind: inferChatKind(`${users[0].text}${last?.text || ''}`, last?.refused),
      mode: 'chat',
      updatedAt: new Date().toISOString(),
      messageCount: chatMessages.value.length,
      citationCount: chatMessages.value.reduce((sum, item) => sum + (item.citations?.length || 0), 0),
      messages: chatMessages.value.map((item) => ({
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
  loadHistory()
}

/** 用户允许导购记忆时才保存偏好和导购快照；关闭开关会跳过本次写入。 */
function persistGuide() {
  if (!isGuideMemoryEnabled(auth.user?.id)) return
  const users = guideMessages.value.filter((item) => item.role === 'user')
  if (!users.length) return
  const last = [...guideMessages.value].reverse().find((item) => item.role === 'assistant')
  const preferenceTags = [
    guideSlots.value.scenario,
    guideSlots.value.category,
    guideSlots.value.preference,
  ].filter((tag): tag is string => Boolean(tag))
  upsertAssistantSession(
    {
      id: sessionId.value,
      title: users[0].text.slice(0, 28),
      preview: last?.text?.slice(0, 80) || users[0].text,
      kind: 'GUIDE',
      mode: 'guide',
      updatedAt: new Date().toISOString(),
      messageCount: guideMessages.value.length,
      citationCount: 0,
      preferenceTags,
      guideSnapshot: {
        messages: JSON.parse(JSON.stringify(guideMessages.value)) as unknown[],
        slots: { ...guideSlots.value },
        round: guideRound.value,
        finished: guideFinished.value,
      },
    },
    auth.user?.id,
  )
  loadHistory()
}

/** 等待 DOM 更新后滚动到末尾，并遵循减少动态效果偏好。 */
function scrollFlow() {
  nextTick(() => {
    flowEl.value?.scrollTo({
      top: flowEl.value.scrollHeight,
      behavior: window.matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth',
    })
  })
}

/** 替换当前 URL 的模式和会话参数；q=null 表示移除自动提问参数，避免重复发送。 */
function syncQuery(next: { mode?: 'chat' | 'guide'; session?: string; q?: string | null }) {
  const query = { ...route.query }
  if (next.mode === 'guide') query.mode = 'guide'
  else delete query.mode
  if (next.session) query.session = next.session
  else delete query.session
  if (next.q === null) delete query.q
  void router.replace({ query })
}

const CHAT_BOOT =
  '我会先检索商品事实、说明书和售后政策，再给出可追溯的回答。没有依据时会明确拒答。'

/** 通过 hydrate 注入固定欢迎语；这条消息不是模型生成结果或检索证据。 */
function seedChatBoot() {
  hydrate(
    [
      {
        id: `boot-${sessionId.value}`,
        role: 'assistant',
        text: CHAT_BOOT,
      },
    ],
    sessionId.value,
  )
}

function startChat() {
  mode.value = 'chat'
  resetChat()
  sessionId.value = createAssistantSessionId()
  seedChatBoot()
  syncQuery({ mode: 'chat', session: sessionId.value, q: null })
}

function startGuide() {
  mode.value = 'guide'
  resetGuide()
  sessionId.value = createAssistantSessionId()
  syncQuery({ mode: 'guide', session: sessionId.value, q: null })
}

function newConversation() {
  if (mode.value === 'guide') startGuide()
  else startChat()
  notify.info('已开始新对话')
}

function setMode(next: 'chat' | 'guide') {
  if (next === mode.value) return
  if (next === 'guide') startGuide()
  else startChat()
}

/** 快捷问题总是走问答模式，必要时新建问答会话；发送完成后保存并滚动。 */
async function ask(prompt: string) {
  const q = prompt.trim()
  if (!q) return
  if (mode.value !== 'chat') startChat()
  composer.value = ''
  await sendChat(q)
  persistChat()
  scrollFlow()
}

/** 按当前模式分发草稿，完成后写本地会话；忙碌/并发的实际控制由组合函数负责。 */
async function onSend() {
  const q = composer.value.trim()
  if (!q) return
  composer.value = ''
  if (mode.value === 'guide') {
    await sendGuide(q)
    persistGuide()
  } else {
    await sendChat(q)
    persistChat()
  }
  scrollFlow()
}

async function pickChip(message: GuideMessage, chip: { label: string; value: string }) {
  await onChip(message, chip)
  persistGuide()
  scrollFlow()
}

/** 使用本地消息或导购快照恢复界面；缺少内容时重置该模式，不在这里从服务端补拉消息。 */
function openSession(record: AssistantSessionRecord) {
  sessionId.value = record.id
  mode.value = record.mode
  if (record.mode === 'guide') {
    const snap = record.guideSnapshot
    if (snap?.messages?.length) {
      hydrateGuide({
        messages: snap.messages as GuideMessage[],
        slots: snap.slots as GuideSlots,
        round: snap.round,
        finished: snap.finished,
      })
    } else {
      resetGuide()
    }
  } else if (record.messages?.length) {
    hydrate(record.messages, record.id)
  } else {
    resetChat()
    sessionId.value = record.id
  }
  syncQuery({ mode: record.mode, session: record.id, q: null })
}

/** 优先显示关联商品，否则取推荐结果；失败清空卡片，卡片推荐不自动成为问答商品上下文。 */
async function loadFeatured() {
  try {
    if (productId.value) {
      const detail = await fetchProductDetail(productId.value)
      if (detail) {
        featured.value = detail
        return
      }
    }
    const recs = await fetchHomeRecommendations()
    featured.value = recs.find((item) => item.channel === 'POPULAR')?.product || recs[0]?.product || null
  } catch {
    featured.value = null
  }
}

function clearProductContext() {
  const nextQuery = { ...route.query }
  delete nextQuery.productId
  delete nextQuery.product
  void router.replace({ query: nextQuery })
  void loadFeatured()
  notify.info('已清除商品关联，恢复全店问答')
}

watch(
  () =>
    mode.value === 'chat'
      ? chatMessages.value.map((item) => `${item.id}:${item.text.length}:${item.streaming}`).join('|')
      : guideMessages.value.map((item) => item.id).join('|'),
  () => scrollFlow(),
)

/** 登录后读取列表首条订单号作为快捷提问线索；这里没有另行按时间排序。 */
async function loadLatestOrderNo() {
  if (!auth.isLoggedIn) {
    latestOrderNo.value = ''
    return
  }
  try {
    const orders = await listOrders('ALL')
    latestOrderNo.value = orders[0]?.orderNo || ''
  } catch {
    latestOrderNo.value = ''
  }
}

/** 先读取本地历史并加载卡片/订单，再处理兼容的会话与问题参数；已有保存会话时不自动发送 URL 问题。 */
onMounted(async () => {
  loadHistory()
  await Promise.all([loadFeatured(), loadLatestOrderNo()])
  const savedId =
    typeof route.query.session === 'string'
      ? route.query.session
      : typeof route.query.sessionId === 'string'
        ? route.query.sessionId
        : ''
  const saved = savedId ? getAssistantSession(savedId, auth.user?.id) : null
  if (saved) openSession(saved)
  else if (route.query.mode === 'guide') startGuide()
  const q =
    typeof route.query.q === 'string'
      ? route.query.q.trim()
      : typeof route.query.query === 'string'
        ? route.query.query.trim()
        : ''
  if (q && !saved) await ask(q)
})
</script>

<template>
  <div class="assistant-page">
    <div class="assistant-workbench">
      <aside class="chat-side">
        <div class="chat-side__top">
          <strong>对话</strong>
          <button class="chat-new" type="button" title="新建对话" aria-label="新建对话" @click="newConversation">
            <span aria-hidden="true">＋</span>
          </button>
        </div>
        <div class="chat-history">
          <p v-if="!todayHistory.length && !recentHistory.length" class="chat-history__empty">
            暂无历史对话 · 发起后会显示在这里
          </p>
          <template v-if="todayHistory.length">
            <p class="chat-side__label">今天</p>
            <button
              v-for="item in todayHistory"
              :key="item.id"
              type="button"
              class="chat-history__item"
              :class="{ active: item.id === sessionId }"
              @click="openSession(item)"
            >
              <strong>{{ item.title }}</strong>
              <span>{{ sessionStamp(item.updatedAt) }}</span>
            </button>
          </template>
          <template v-if="recentHistory.length">
            <p class="chat-side__label">最近</p>
            <button
              v-for="item in recentHistory"
              :key="item.id"
              type="button"
              class="chat-history__item"
              :class="{ active: item.id === sessionId }"
              @click="openSession(item)"
            >
              <strong>{{ item.title }}</strong>
              <span>{{ sessionStamp(item.updatedAt) }}</span>
            </button>
          </template>
        </div>
        <div class="chat-side__quick">
          <p class="chat-side__label">快捷提问</p>
          <button v-for="item in QUICK_ASKS" :key="item.label" type="button" @click="ask(item.prompt)">
            {{ item.label }}
          </button>
        </div>
        <p class="chat-side__foot">
          <span></span>
          {{
            runtimeConfig.VITE_USE_REAL_ORDER_API || runtimeConfig.VITE_USE_REAL_PRODUCT_API
              ? '物流/库存读订单或商品详情；知识库/RAG 仍为演示'
              : '商品知识库与订单数据已连接（演示）'
          }}
        </p>
      </aside>

      <section class="chat-main">
        <header class="chat-head">
          <div class="chat-head__copy">
            <h1>{{ mode === 'guide' ? '智能导购' : '商品问答' }}</h1>
            <p>{{ mode === 'guide' ? '通过预算和场景逐步筛选商品' : '引用商品资料与售后政策回答' }}</p>
            <div v-if="mode === 'chat' && productId && featured" class="chat-product-context">
              <span class="chat-product-context__tag">📌 关联商品</span>
              <RouterLink :to="`/product/${productId}`" class="chat-product-context__link">
                {{ featured.title }} →
              </RouterLink>
              <button
                type="button"
                class="chat-product-context__clear"
                title="清除商品关联，恢复全店问答"
                aria-label="清除商品关联"
                @click="clearProductContext"
              >
                ✕
              </button>
            </div>
            <div class="chat-status" role="status">
              <span class="pulse" aria-hidden="true"></span>
              <span>{{ statusText }}</span>
            </div>
          </div>
          <div class="seg" role="tablist" aria-label="助手模式">
            <button type="button" role="tab" :aria-selected="mode === 'chat'" :class="{ active: mode === 'chat' }" @click="setMode('chat')">
              商品问答
            </button>
            <button type="button" role="tab" :aria-selected="mode === 'guide'" :class="{ active: mode === 'guide' }" @click="setMode('guide')">
              智能导购
            </button>
          </div>
        </header>

        <div v-if="mode === 'guide' && guideActiveSlots.length" class="guide-slot-banner" aria-label="当前已提取偏好">
          <div class="guide-slot-banner__intro">
            <span class="guide-slot-banner__dot" aria-hidden="true"></span>
            <span class="guide-slot-banner__title">已提取槽位</span>
          </div>
          <div class="guide-slot-banner__chips">
            <span
              v-for="item in guideActiveSlots"
              :key="item.key"
              class="slot-chip"
            >
              <span class="slot-chip__name">{{ item.label }}：</span>
              <span class="slot-chip__val">{{ item.value }}</span>
              <button
                type="button"
                class="slot-chip__close"
                :disabled="guideBusy"
                :aria-label="`取消${item.label}限制`"
                :title="`取消${item.label}限制`"
                @click="handleRelaxGuideSlot(item.key)"
              >
                ×
              </button>
            </span>
          </div>
          <button
            type="button"
            class="guide-slot-banner__clear"
            :disabled="guideBusy"
            title="清空全部已提取条件"
            @click="handleRelaxGuideSlot('all')"
          >
            重置
          </button>
        </div>

        <div ref="flowEl" class="chat-flow" aria-live="polite">
          <div v-if="showWelcome" class="assistant-welcome">
            <div class="assistant-welcome__top">
              <div class="assistant-welcome__copy">
                <p class="assistant-welcome__eyebrow">智购 AI</p>
                <h2>今天想买点什么？</h2>
                <p>告诉我预算和使用场景，也可以直接查询商品、订单与售后。</p>
                <div class="assistant-capabilities" aria-label="助手能力">
                  <span>商品资料</span><span>实时订单</span><span>售后政策</span>
                </div>
              </div>
              <RouterLink
                v-if="featured"
                class="assistant-featured"
                :to="`/product/${featured.id}`"
                :aria-label="`查看${featured.title}`"
              >
                <img :src="featured.cover" :alt="featured.title" />
                <span>
                  <small>当前热门</small>
                  <strong>{{ featured.title }}</strong>
                  <b>进一步了解&nbsp;›</b>
                </span>
              </RouterLink>
            </div>
            <div class="assistant-starters">
              <button v-for="item in STARTERS" :key="item.title" type="button" @click="ask(item.prompt)">
                <strong>{{ item.title }}</strong>
                <span>{{ item.text }}</span>
              </button>
              <button type="button" @click="setMode('guide')">
                <strong>智能导购</strong>
                <span>根据预算筛选商品</span>
              </button>
            </div>
          </div>

          <template v-else-if="mode === 'chat'">
            <div v-for="message in chatMessages" :key="message.id" class="msg" :class="{ 'msg--user': message.role === 'user' }">
              <div class="msg__avatar" aria-hidden="true">{{ message.role === 'user' ? '我' : '智' }}</div>
              <div>
                <div class="msg__author">{{ message.role === 'user' ? '你' : '智购 AI' }}</div>
                <div
                  v-if="message.streaming && !message.text"
                  class="msg__bubble"
                >
                  <span class="typing"><i></i><i></i><i></i></span>
                </div>
                <div v-else class="msg__bubble" :class="{ msg__refuse: message.refused }">{{ message.text }}</div>
                <p v-if="message.toolResult" class="caption">
                  {{ message.toolResult.source }} ·
                  {{ message.toolResult.fields.map((field) => `${field.label} ${field.value}`).join('，') }}
                </p>
                <div v-if="message.citations?.length" class="msg__cite">
                  <RouterLink
                    v-for="(cite, index) in message.citations"
                    :key="`${cite.sourceFile}-${index}`"
                    :to="cite.productId ? `/product/${cite.productId}` : '/search'"
                    :aria-label="`查看引用：${cite.sourceFile}`"
                  >
                    <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" aria-hidden="true">
                      <path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z" />
                      <path d="M14 2v6h6" />
                    </svg>
                    <span>{{ cite.sourceFile }}{{ citationVersionLabel(cite.version) }}{{ cite.page ? ` · ${cite.page}` : '' }}{{ cite.score != null ? ` · 相关度 ${cite.score.toFixed(2)}` : '' }}</span>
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
              </div>
            </div>
          </template>

          <template v-else>
            <div v-for="message in guideMessages" :key="message.id" class="msg" :class="{ 'msg--user': message.role === 'user' }">
              <div class="msg__avatar" aria-hidden="true">{{ message.role === 'user' ? '我' : '智' }}</div>
              <div>
                <div class="msg__author">{{ message.role === 'user' ? '你' : '智购 AI' }}</div>
                <div class="msg__bubble">{{ message.text }}</div>
                <div v-if="message.chips?.length && !message.answered" class="quick-replies">
                  <button
                    v-for="chip in message.chips"
                    :key="chip.value"
                    type="button"
                    class="chip"
                    :disabled="guideBusy"
                    @click="pickChip(message, chip)"
                  >
                    {{ chip.label }}
                  </button>
                </div>
                <div v-if="message.recommendations?.length" class="grec">
                  <div v-for="item in message.recommendations" :key="item.product.id" class="grec__card">
                    <img :src="item.product.cover" :alt="item.product.title" loading="lazy" />
                    <div class="grec__body">
                      <span class="grec__title">{{ item.product.title }}</span>
                      <div class="grec__row">
                        <span class="price"><small>¥</small>{{ Math.round(Number(item.product.price)) }}</span>
                        <span class="tag" :class="item.stockLabel === '现货' ? 'tag--green' : 'tag--amber'">{{ item.stockLabel }}</span>
                      </div>
                      <p class="grec__reason">{{ item.reason }}</p>
                      <div class="grec__actions">
                        <RouterLink class="grec__detail" :to="`/product/${item.product.id}`">看详情</RouterLink>
                        <button
                          class="add-cart"
                          :class="{
                            'add-cart--added': addedIds.has(item.product.id),
                            'add-cart--loading': addingId === item.product.id,
                          }"
                          type="button"
                          :disabled="addingId === item.product.id"
                          :aria-label="`将${item.product.title}加入购物车`"
                          :title="addedIds.has(item.product.id) ? '已加入购物车' : '加入购物车'"
                          @click="handleAddCart(item.product)"
                        >
                          加购
                        </button>
                      </div>
                    </div>
                  </div>
                </div>
                <table v-if="message.comparison?.length" class="cmp">
                  <thead>
                    <tr>
                      <th>对比项</th>
                      <th v-for="item in message.recommendations" :key="item.product.id">{{ item.product.title }}</th>
                    </tr>
                  </thead>
                  <tbody>
                    <tr v-for="row in message.comparison" :key="row.label">
                      <th>{{ row.label }}</th>
                      <td v-for="(value, index) in row.values" :key="index">{{ value }}</td>
                    </tr>
                  </tbody>
                </table>
                <p v-if="message.recommendations?.length" class="caption">推荐基于商品库检索与知识文档生成；价格与库存以结算页实时确认为准。</p>
              </div>
            </div>
            <div v-if="guideBusy" class="msg">
              <div class="msg__avatar" aria-hidden="true">智</div>
              <div>
                <div class="msg__author">智购 AI</div>
                <div class="msg__bubble"><span class="typing"><i></i><i></i><i></i></span></div>
              </div>
            </div>
          </template>
        </div>

        <form class="chat-input" @submit.prevent="onSend">
          <input
            v-model="composer"
            maxlength="240"
            autocomplete="off"
            :disabled="mode === 'chat' ? chatBusy : guideBusy"
            :placeholder="composerPlaceholder"
            aria-label="向 AI 购物助手提问"
          />
          <button
            type="button"
            class="chat-send chat-send--ghost"
            :disabled="mode !== 'chat' || !chatBusy"
            aria-label="停止生成"
            @click="stopChat"
          >
            停
          </button>
          <button
            class="chat-send"
            type="submit"
            :disabled="(mode === 'chat' ? chatBusy : guideBusy) || !composer.trim()"
            aria-label="发送"
          >
            <span aria-hidden="true">↑</span>
          </button>
        </form>
      </section>
    </div>
  </div>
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
  max-width: 500px;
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
.guide-slot-banner {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 16px;
  background: #fbfbfd;
  border-bottom: 1px solid #e5e5ea;
  font-size: 12px;
  overflow-x: auto;
  white-space: nowrap;
}
.guide-slot-banner__intro {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: #86868b;
  flex-shrink: 0;
}
.guide-slot-banner__dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #34c759;
}
.guide-slot-banner__title {
  font-weight: 500;
  font-size: 12px;
}
.guide-slot-banner__chips {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  flex: 1;
  overflow-x: auto;
}
.slot-chip {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  padding: 2px 8px;
  background: #f2f2f7;
  border: 1px solid #d2d2d7;
  border-radius: 12px;
  font-size: 12px;
  color: #1d1d1f;
  line-height: 1.4;
  flex-shrink: 0;
}
.slot-chip__name {
  color: #86868b;
}
.slot-chip__val {
  font-weight: 500;
}
.slot-chip__close {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 14px;
  height: 14px;
  margin-left: 2px;
  border: none;
  background: transparent;
  color: #86868b;
  font-size: 13px;
  line-height: 1;
  border-radius: 50%;
  cursor: pointer;
  padding: 0;
  transition: all 0.15s ease;
}
.slot-chip__close:hover:not(:disabled) {
  background: #e5e5ea;
  color: #1d1d1f;
}
.guide-slot-banner__clear {
  border: none;
  background: transparent;
  color: #0066cc;
  font-size: 12px;
  cursor: pointer;
  padding: 2px 6px;
  border-radius: 4px;
  flex-shrink: 0;
}
.guide-slot-banner__clear:hover:not(:disabled) {
  text-decoration: underline;
}
.chat-product-context {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  background: var(--surface-subtle, rgba(0, 113, 227, 0.08));
  border: 1px solid var(--primary-soft, rgba(0, 113, 227, 0.2));
  border-radius: 999px;
  padding: 2px 10px 2px 8px;
  font-size: 12px;
  margin-top: 4px;
}
.chat-product-context__tag {
  color: var(--primary, #0071e3);
  font-weight: 600;
}
.chat-product-context__link {
  color: var(--primary, #0071e3);
  text-decoration: none;
  font-weight: 500;
  max-width: 220px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.chat-product-context__link:hover {
  text-decoration: underline;
}
.chat-product-context__clear {
  border: none;
  background: transparent;
  color: var(--muted, #86868b);
  cursor: pointer;
  padding: 0 2px;
  font-size: 12px;
  line-height: 1;
  display: inline-flex;
  align-items: center;
}
.chat-product-context__clear:hover {
  color: var(--danger, #ff3b30);
}
</style>
