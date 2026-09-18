<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { ChatDotRound, VideoPause } from '@element-plus/icons-vue'
import { storeToRefs } from 'pinia'
import { useAssistantUiStore } from '@/stores/assistantUi'
import { useAssistantChat } from '@/composables/useAssistantChat'
import { demoProductDetails } from '@/mocks/demo-data'
import AssistantStatusBar from '@/components/ai/AssistantStatusBar.vue'
import CitationList from '@/components/ai/CitationList.vue'
import RefusalPanel from '@/components/ai/RefusalPanel.vue'
import ToolResultCard from '@/components/ai/ToolResultCard.vue'

const ui = useAssistantUiStore()
const { drawerOpen, productId, draftQuestion } = storeToRefs(ui)

const productIdRef = computed(() => productId.value)
const { status, statusLabel, messages, toolName, traceId, busy, send, stop } = useAssistantChat({
  productId: productIdRef,
})
const composer = ref('')
const scroller = ref<HTMLElement | null>(null)

const contextProduct = computed(
  () => demoProductDetails.find((p) => p.id === productId.value) || demoProductDetails[0],
)

watch(drawerOpen, async (open) => {
  if (!open) return
  if (draftQuestion.value) {
    composer.value = draftQuestion.value
    ui.draftQuestion = ''
  }
  await nextTick()
  scrollBottom()
})

watch(
  () => messages.value.map((m) => m.text).join('').length,
  () => scrollBottom(),
)

function scrollBottom() {
  nextTick(() => {
    scroller.value?.scrollTo({ top: scroller.value.scrollHeight, behavior: 'smooth' })
  })
}

async function onSend() {
  const q = composer.value
  composer.value = ''
  await send(q)
}

function onClose() {
  stop()
  ui.closeDrawer()
}
</script>

<template>
  <el-drawer
    v-model="drawerOpen"
    size="460px"
    direction="rtl"
    class="assistant-drawer"
    :destroy-on-close="false"
    @close="onClose"
  >
    <template #header>
      <div class="drawer-head">
        <p class="typo-micro">C12 · 商品上下文问答</p>
        <strong>智购 AI</strong>
      </div>
    </template>

    <div class="context">
      <img :src="contextProduct.cover" :alt="contextProduct.title" />
      <div>
        <strong>{{ contextProduct.title }}</strong>
        <p class="typo-caption">{{ contextProduct.brand }} · ¥{{ contextProduct.price }}</p>
      </div>
    </div>

    <AssistantStatusBar
      :status="status"
      :label="statusLabel"
      :tool-name="toolName"
      :trace-id="traceId"
    />

    <div ref="scroller" class="messages" aria-live="polite">
      <article v-for="m in messages" :key="m.id" class="msg" :class="'msg--' + m.role">
        <RefusalPanel v-if="m.refused" :text="m.text" />
        <template v-else>
          <div class="bubble" :class="{ streaming: m.streaming }">{{ m.text || '…' }}</div>
          <ToolResultCard v-if="m.toolResult" :result="m.toolResult" />
          <CitationList v-if="m.citations?.length" :citations="m.citations" />
          <p v-if="m.traceId" class="typo-micro trace">traceId {{ m.traceId }}</p>
        </template>
      </article>
    </div>

    <form class="composer" @submit.prevent="onSend">
      <el-input
        v-model="composer"
        type="textarea"
        :autosize="{ minRows: 2, maxRows: 4 }"
        maxlength="240"
        placeholder="问这款商品的规格、售后或库存"
        :disabled="busy"
        @keyup.enter.exact.prevent="onSend"
      />
      <div class="composer__actions">
        <el-button v-if="busy" :icon="VideoPause" @click="stop()">停止</el-button>
        <el-button
          class="btn-ai"
          native-type="submit"
          :icon="ChatDotRound"
          :loading="busy"
          :disabled="!composer.trim()"
        >
          发送
        </el-button>
      </div>
    </form>
  </el-drawer>
</template>

<style scoped>
.drawer-head p {
  margin: 0 0 2px;
  color: var(--ai);
  font-family: var(--font-mono);
}

.drawer-head strong {
  font-size: 18px;
}

.context {
  display: grid;
  grid-template-columns: 56px 1fr;
  gap: 12px;
  padding: 12px;
  border: 1px solid var(--border);
  border-radius: 10px;
  background: var(--brand-soft);
}

.context img {
  width: 56px;
  height: 56px;
  object-fit: cover;
  border-radius: 6px;
}

.context strong {
  display: block;
  font-size: 14px;
}

.context p {
  margin: 4px 0 0;
}

.messages {
  height: calc(100vh - 340px);
  min-height: 280px;
  overflow-y: auto;
  margin: 14px 0;
  padding-right: 4px;
}

.msg {
  margin-bottom: 16px;
}

.msg--user {
  display: flex;
  justify-content: flex-end;
}

.msg--user .bubble {
  max-width: 92%;
  background: var(--brand);
  color: #fff;
  border-color: var(--brand);
}

.bubble {
  padding: 10px 12px;
  border: 1px solid var(--border);
  border-left: 3px solid var(--ai);
  border-radius: 10px;
  background: var(--bg-surface);
  white-space: pre-wrap;
  line-height: 1.55;
}

.bubble.streaming::after {
  content: '|';
  margin-left: 2px;
  animation: blink 1s step-end infinite;
}

@keyframes blink {
  50% {
    opacity: 0;
  }
}

.trace {
  margin: 6px 0 0;
  font-family: var(--font-mono);
  color: var(--ink-tertiary);
}

.composer {
  display: grid;
  gap: 10px;
}

.composer__actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}
</style>
