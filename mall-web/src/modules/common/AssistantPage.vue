<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
import {
  ChatDotRound,
  CircleCheck,
  Plus,
  Promotion,
  Right,
  User,
  VideoPause,
} from '@element-plus/icons-vue'
import { useRoute, useRouter } from 'vue-router'
import { demoProductDetails } from '@/mocks/demo-data'
import { useAssistantChat } from '@/composables/useAssistantChat'
import AssistantStatusBar from '@/components/ai/AssistantStatusBar.vue'
import CitationList from '@/components/ai/CitationList.vue'
import RefusalPanel from '@/components/ai/RefusalPanel.vue'
import ToolResultCard from '@/components/ai/ToolResultCard.vue'
import GuideMode from '@/components/ai/GuideMode.vue'
import noEvidenceIllustration from '@/assets/illustrations/ill-ai-no-evidence.svg'

const router = useRouter()
const route = useRoute()

const mode = ref<'chat' | 'guide'>(
  route.query.mode === 'guide' ? 'guide' : 'chat',
)

const productId = computed(() =>
  typeof route.query.productId === 'string' ? route.query.productId : undefined,
)

const {
  status,
  statusLabel,
  messages,
  toolName,
  traceId,
  busy,
  send,
  stop,
  reset,
} = useAssistantChat({ productId })

const composer = ref('')
const conversation = ref<HTMLElement | null>(null)

const featuredProduct = computed(
  () => demoProductDetails.find((p) => p.id === productId.value) || demoProductDetails[0],
)

const chatMessages = computed(() => messages.value.filter((message) => message.id !== 'welcome'))

const prompts = [
  '通勤降噪耳机怎么选？',
  '智听 Pro 能同时连两台设备吗？',
  '这款耳机的保修政策是什么？',
  '现在有库存吗？',
]

function scrollToBottom() {
  nextTick(() => {
    conversation.value?.scrollTo({
      top: conversation.value.scrollHeight,
      behavior: window.matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth',
    })
  })
}

watch(
  () => messages.value.map((m) => `${m.id}:${m.text.length}:${m.streaming}`).join('|'),
  () => scrollToBottom(),
)

function usePrompt(prompt: string) {
  composer.value = prompt
  onSend()
}

async function onSend() {
  const q = composer.value
  if (!q.trim() || busy.value) return
  composer.value = ''
  await send(q)
}

function resetConversation() {
  composer.value = ''
  reset()
  scrollToBottom()
}

onMounted(async () => {
  const q = typeof route.query.q === 'string' ? route.query.q : ''
  if (q) {
    composer.value = q
    await onSend()
    router.replace({ path: '/assistant', query: { productId: productId.value } })
  }
})

onUnmounted(() => {
  stop()
})
</script>

