<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { RouterLink, useRoute } from 'vue-router'
import { fetchProductDetail } from '@/api/domains/catalog/catalog.api'
import { useAssistantChat } from '@/composables/useAssistantChat'
import { useAssistantUiStore } from '@/stores/assistantUi'
import { useAuthStore } from '@/stores/auth'
import type { ProductSummary } from '@/types/catalog'
import {
  createAssistantSessionId,
  inferChatKind,
  upsertAssistantSession,
} from '@/utils/assistant-sessions'
import { displayPrice } from '@/utils/catalog'

const STARTERS = ['这款的保修政策是什么？', '现在有库存吗？', '能同时连两台设备吗？']

const ui = useAssistantUiStore()
const auth = useAuthStore()
const route = useRoute()
const productId = computed(() => ui.productId)
const dialogEl = ref<HTMLDialogElement | null>(null)
const composer = ref('')
const scroller = ref<HTMLElement | null>(null)
const product = ref<ProductSummary | null>(null)
const persistId = ref(createAssistantSessionId())

const { statusLabel, messages, sessionId, busy, send, stop, reset } = useAssistantChat({
  productId,
})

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
  (path) => {
    if (path.startsWith('/assistant') && ui.drawerOpen) requestClose()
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
            {{ cite.sourceFile }}{{ cite.page ? ` · ${cite.page}` : '' }}
          </RouterLink>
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
