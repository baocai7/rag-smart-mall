<script setup lang="ts">
/**
 * 智购 AI 多轮导购模式组件
 * 支持收集用户偏好槽位、快捷选项追问、多轮商品推荐卡片及参数对比表格展示，并提供一键加购与详情跳转
 */
import { nextTick, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { Check, ChatDotRound, Promotion, Refresh, ShoppingCart, User } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { useShoppingGuide, type GuideMessage } from '@/composables/useShoppingGuide'
import { useCartStore } from '@/stores/cart'
import type { ProductDetail } from '@/types/catalog'

const router = useRouter()
const cart = useCartStore()
const { messages, slotSummary, round, busy, send, onChip, reset, MAX_ROUNDS } = useShoppingGuide()

/** 输入框导购需求文本 */
const composer = ref('')
/** 对话消息滚动容器引用 */
const conversation = ref<HTMLElement | null>(null)
/** 正在执行加购请求的商品 ID */
const addingId = ref<string | null>(null)
/** 刚刚成功加购的商品 ID 集合（用于短暂展示“已加购”反馈态） */
const addedIds = ref<Set<string>>(new Set())

/**
 * 在下次 DOM 更新后将导购对话区域滚动到底部
 * 根据系统减少动画偏好自动选择平滑或即时滚动
 */
function scrollToBottom() {
  nextTick(() => {
    conversation.value?.scrollTo({
      top: conversation.value.scrollHeight,
      behavior: window.matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth',
    })
  })
}

/**
 * 监听导购消息条数变化，新增消息后自动滚到底部
 */
watch(
  () => messages.value.length,
  () => scrollToBottom(),
)

/**
 * 提交输入框中的导购需求文本，发送后清空输入框并滚动到底部
 */
async function onSend() {
  const q = composer.value
  if (!q.trim() || busy.value) return
  composer.value = ''
  await send(q)
  scrollToBottom()
}

/**
 * 点击快捷回答选项芯片，触发导购追问推进并滚动到底部
 * @param msg 当前所属的导购消息对象
 * @param chip 被选中的快捷选项（包含展示文案与值）
 */
async function pickChip(msg: GuideMessage, chip: { label: string; value: string }) {
  await onChip(msg, chip)
  scrollToBottom()
}

/**
 * 跳转到指定商品的详情页
 * @param id 商品 ID
 */
function goProduct(id: string) {
  router.push(`/product/${id}`)
}

/**
 * 将推荐商品直接加入购物车（自动选取首个在售且有库存的 SKU）
 * 成功后短暂标记“已加购”状态并弹出成功提示；无可用 SKU 或失败时给出提示
 * @param product 推荐商品详情对象
 */
async function addCart(product: ProductDetail) {
  const sku = product.skus.find((s) => s.onSale && s.stockHint > 0)
  if (!sku) {
    ElMessage.warning('暂无可加购规格，请进入详情选择')
    return
  }
  addingId.value = product.id
  try {
    await cart.add(product.id, sku.id, 1)
    addedIds.value.add(product.id)
    setTimeout(() => {
      addedIds.value.delete(product.id)
    }, 1800)
    ElMessage.success(`已加入购物车：${product.title}`)
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '加购失败')
  } finally {
    addingId.value = null
  }
}
</script>