<template>
  <div class="assistant-page">
    <aside class="assistant-side">
      <div class="assistant-side__brand">
        <span class="assistant-side__mark" aria-hidden="true">
          <el-icon><ChatDotRound /></el-icon>
        </span>
        <div>
          <strong>智购智能助手</strong>
          <p>基于你的购物上下文</p>
        </div>
      </div>

      <section class="assistant-side__section">
        <p class="assistant-side__label">正在了解</p>
        <button
          class="context-product"
          type="button"
          @click="router.push('/product/' + featuredProduct.id)"
        >
          <img :src="featuredProduct.cover" :alt="featuredProduct.title" />
          <span>
            <strong>{{ featuredProduct.title }}</strong>
            <small>{{ featuredProduct.brand }} · ¥{{ featuredProduct.price }}</small>
          </span>
        </button>
      </section>

      <section class="assistant-side__section">
        <p class="assistant-side__label">快速提问</p>
        <button
          v-for="prompt in prompts"
          :key="prompt"
          type="button"
          class="prompt"
          :disabled="busy"
          @click="usePrompt(prompt)"
        >
          <strong>{{ prompt }}</strong>
          <el-icon aria-hidden="true"><Right /></el-icon>
        </button>
      </section>

      <div class="assistant-side__health">
        <span class="assistant-side__online">
          <el-icon aria-hidden="true"><CircleCheck /></el-icon>
          服务已就绪
        </span>
        <p>回答范围仅限可检索的商品与知识来源</p>
      </div>
    </aside>

    <section class="assistant-workspace">
      <header class="assistant-head">
        <div class="assistant-head__copy">
          <p>智能购物顾问</p>
          <h1>{{ mode === 'chat' ? '今天想了解什么？' : '一起找到更合适的商品' }}</h1>
          <span>
            {{ mode === 'chat'
              ? '回答会标注资料来源，也可以查询实时库存。'
              : '说说你的预算和使用场景，我会逐步帮你缩小选择。' }}
          </span>
        </div>
        <div class="assistant-head__actions">
          <div class="mode-switch" role="tablist" aria-label="助手模式切换">
            <button
              type="button"
              role="tab"
              class="mode-switch__btn"
              :class="{ active: mode === 'chat' }"
              :aria-selected="mode === 'chat'"
              @click="mode = 'chat'"
            >
              问答模式
            </button>
            <button
              type="button"
              role="tab"
              class="mode-switch__btn"
              :class="{ active: mode === 'guide' }"
              :aria-selected="mode === 'guide'"
              @click="mode = 'guide'"
            >
              导购模式
            </button>
          </div>
          <template v-if="mode === 'chat'">
            <el-button v-if="busy" :icon="VideoPause" @click="stop()">停止生成</el-button>
            <el-button text :icon="Plus" @click="resetConversation">新会话</el-button>
          </template>
        </div>
      </header>

      <GuideMode v-if="mode === 'guide'" />

      <template v-else>
      <AssistantStatusBar
        :status="status"
        :label="statusLabel"
        :tool-name="toolName"
        :trace-id="traceId"
      />

      <div ref="conversation" class="conversation" aria-live="polite">
        <div v-if="chatMessages.length === 0" class="assistant-welcome">
          <span class="assistant-welcome__mark" aria-hidden="true">
            <el-icon><ChatDotRound /></el-icon>
          </span>
          <h2>从一个问题开始</h2>
          <p>规格、使用体验、售后政策或购买建议，都可以直接问。</p>
          <div class="assistant-welcome__prompts" aria-label="推荐问题">
            <button
              v-for="prompt in prompts.slice(0, 3)"
              :key="prompt"
              type="button"
              :disabled="busy"
              @click="usePrompt(prompt)"
            >
              <span>{{ prompt }}</span>
              <el-icon aria-hidden="true"><Right /></el-icon>
            </button>
          </div>
        </div>
        <article
          v-for="message in chatMessages"
          :key="message.id"
          class="message"
          :class="'message--' + message.role"
        >
          <div class="message__avatar" aria-hidden="true">
            <el-icon v-if="message.role === 'assistant'"><ChatDotRound /></el-icon>
            <el-icon v-else><User /></el-icon>
          </div>
          <div class="message__content">
            <div class="message__label typo-micro">
              {{ message.role === 'assistant' ? '智购 AI' : '你' }}
            </div>

            <RefusalPanel
              v-if="message.refused"
              :text="message.text"
              :illustration="noEvidenceIllustration"
            />
            <template v-else>
              <div
                class="message__bubble"
                :class="{ streaming: message.streaming, degraded: message.degraded }"
              >
                {{ message.text || (message.streaming ? '检索中…' : '') }}
              </div>
              <ToolResultCard v-if="message.toolResult" :result="message.toolResult" />
              <CitationList v-if="message.citations?.length" :citations="message.citations" />
              <p v-if="message.traceId" class="typo-micro message__trace">
                traceId {{ message.traceId }}
              </p>
            </template>
          </div>
        </article>
      </div>

      <form class="composer" @submit.prevent="onSend">
        <label class="sr-only" for="assistant-composer">输入你的问题</label>
        <div class="composer__surface">
          <el-input
            id="assistant-composer"
            v-model="composer"
            class="composer__input"
            type="textarea"
            :autosize="{ minRows: 1, maxRows: 3 }"
            maxlength="240"
            placeholder="问商品规格、使用方法、售后或购买建议"
            :disabled="busy"
            @keyup.enter.exact.prevent="onSend"
          />
          <el-button
            circle
            class="btn-ai composer__send"
            native-type="submit"
            :icon="Promotion"
            :loading="busy"
            :disabled="!composer.trim()"
            aria-label="发送消息"
            title="发送消息"
          />
        </div>
      </form>
      <p class="assistant-disclaimer typo-caption">
        AI 仅基于已检索到的资料回答；不能确认的内容会明确说明。演示流为本地 Mock SSE。
      </p>
      </template>
    </section>
  </div>
