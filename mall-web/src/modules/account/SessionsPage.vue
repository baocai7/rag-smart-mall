<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import {
  deleteServerSession,
  listServerSessions,
} from '@/api/domains/assistant/assistant.api'
import type { RagSessionDto } from '@/api/domains/assistant/assistant.types'
import {
  listAssistantSessions,
  removeAssistantSession,
  seedDemoSessionsIfEmpty,
  sessionKindClass,
  sessionKindLabel,
  sessionPreview,
  type AssistantSessionRecord,
} from '@/utils/assistant-sessions'
import { formatSessionStamp } from '@/utils/datetime'

const TABS: Array<{ key: 'ALL' | 'GUIDE' | 'CHAT'; label: string }> = [
  { key: 'ALL', label: '全部' },
  { key: 'GUIDE', label: '导购会话' },
  { key: 'CHAT', label: '商品问答' },
]

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const loading = ref(false)
const sessions = ref<AssistantSessionRecord[]>([])

const tab = computed(() => {
  const raw = String(route.query.kind || 'ALL').toUpperCase()
  if (raw === 'GUIDE' || raw === 'CHAT') return raw
  return 'ALL'
})

function matches(item: AssistantSessionRecord, key: 'ALL' | 'GUIDE' | 'CHAT') {
  if (key === 'ALL') return true
  if (key === 'GUIDE') return item.kind === 'GUIDE'
  return item.kind === 'CHAT'
}

const visible = computed(() => sessions.value.filter((item) => matches(item, tab.value)))
const counts = computed(() => ({
  ALL: sessions.value.length,
  GUIDE: sessions.value.filter((item) => item.kind === 'GUIDE').length,
  CHAT: sessions.value.filter((item) => item.kind === 'CHAT').length,
}))

function setTab(next: 'ALL' | 'GUIDE' | 'CHAT') {
  void router.replace({ query: next === 'ALL' ? {} : { kind: next } })
}

function mapServerSession(s: RagSessionDto): AssistantSessionRecord {
  return {
    id: s.sessionId,
    title: s.title || (s.productId ? `商品 #${s.productId} 咨询` : 'AI 购物咨询'),
    preview: s.status === 'ACTIVE' ? '会话进行中' : '历史会话',
    kind: s.productId ? 'CHAT' : 'GUIDE',
    mode: s.productId ? 'chat' : 'guide',
    updatedAt: s.createdAt,
    messageCount: 0,
    citationCount: 0,
  }
}

async function load() {
  loading.value = true
  try {
    const serverRes = await listServerSessions().catch(() => null)
    let local = listAssistantSessions(auth.user?.id)

    if (!local.length && (!serverRes || !serverRes.items || !serverRes.items.length)) {
      local = seedDemoSessionsIfEmpty(auth.user?.id)
    }

    if (serverRes && serverRes.items && serverRes.items.length > 0) {
      const serverMapped = serverRes.items.map(mapServerSession)
      const map = new Map<string, AssistantSessionRecord>()
      for (const s of serverMapped) map.set(s.id, s)
      for (const l of local) {
        if (!map.has(l.id)) {
          map.set(l.id, l)
        } else {
          const s = map.get(l.id)!
          if (l.messageCount > 0) s.messageCount = l.messageCount
          if (l.citationCount > 0) s.citationCount = l.citationCount
          if (l.preview && l.preview !== '会话进行中') s.preview = l.preview
          if (l.kind) s.kind = l.kind
          if (l.guideSnapshot) s.guideSnapshot = l.guideSnapshot
        }
      }
      sessions.value = Array.from(map.values()).sort((a, b) => b.updatedAt.localeCompare(a.updatedAt))
    } else {
      sessions.value = local
    }
  } catch {
    sessions.value = listAssistantSessions(auth.user?.id)
  } finally {
    loading.value = false
  }
}

async function removeSession(event: Event, item: AssistantSessionRecord) {
  event.preventDefault()
  event.stopPropagation()
  if (!window.confirm(`确认删除会话「${item.title}」？`)) return
  try {
    await deleteServerSession(item.id)
  } catch {
    // 忽略非联网或仅本地会话的错误
  }
  removeAssistantSession(item.id, auth.user?.id)
  sessions.value = sessions.value.filter((s) => s.id !== item.id)
}