<template>
  <div class="guide-mode">
    <header class="guide-head">
      <div class="guide-head__meta">
        <span v-if="slotSummary.length" class="slot-tags" aria-label="已收集的偏好">
          <el-tag v-for="s in slotSummary" :key="s" size="small" effect="plain">{{ s }}</el-tag>
        </span>
        <span class="typo-micro round-hint">第 {{ Math.min(round, MAX_ROUNDS) }}/{{ MAX_ROUNDS }} 轮引导</span>
        <el-button text :icon="Refresh" @click="reset">重新导购</el-button>
      </div>
    </header>

    <div ref="conversation" class="guide-conversation" aria-live="polite">
      <article
        v-for="message in messages"
        :key="message.id"
        class="msg"
        :class="'msg--' + message.role"
      >
        <div class="msg__avatar" aria-hidden="true">
          <el-icon v-if="message.role === 'assistant'"><ChatDotRound /></el-icon>
          <el-icon v-else><User /></el-icon>
        </div>
        <div class="msg__content">
          <div class="msg__label typo-micro">{{ message.role === 'assistant' ? '智购导购' : '你' }}</div>

          <div
            class="msg__bubble"
            :class="{
              'msg__bubble--notice': message.kind === 'notice',
            }"
          >
            {{ message.text }}
          </div>

          <div v-if="message.chips?.length && !message.answered" class="chips" role="group" aria-label="快捷回答">
            <button
              v-for="chip in message.chips"
              :key="chip.value"
              type="button"
              class="chip"
              :disabled="busy"
              @click="pickChip(message, chip)"
            >
              {{ chip.label }}
            </button>
          </div>

          <template v-if="message.recommendations?.length">
            <div class="rec-cards">
              <div v-for="item in message.recommendations" :key="item.product.id" class="rec-card">
                <button class="rec-card__media" type="button" @click="goProduct(item.product.id)">
                  <img :src="item.product.cover" :alt="item.product.title" loading="lazy" />
                </button>
                <div class="rec-card__body">
                  <button class="rec-card__title" type="button" @click="goProduct(item.product.id)">
                    {{ item.product.title }}
                  </button>
                  <p class="rec-card__price">¥{{ item.product.price }}</p>
                  <p class="rec-card__reason">{{ item.reason }}</p>
                  <ul class="rec-card__points">
                    <li v-for="point in item.highlights" :key="point">{{ point }}</li>
                  </ul>
                  <div class="rec-card__actions">
                    <el-button
                      size="small"
                      class="btn-action"
                      :type="addedIds.has(item.product.id) ? 'success' : 'warning'"
                      :icon="addedIds.has(item.product.id) ? Check : ShoppingCart"
                      :loading="addingId === item.product.id"
                      @click="addCart(item.product)"
                    >
                      {{ addedIds.has(item.product.id) ? '已加购' : '加购' }}
                    </el-button>
                    <el-button size="small" text @click="goProduct(item.product.id)">看详情 →</el-button>
                  </div>
                </div>
              </div>
            </div>

            <div v-if="message.comparison?.length" class="compare-wrap">
              <table class="compare">
                <thead>
                  <tr>
                    <th>对比项</th>
                    <th v-for="item in message.recommendations" :key="item.product.id">
                      {{ item.product.title }}
                    </th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="row in message.comparison" :key="row.label">
                    <th scope="row">{{ row.label }}</th>
                    <td v-for="(v, i) in row.values" :key="i">{{ v }}</td>
                  </tr>
                </tbody>
              </table>
            </div>

            <p class="typo-caption rec-disclaimer">
              推荐基于商品库检索与知识文档生成；价格与库存以结算页实时确认为准。
            </p>
          </template>
        </div>
      </article>

      <div v-if="busy" class="msg msg--assistant">
        <div class="msg__avatar" aria-hidden="true"><el-icon><ChatDotRound /></el-icon></div>
        <div class="msg__content">
          <div class="msg__bubble msg__bubble--typing">
            <span /><span /><span />
          </div>
        </div>
      </div>
    </div>

    <form class="composer" @submit.prevent="onSend">
      <label class="sr-only" for="guide-composer">描述你的购物需求</label>
      <div class="composer__surface">
        <el-input
          id="guide-composer"
          v-model="composer"
          class="composer__input"
          type="textarea"
          :autosize="{ minRows: 1, maxRows: 3 }"
          maxlength="240"
          placeholder="描述你想买什么，如：通勤用降噪耳机，预算一千以内"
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
          aria-label="发送需求"
          title="发送需求"
        />
      </div>
    </form>
    <p class="guide-disclaimer typo-caption">
      导购会最多追问 {{ MAX_ROUNDS }} 轮关键偏好；推荐结果可点击快捷选项逐步收窄。演示流为本地 Mock。
    </p>
  </div>
</template>

<style scoped>
.guide-mode {
  display: flex;
  min-width: 0;
  min-height: 0;
  flex: 1;
  flex-direction: column;
}

.guide-head {
  display: flex;
  min-height: 48px;
  align-items: center;
  justify-content: flex-end;
  padding: 6px 32px;
  border-bottom: 1px solid #ededee;
}