</template>

<style scoped>
.assistant-page {
  width: min(calc(100% - 48px), 1180px);
  height: calc(100vh - 186px);
  height: calc(100dvh - 186px);
  min-height: 520px;
  display: grid;
  grid-template-columns: 264px minmax(0, 1fr);
  margin: 8px auto 32px;
  overflow: hidden;
  border: 1px solid #dedede;
  border-radius: 8px;
  background: var(--bg-surface);
  box-shadow: 0 18px 50px rgba(0, 0, 0, 0.06);
}

.assistant-side {
  display: flex;
  flex-direction: column;
  min-width: 0;
  color: var(--ink);
  background: #f5f5f7;
  border-right: 1px solid #dedede;
}

.assistant-side__brand {
  display: flex;
  align-items: center;
  gap: 12px;
  min-height: 88px;
  padding: 20px;
  border-bottom: 1px solid #dedede;
}

.assistant-side__mark {
  display: grid;
  width: 38px;
  height: 38px;
  place-items: center;
  color: #fff;
  background: var(--ink);
  border: 0;
  border-radius: 50%;
  font-size: 17px;
}

.assistant-side__brand p,
.assistant-side__brand strong {
  margin: 0;
}

.assistant-side__brand strong {
  display: block;
  font-size: 15px;
  line-height: 1.3;
}

.assistant-side__brand p {
  margin-top: 3px;
  color: var(--ink-secondary);
  font-size: 12px;
}

.assistant-side__section {
  padding: 20px;
  border-bottom: 1px solid #dedede;
}

.assistant-side__label {
  margin: 0 0 12px;
  color: var(--ink-secondary);
  font-size: 12px;
  font-weight: 600;
}

.context-product {
  display: grid;
  grid-template-columns: 54px minmax(0, 1fr);
  gap: 10px;
  width: 100%;
  padding: 9px;
  text-align: left;
  color: var(--ink);
  border: 1px solid #dedede;
  border-radius: 8px;
  background: #fff;
  cursor: pointer;
  transition: border-color 180ms ease, background-color 180ms ease;
}

.context-product:hover {
  border-color: #b8b8bd;
  background: #fbfbfd;
}

.context-product:focus-visible,
.prompt:focus-visible,
.mode-switch__btn:focus-visible,
.assistant-welcome__prompts button:focus-visible {
  outline: 2px solid var(--focus);
  outline-offset: 2px;
}

.context-product img {
  width: 54px;
  height: 54px;
  object-fit: cover;
  border-radius: 6px;
}

.context-product strong,
.context-product small {
  display: block;
}

.context-product strong {
  overflow: hidden;
  font-size: 13px;
  line-height: 1.4;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.context-product small {
  margin-top: 4px;
  color: var(--ink-secondary);
  font-size: 11px;
}

.prompt {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 18px;
  align-items: center;
  gap: 8px;
  width: 100%;
  min-height: 44px;
  padding: 9px 0;
  text-align: left;
  color: var(--ink-secondary);
  border: 0;
  border-top: 1px solid #dedede;
  background: transparent;
  cursor: pointer;
  transition: color 180ms ease;
}

.prompt:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.prompt:hover:not(:disabled) {
  color: var(--ink);
}

.prompt > .el-icon {
  color: var(--ink-tertiary);
}

.prompt strong {
  font-size: 13px;
  line-height: 1.5;
  font-weight: 500;
}

.assistant-side__health {
  margin-top: auto;
  padding: 18px 20px;
  border-top: 1px solid #dedede;
}

.assistant-side__online {
  display: flex;
  align-items: center;
  gap: 6px;
  color: var(--success);
  font-size: 12px;
  font-weight: 600;
}

.assistant-side__health p {
  margin: 8px 0 0;
  color: var(--ink-tertiary);
  font-size: 11px;
  line-height: 1.5;
}

.assistant-workspace {
  display: flex;
  min-width: 0;
  min-height: 0;
  flex-direction: column;
  overflow: hidden;
  background: #fff;
}

.assistant-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  padding: 22px 32px 20px;
  border-bottom: 1px solid #e5e5e7;
}

