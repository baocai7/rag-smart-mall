<script setup lang="ts">
/**
 * SessionsPage：AI 会话记录管理页组件。
 * 合并展示服务端与本地保存的 AI 导购及商品问答会话，支持按类型筛选、关键词搜索、单条删除、JSON 导出与清空全部历史。
 */
import { computed, onMounted, ref } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import {
  deleteServerSession,
  listServerSessions,
} from '@/api/domains/assistant/assistant.api'
import type { RagSessionDto } from '@/api/domains/assistant/assistant.types'
import {
  clearAllAssistantSessions,
  exportSessionsJson,
  listAssistantSessions,
  removeAssistantSession,
  seedDemoSessionsIfEmpty,
  sessionKindClass,
  sessionKindLabel,
  sessionPreview,
  type AssistantSessionRecord,
} from '@/utils/assistant-sessions'
import { formatSessionStamp } from '@/utils/datetime'

/** 会话分类筛选页签配置 */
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
const searchKeyword = ref('')

/** 从路由 query 中解析当前选中的会话分类页签 */
const tab = computed(() => {
  const raw = String(route.query.kind || 'ALL').toUpperCase()
  if (raw === 'GUIDE' || raw === 'CHAT') return raw
  return 'ALL'
})

/**
 * 判断会话记录是否符合指定页签分类。
 * @param item 会话记录
 * @param key 分类页签键值
 * @returns 是否匹配
 */
function matches(item: AssistantSessionRecord, key: 'ALL' | 'GUIDE' | 'CHAT') {
  if (key === 'ALL') return true
  if (key === 'GUIDE') return item.kind === 'GUIDE'
  return item.kind === 'CHAT'
}

/** 按当前页签过滤后的会话列表 */
const filteredByTab = computed(() => sessions.value.filter((item) => matches(item, tab.value)))

/** 结合关键词搜索过滤最终展示的会话列表 */
const visible = computed(() => {
  const kw = searchKeyword.value.trim().toLowerCase()
  if (!kw) return filteredByTab.value
  return filteredByTab.value.filter((item) => {
    const inTitle = item.title.toLowerCase().includes(kw)
    const inPreview = item.preview.toLowerCase().includes(kw)
    const inTags = item.preferenceTags?.some((t) => t.toLowerCase().includes(kw))
    return inTitle || inPreview || inTags
  })
})

/** 统计全部、导购、商品问答三种分类下的会话数量 */
const counts = computed(() => ({
  ALL: sessions.value.length,
  GUIDE: sessions.value.filter((item) => item.kind === 'GUIDE').length,
  CHAT: sessions.value.filter((item) => item.kind === 'CHAT').length,
}))

/**
 * 切换会话类型筛选页签，并同步更新 URL 查询参数。
 * @param next 目标页签键值
 */
function setTab(next: 'ALL' | 'GUIDE' | 'CHAT') {
  void router.replace({ query: next === 'ALL' ? {} : { kind: next } })
}

/**
 * 将服务端返回的会话 DTO 转换为前端统一的会话展示记录结构。
 * @param s 服务端 RAG 会话 DTO
 * @returns 前端会话记录对象
 */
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

/**
 * 加载并合并服务端会话与本地缓存会话，按更新时间降序排列；若均为空则填充演示会话。
 */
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

/**
 * 删除单条 AI 会话记录（先确认，再尝试删除服务端记录并清理本地存储）。
 * @param event 点击事件（用于阻止列表链接跳转）
 * @param item 待删除的会话记录
 */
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

/**
 * 导出本地存储中的当前用户会话为 JSON；不会自动补拉只存在于服务端的历史内容。
 */
function handleExportSessions() {
  const content = exportSessionsJson(auth.user?.id)
  const blob = new Blob([content], { type: 'application/json;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = `smart-mall-ai-sessions-${new Date().toISOString().slice(0, 10)}.json`
  a.click()
  URL.revokeObjectURL(url)
}

/**
 * 二次确认后清空当前用户全部本地 AI 会话历史记录。
 */
function handleClearAll() {
  if (!window.confirm('确认清空全部 AI 会话历史？清空后将无法恢复。')) return
  clearAllAssistantSessions(auth.user?.id)
  sessions.value = []
}

/** 组件挂载后加载会话列表 */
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
        <button
          v-if="sessions.length"
          type="button"
          class="btn btn--ghost btn--sm"
          title="导出 JSON 格式会话备份"
          @click="handleExportSessions"
        >
          导出记录
        </button>
        <button
          v-if="sessions.length"
          type="button"
          class="btn btn--ghost btn--sm text-danger"
          title="清空全部历史会话"
          @click="handleClearAll"
        >
          清空全部
        </button>
        <RouterLink class="btn btn--primary btn--sm" to="/assistant">发起新会话</RouterLink>
      </div>
    </div>

    <!-- 检索与分类工具栏 -->
    <div class="sessions-toolbar">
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

      <div class="sessions-search-box">
        <input
          v-model="searchKeyword"
          type="search"
          class="sessions-search-input"
          placeholder="搜索会话标题、摘要或偏好…"
          aria-label="搜索会话"
        />
        <button
          v-if="searchKeyword"
          type="button"
          class="sessions-search-clear"
          title="清除搜索"
          @click="searchKeyword = ''"
        >
          ×
        </button>
      </div>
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

    <!-- 搜索无结果空状态 -->
    <div v-else-if="searchKeyword" class="session-empty">
      <h2>未找到相关会话</h2>
      <p class="caption">未找到与「{{ searchKeyword }}」匹配的会话记录，建议尝试更换关键词。</p>
      <div style="margin-top: 14px">
        <button type="button" class="btn btn--ghost btn--sm" @click="searchKeyword = ''">清除搜索</button>
      </div>
    </div>

    <!-- 全空状态 -->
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
.sessions-toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
  margin-bottom: 16px;
}
.sessions-search-box {
  position: relative;
  display: flex;
  align-items: center;
}
.sessions-search-input {
  width: 240px;
  height: 36px;
  padding: 0 28px 0 12px;
  border: 1px solid #d2d2d7;
  border-radius: 18px;
  font-size: 13px;
  background: #fff;
  outline: none;
  transition: border-color 0.15s, box-shadow 0.15s;
}
.sessions-search-input:focus {
  border-color: #0071e3;
  box-shadow: 0 0 0 3px rgba(0, 113, 227, 0.15);
}
.sessions-search-clear {
  position: absolute;
  right: 8px;
  background: transparent;
  border: none;
  font-size: 16px;
  color: #86868b;
  cursor: pointer;
  padding: 2px 4px;
}
.text-danger {
  color: #e53935;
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