.guide-head__meta {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.guide-head__meta :deep(.el-button) {
  min-height: 44px;
}

.slot-tags {
  display: inline-flex;
  gap: 6px;
  flex-wrap: wrap;
}

.slot-tags :deep(.el-tag) {
  --el-tag-bg-color: #f5f5f7;
  --el-tag-border-color: #d2d2d7;
  --el-tag-text-color: var(--ink-secondary);
  border-radius: 6px;
}

.round-hint {
  color: var(--ink-tertiary);
}

.guide-conversation {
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

.msg {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  max-width: 88%;
  margin-bottom: 26px;
}

.msg--user {
  flex-direction: row-reverse;
  margin-left: auto;
}

.msg__avatar {
  display: grid;
  flex: 0 0 32px;
  width: 32px;
  height: 32px;
  place-items: center;
  color: #fff;
  background: var(--ink);
  border-radius: 50%;
}

.msg--user .msg__avatar {
  color: var(--ink-secondary);
  background: #e8e8ed;
}

.msg__content {
  min-width: 0;
  width: 100%;
}

.msg__label {
  margin: 0 0 5px;
  color: var(--ink-tertiary);
}

.msg--user .msg__label {
  text-align: right;
}

.msg__bubble {
  padding: 2px 0;
  white-space: pre-wrap;
  color: var(--ink);
  background: transparent;
  border: 0;
  line-height: 1.7;
}

.msg--user .msg__bubble {
  padding: 10px 14px;
  color: var(--ink);
  background: #f0f0f2;
  border-radius: 8px;
}

.msg__bubble--notice {
  padding: 10px 12px;
  border-left: 3px solid var(--warning);
  background: #fff8ec;
}

.msg__bubble--typing {
  display: inline-flex;
  gap: 5px;
  align-items: center;
  min-width: 56px;
  padding: 10px 12px;
  background: #f5f5f7;
  border-radius: 8px;
}

.msg__bubble--typing span {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--ai);
  animation: typing 1.1s ease-in-out infinite;
}

.msg__bubble--typing span:nth-child(2) {
  animation-delay: 0.18s;
}

.msg__bubble--typing span:nth-child(3) {
  animation-delay: 0.36s;
}

@keyframes typing {
  0%,
  100% {
    opacity: 0.35;
    transform: translateY(0);
  }
  50% {
    opacity: 1;
    transform: translateY(-3px);
  }
}

@media (prefers-reduced-motion: reduce) {
  .guide-conversation {
    scroll-behavior: auto;
  }

  .msg__bubble--typing span {
    animation: none;
  }
}

.chips {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 10px;
}

.chip {
  min-height: 44px;
  padding: 0 14px;
  font-size: 13px;
  font-weight: 600;
  color: var(--ink);
  background: #fff;
  border: 1px solid #c7c7cc;
  border-radius: 8px;
  cursor: pointer;
  transition: background-color 180ms ease, border-color 180ms ease;
}

.chip:hover:not(:disabled) {
  background: #f5f5f7;
  border-color: #86868b;
}

.chip:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}

.chip:focus-visible,
.rec-card__media:focus-visible,
.rec-card__title:focus-visible {
  outline: 2px solid var(--focus);
  outline-offset: 2px;
}

.rec-cards {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(200px, 1fr));
  gap: 12px;
  margin-top: 12px;
}

.rec-card {
  display: flex;
  flex-direction: column;
  overflow: hidden;
  background: #f5f5f7;
  border: 1px solid transparent;
  border-radius: 8px;
  transition: border-color 180ms ease, background-color 180ms ease;
}

.rec-card:hover {
  background: #fff;
  border-color: #c7c7cc;
}

.rec-card__media {
  display: block;
  padding: 0;
  border: 0;
  background: #eeeef0;
  cursor: pointer;
  aspect-ratio: 4 / 3;
  overflow: hidden;
}

.rec-card__media img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  transition: transform 0.28s cubic-bezier(0.22, 1, 0.36, 1);
}

.rec-card:hover .rec-card__media img {
  transform: scale(1.04);
}

.rec-card__body {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 12px;
}

.rec-card__title {
  padding: 0;
  font-size: 14px;
  font-weight: 700;
  text-align: left;
  color: var(--ink);
  background: none;
  border: 0;
  cursor: pointer;
}

.rec-card__title:hover {
  color: var(--brand);
}

.rec-card__price {
  margin: 0;
  font-family: var(--font-en);
  font-size: 18px;
  font-weight: 700;
  color: var(--action);
}

.rec-card__reason {
  margin: 0;
  padding: 8px 10px;
  font-size: 12px;
  line-height: 1.5;
  color: var(--ink-secondary);
  background: #fff;
  border-radius: 6px;
}

.rec-card__points {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.rec-card__points li {
  padding: 2px 8px;
  font-size: 11px;
  color: var(--ink-secondary);
  background: var(--bg-muted);
  border-radius: 6px;
}

.rec-card__actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 4px;
}

.compare-wrap {
  margin-top: 14px;
  overflow-x: auto;
  border: 1px solid var(--border);
  border-radius: 8px;
}

.compare {
  width: 100%;
  min-width: 480px;
  border-collapse: collapse;
  font-size: 13px;
}

.compare th,
.compare td {
  padding: 10px 12px;
  text-align: left;
  border-bottom: 1px solid var(--border);
}

.compare thead th {
  font-size: 12px;
  color: var(--ink-secondary);
  background: var(--bg-muted);
}

.compare tbody th {
  width: 88px;
  font-weight: 600;
  color: var(--ink-secondary);
  background: var(--bg-muted);
}

.compare tbody tr:last-child th,
.compare tbody tr:last-child td {
  border-bottom: 0;
}

.rec-disclaimer {
  margin: 10px 0 0;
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

.guide-disclaimer {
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

@media (max-width: 700px) {
  .guide-head {
    padding-inline: 16px;
  }

  .guide-conversation,
  .composer,
  .guide-disclaimer {
    width: calc(100% - 32px);
  }

  .rec-cards {
    grid-template-columns: 1fr;
  }

  .msg {
    max-width: 100%;
  }

  .msg__avatar {
    display: none;
  }
}
</style>