onMounted(() => {
  void load()
})
</script>

<template>
  <div class="sessions-page">
    <div class="account-page-head">
      <div>
        <span class="micro">CONVERSATIONS</span>
        <h1>AI 会话记录</h1>
        <p>继续导购任务，或回看商品比较与引用来源。</p>
      </div>
      <div class="account-page-head__actions">
        <RouterLink class="btn btn--primary btn--sm" to="/assistant">发起新会话</RouterLink>
      </div>
    </div>

    <div class="account-filter-tabs" role="tablist" aria-label="会话类型">
      <button
        v-for="item in TABS"
        :key="item.key"
        type="button"
        role="tab"
        :aria-selected="tab === item.key"
        :class="{ active: tab === item.key }"
        @click="setTab(item.key)"
      >
        {{ item.label }}<span class="count">{{ counts[item.key] }}</span>
      </button>
    </div>

    <div v-if="loading && !sessions.length" class="session-loading">
      <p class="caption">正在加载会话记录…</p>
    </div>

    <div v-else-if="visible.length" class="session-list">
      <RouterLink
        v-for="item in visible"
        :key="item.id"
        class="session-row"
        :to="item.mode === 'guide' ? `/assistant?mode=guide&session=${item.id}` : `/assistant?session=${item.id}`"
      >
        <span class="session-row__icon" :data-kind="item.kind" aria-hidden="true">
          <svg v-if="item.kind === 'GUIDE'" viewBox="0 0 24 24">
            <circle cx="12" cy="12" r="3" />
            <path d="M12 2v3M12 19v3M4.9 4.9 7 7M17 17l2.1 2.1M2 12h3M19 12h3M4.9 19.1 7 17M17 7l2.1-2.1" />
          </svg>
          <svg v-else-if="item.kind === 'REFUSED'" viewBox="0 0 24 24">
            <path d="M12 9v4M12 17h.01" />
            <path d="M10.3 3.7 2.8 17a2 2 0 0 0 1.7 3h15a2 2 0 0 0 1.7-3L13.7 3.7a2 2 0 0 0-3.4 0Z" />
          </svg>
          <svg v-else-if="item.kind === 'ORDER'" viewBox="0 0 24 24">
            <path d="M3 7h11v10H3zM14 10h4l3 3v4h-7z" />
            <circle cx="7" cy="18" r="2" />
            <circle cx="18" cy="18" r="2" />
          </svg>
          <svg v-else viewBox="0 0 24 24">
            <path d="M21 15a4 4 0 0 1-4 4H8l-5 3 1.7-5A8 8 0 1 1 21 15Z" />
            <path d="M8 12h8" />
          </svg>
        </span>
        <div class="session-row__copy">
          <div class="session-row__title">
            <strong>{{ item.title }}</strong>
            <span :class="sessionKindClass(item.kind)">{{ sessionKindLabel(item.kind) }}</span>
          </div>
          <p>{{ sessionPreview(item) }}</p>
        </div>
        <div class="session-row__meta">
          <time>{{ formatSessionStamp(item.updatedAt) }}</time>
          <button
            type="button"
            class="session-row__del"
            title="删除此会话"
            aria-label="删除此会话"
            @click="removeSession($event, item)"
          >
            ×
          </button>
        </div>
        <span class="session-row__arrow" aria-hidden="true">›</span>
      </RouterLink>
    </div>
    <div v-else class="session-empty">
      <h2>还没有会话记录</h2>
      <p>问商品、查订单，或让导购按预算帮你挑。</p>
      <RouterLink class="btn btn--primary" to="/assistant">发起新会话</RouterLink>
    </div>
  </div>
</template>

<style scoped>
.session-loading {
  padding: 32px 0;
  text-align: center;
}
.session-row__meta {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
}
.session-row__del {
  background: transparent;
  border: none;
  font-size: 18px;
  line-height: 1;
  color: var(--color-text-caption, #999);
  cursor: pointer;
  padding: 2px 6px;
  border-radius: 4px;
  opacity: 0.6;
  transition: opacity 0.15s, color 0.15s;
}
.session-row__del:hover {
  opacity: 1;
  color: #e53935;
}
</style>