.assistant-head__copy p,
.assistant-head__copy h1,
.assistant-head__copy span {
  margin: 0;
}

.assistant-head__copy p {
  margin-bottom: 4px;
  color: var(--ink-secondary);
  font-size: 12px;
  font-weight: 600;
}

.assistant-head__copy h1 {
  font-size: 26px;
  line-height: 1.2;
  letter-spacing: 0;
}

.assistant-head__copy span {
  display: block;
  margin-top: 6px;
  color: var(--ink-secondary);
  font-size: 13px;
}

.assistant-head__actions {
  display: flex;
  align-items: center;
  gap: 10px;
}

.assistant-head__actions :deep(.el-button) {
  min-height: 44px;
}

.mode-switch {
  display: inline-flex;
  padding: 2px;
  background: #ececef;
  border-radius: 8px;
}

.mode-switch__btn {
  min-height: 44px;
  padding: 0 14px;
  font-size: 13px;
  font-weight: 600;
  color: var(--ink-secondary);
  background: transparent;
  border: 0;
  border-radius: 6px;
  cursor: pointer;
  transition: background 0.15s ease, color 0.15s ease, box-shadow 0.15s ease;
}

.mode-switch__btn:hover {
  color: var(--ink);
}

.mode-switch__btn.active {
  color: var(--ink);
  background: #fff;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.14);
}

.conversation {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  width: min(calc(100% - 64px), 780px);
  margin: 0 auto;
  padding: 24px 0;
  scroll-behavior: smooth;
  scrollbar-width: thin;
  scrollbar-color: #d2d2d7 transparent;
}

.assistant-welcome {
  display: flex;
  min-height: 100%;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 8px 0 20px;
  text-align: center;
}

.assistant-welcome__mark {
  display: grid;
  width: 44px;
  height: 44px;
  place-items: center;
  color: #fff;
  background: var(--ink);
  border-radius: 50%;
  font-size: 19px;
}

.assistant-welcome h2 {
  margin: 16px 0 0;
  font-size: 24px;
  line-height: 1.25;
  letter-spacing: 0;
}

.assistant-welcome > p {
  margin: 8px 0 0;
  color: var(--ink-secondary);
  font-size: 14px;
}

.assistant-welcome__prompts {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px;
  width: 100%;
  margin-top: 24px;
}

.assistant-welcome__prompts button {
  display: flex;
  min-width: 0;
  min-height: 64px;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 12px;
  color: var(--ink);
  text-align: left;
  background: #f5f5f7;
  border: 1px solid transparent;
  border-radius: 8px;
  cursor: pointer;
  transition: background-color 180ms ease, border-color 180ms ease;
}

.assistant-welcome__prompts button:hover:not(:disabled) {
  background: #fff;
  border-color: #c7c7cc;
}

.assistant-welcome__prompts button:disabled {
  cursor: not-allowed;
  opacity: 0.55;
}

.assistant-welcome__prompts span {
  font-size: 12px;
  line-height: 1.45;
}

.assistant-welcome__prompts .el-icon {
  flex: 0 0 auto;
  color: var(--ink-tertiary);
}

.message {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  max-width: 88%;
  margin-bottom: 26px;
}

.message--user {
  flex-direction: row-reverse;
  margin-left: auto;
}

.message__avatar {
  display: grid;
  flex: 0 0 32px;
  width: 32px;
  height: 32px;
  place-items: center;
  color: #fff;
  background: var(--ink);
  border-radius: 50%;
}

.message--user .message__avatar {
  color: var(--ink-secondary);
  background: #e8e8ed;
}

.message__content {
  min-width: 0;
}

.message__label {
  margin: 0 0 5px;
  color: var(--ink-tertiary);
}

.message--user .message__label {
  text-align: right;
}

.message__bubble {
  padding: 2px 0;
  white-space: pre-wrap;
  color: var(--ink);
  background: transparent;
  border: 0;
  line-height: 1.7;
}

.message--user .message__bubble {
  padding: 10px 14px;
  color: var(--ink);
  background: #f0f0f2;
  border-radius: 8px;
}

.message__bubble.degraded {
  padding: 10px 12px;
  border-left: 3px solid var(--warning);
  background: #fff8ec;
}

.message__bubble.streaming::after {
  content: '|';
  margin-left: 2px;
  animation: blink 1s step-end infinite;
}

@keyframes blink {
  50% {
    opacity: 0;
  }
}

@media (prefers-reduced-motion: reduce) {
  .conversation {
    scroll-behavior: auto;
  }

  .message__bubble.streaming::after {
    animation: none;
  }
}

.message__trace {
  margin: 6px 0 0;
  font-family: var(--font-mono);
  color: var(--ink-tertiary);
}

.composer {
  width: min(calc(100% - 64px), 780px);
  margin: 0 auto;
  padding-top: 8px;
}

.composer__surface {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 44px;
  align-items: end;
  gap: 8px;
  min-height: 58px;
  padding: 7px 7px 7px 14px;
  background: #fff;
  border: 1px solid #c7c7cc;
  border-radius: 8px;
  box-shadow: 0 8px 24px rgba(0, 0, 0, 0.08);
  transition: border-color 180ms ease, box-shadow 180ms ease;
}

.composer__surface:focus-within {
  border-color: #86868b;
  box-shadow: 0 0 0 3px rgba(0, 0, 0, 0.08), 0 8px 24px rgba(0, 0, 0, 0.08);
}

.composer__input :deep(.el-textarea__inner) {
  min-height: 42px !important;
  padding: 10px 0 !important;
  border: 0 !important;
  border-radius: 0 !important;
  box-shadow: none !important;
  resize: none;
  line-height: 1.5;
}

.composer__send {
  width: 44px;
  min-width: 44px;
  height: 44px;
  min-height: 44px;
  border-radius: 50% !important;
}

.assistant-disclaimer {
  width: min(calc(100% - 64px), 780px);
  margin: 8px auto 14px;
  color: var(--ink-tertiary);
  text-align: center;
}

.sr-only {
  position: absolute;
  width: 1px;
  height: 1px;
  padding: 0;
  margin: -1px;
  overflow: hidden;
  clip: rect(0, 0, 0, 0);
  white-space: nowrap;
  border: 0;
}

@media (max-width: 900px) {
  .assistant-page {
    width: min(calc(100% - 24px), 1180px);
    grid-template-columns: 1fr;
    height: calc(100dvh - 172px);
    min-height: 560px;
  }

  .assistant-side {
    display: none;
  }

  .assistant-head {
    padding-inline: 24px;
  }
}

@media (max-width: 640px) {
  .assistant-page {
    width: 100%;
    min-height: 620px;
    margin-top: 0;
    border-right: 0;
    border-left: 0;
    border-radius: 0;
  }

  .assistant-head {
    flex-direction: column;
    padding: 18px 16px 16px;
  }

  .assistant-head__copy h1 {
    font-size: 22px;
  }

  .assistant-head__actions {
    width: 100%;
    justify-content: space-between;
  }

  .mode-switch {
    flex: 1;
  }

  .mode-switch__btn {
    flex: 1;
    padding-inline: 8px;
  }

  .conversation,
  .composer,
  .assistant-disclaimer {
    width: calc(100% - 32px);
  }

  .assistant-welcome {
    justify-content: flex-start;
    padding-top: 18px;
  }

  .assistant-welcome__prompts {
    grid-template-columns: 1fr;
    margin-top: 18px;
  }

  .assistant-welcome__prompts button {
    min-height: 48px;
  }

  .message {
    max-width: 100%;
  }

  .message__avatar {
    display: none;
  }
}
</style>
