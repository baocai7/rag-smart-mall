<script setup lang="ts">
import '@/styles/functional-pages.scss'
/**
 * B17 反馈标注 —— 严格对照原型 feedback.html 与 PRD 业务规则：
 * 1. 点踩反馈关联唯一 traceId，展示问答对话与用户留言；
 * 2. 待标注 / 已标注 双 Tab 切换与计数胶囊；
 * 3. 5 类核心归因标注（知识缺失、检索召回错误、回答质量差、数据冲突、无效反馈）一键打标；
 * 4. 标注闭环联动进入知识库管理、黄金题库、模型治理与质量报表；
 * 5. 全局接入统一 AdminPagination 组件。
 */
import { computed, onMounted, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  adminFeedbackApi,
  ANNOTATION_CATEGORY_MAP,
  type AnnotationCategory,
  type FeedbackItem,
  type FeedbackStats,
} from '@/api/admin-feedback'
import {
  formatFeedbackCategoryTag,
  resolveFeedbackActionNotice,
} from './feedback-data'
import AdminPagination from '@/components/common/AdminPagination.vue'

const CATEGORY_KEYS: AnnotationCategory[] = [
  'KNOWLEDGE_GAP',
  'RETRIEVAL_ERROR',
  'QUALITY_ISSUE',
  'DATA_CONFLICT',
  'INVALID',
]

const route = useRoute()
const router = useRouter()

const targetTicketId = computed(() =>
  typeof route.query.ticketId === 'string' ? route.query.ticketId.trim() : '',
)

function clearTicketFocus() {
  const nextQuery = { ...route.query }
  delete nextQuery.ticketId
  void router.replace({ query: nextQuery })
}

const activeTab = ref<'todo' | 'done'>('todo')
const loading = ref(false)
const acting = ref(false)
const feedbacks = ref<FeedbackItem[]>([])
const stats = ref<FeedbackStats>({
  pendingCount: 0,
  annotatedCount: 0,
  categoryDistribution: {
    KNOWLEDGE_GAP: 0,
    RETRIEVAL_ERROR: 0,
    QUALITY_ISSUE: 0,
    DATA_CONFLICT: 0,
    INVALID: 0,
  },
})

// 分页控制
const todoCurrentPage = ref(1)
const todoPageSize = ref(10)

const doneCurrentPage = ref(1)
const donePageSize = ref(10)

async function loadData() {
  loading.value = true
  try {
    const [list, s] = await Promise.all([
      adminFeedbackApi.getFeedbacks(),
      adminFeedbackApi.getStats(),
    ])
    feedbacks.value = list
    stats.value = s
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载反馈标注列表失败')
  } finally {
    loading.value = false
  }
}

const todoList = computed(() => {
  const list = feedbacks.value.filter((item) => item.status === 'PENDING')
  if (!targetTicketId.value) return list
  return [...list].sort((a, b) => {
    const aMatch = a.ticketId === targetTicketId.value ? 1 : 0
    const bMatch = b.ticketId === targetTicketId.value ? 1 : 0
    return bMatch - aMatch
  })
})

const doneList = computed(() => feedbacks.value.filter((item) => item.status === 'ANNOTATED'))

const pagedTodoList = computed(() => {
  const start = (todoCurrentPage.value - 1) * todoPageSize.value
  return todoList.value.slice(start, start + todoPageSize.value)
})

const pagedDoneList = computed(() => {
  const start = (doneCurrentPage.value - 1) * donePageSize.value
  return doneList.value.slice(start, start + donePageSize.value)
})

watch([todoList, doneList], () => {
  if (todoCurrentPage.value > Math.ceil(todoList.value.length / todoPageSize.value) && todoList.value.length > 0) {
    todoCurrentPage.value = 1
  }
  if (doneCurrentPage.value > Math.ceil(doneList.value.length / donePageSize.value) && doneList.value.length > 0) {
    doneCurrentPage.value = 1
  }
})

async function annotateItem(item: FeedbackItem, category: AnnotationCategory) {
  if (acting.value) return
  acting.value = true
  try {
    const updated = await adminFeedbackApi.annotate(item.id, {
      category,
      annotator: '系统运营员',
    })
    const index = feedbacks.value.findIndex((f) => f.id === item.id)
    if (index !== -1) {
      feedbacks.value[index] = updated
    }
    stats.value = await adminFeedbackApi.getStats()
    const notice = resolveFeedbackActionNotice(category)
    if (item.ticketId && item.ticketId === targetTicketId.value) {
      ElMessage.success(`工单 #${item.ticketId} 关联反馈已标注为「${ANNOTATION_CATEGORY_MAP[category].label}」，${notice}`)
    } else {
      ElMessage.success(notice)
    }
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '标注失败')
  } finally {
    acting.value = false
  }
}

async function resetItem(item: FeedbackItem) {
  if (acting.value) return
  acting.value = true
  try {
    const updated = await adminFeedbackApi.reset(item.id)
    const index = feedbacks.value.findIndex((f) => f.id === item.id)
    if (index !== -1) {
      feedbacks.value[index] = updated
    }
    stats.value = await adminFeedbackApi.getStats()
    ElMessage.info(`已撤销反馈 #${item.id} 的标注状态`)
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '撤销标注失败')
  } finally {
    acting.value = false
  }
}

onMounted(() => {
  void loadData()
})
</script>

<template>
  <div data-functional-page="FeedbackSkeleton" class="admin-page feedback-page" v-loading="loading">
    <!-- 顶栏 -->
    <div class="page-header">
      <div class="header-left">
        <h1 class="page-title">反馈标注中心</h1>
        <p class="page-desc">点踩反馈与 Bad-case 闭环治理，按归因类型打标并联动进入知识库、Prompt 调优与质量报表</p>
      </div>
      <div class="header-right">
        <el-button :loading="loading" @click="loadData">
          刷新数据
        </el-button>
        <el-button type="primary" @click="router.push('/cs/quality')">
          查看 RAG 质量报表 →
        </el-button>
      </div>
    </div>

    <!-- 顶部 4 大指标卡 -->
    <div class="kpi-grid">
      <div class="kpi-card">
        <div class="kpi-label">待处理点踩队列</div>
        <div class="kpi-value" :class="todoList.length > 0 ? 'text-danger' : 'text-success'">
          {{ todoList.length }} <span class="kpi-unit">条</span>
        </div>
        <div class="kpi-foot">
          <span class="kpi-badge" :class="todoList.length > 0 ? 'badge-danger' : 'badge-pass'">
            {{ todoList.length > 0 ? '待坐席/运营打标' : '已全部清空' }}
          </span>
          <span class="kpi-sub">实时待标注</span>
        </div>
      </div>

      <div class="kpi-card">
        <div class="kpi-label">今日已归档标注</div>
        <div class="kpi-value text-primary">
          {{ stats.annotatedCount || doneList.length }} <span class="kpi-unit">条</span>
        </div>
        <div class="kpi-foot">
          <span class="kpi-trend trend-up">闭环归因</span>
          <span class="kpi-sub">已流转下游系统</span>
        </div>
      </div>

      <div class="kpi-card">
        <div class="kpi-label">知识缺失归因</div>
        <div class="kpi-value text-amber">
          {{ stats.categoryDistribution.KNOWLEDGE_GAP || 0 }} <span class="kpi-unit">条</span>
        </div>
        <div class="kpi-foot">
          <RouterLink to="/knowledge/sources" class="kpi-sub-link">
            补充知识文档 →
          </RouterLink>
        </div>
      </div>

      <div class="kpi-card">
        <div class="kpi-label">检索召回/Prompt 异常</div>
        <div class="kpi-value text-purple">
          {{ (stats.categoryDistribution.RETRIEVAL_ERROR || 0) + (stats.categoryDistribution.QUALITY_ISSUE || 0) }}
          <span class="kpi-unit">条</span>
        </div>
        <div class="kpi-foot">
          <RouterLink to="/cs/golden-set" class="kpi-sub-link">
            黄金集回归核对 →
          </RouterLink>
        </div>
      </div>
    </div>

    <!-- 聚焦工单通知栏 -->
    <div v-if="targetTicketId" class="focus-notice-card">
      <div class="focus-left">
        <div class="focus-icon">🎯</div>
        <div>
          <div class="focus-title">正在聚焦工单 #{{ targetTicketId }} 关联的点踩反馈</div>
          <div class="focus-desc">已置顶显示当前人工接管工单触发的异常对话，请核对用户点踩原因并完成闭环归因。</div>
        </div>
      </div>
      <el-button size="small" @click="clearTicketFocus">清除聚焦 · 查看全部</el-button>
    </div>

    <!-- 主体切换卡片 -->
    <div class="card feedback-card">
      <!-- 选项卡切换 -->
      <div class="feedback-tabs">
        <button
          type="button"
          class="tab-btn"
          :class="{ active: activeTab === 'todo' }"
          @click="activeTab = 'todo'"
        >
          待标注队列
          <span class="tab-badge" :class="{ 'has-items': todoList.length > 0 }">{{ todoList.length }}</span>
        </button>
        <button
          type="button"
          class="tab-btn"
          :class="{ active: activeTab === 'done' }"
          @click="activeTab = 'done'"
        >
          已标注归档
          <span class="tab-badge">{{ doneList.length }}</span>
        </button>
      </div>

      <!-- 待标注列表 -->
      <div v-if="activeTab === 'todo'" class="tab-content">
        <div v-if="todoList.length === 0" class="empty-state">
          <div class="empty-icon">✨</div>
          <div class="empty-title">所有点踩反馈已标注完成</div>
          <div class="empty-desc">当前待标注队列已清空，新的点踩问答将实时接入此工作台。</div>
        </div>

        <div v-else class="feedback-items">
          <div
            v-for="item in pagedTodoList"
            :key="item.id"
            class="feedback-item-card"
            :class="{ 'is-focused': item.ticketId && item.ticketId === targetTicketId }"
          >
            <!-- 卡片头部 -->
            <div class="item-head">
              <div class="head-left">
                <span class="tag-dislike">👎 点踩反馈</span>
                <span v-if="item.ticketId" class="tag-ticket">
                  关联工单 #{{ item.ticketId }}
                </span>
                <span class="tag-scene">{{ item.scene }}</span>
              </div>
              <div class="head-right">
                <span class="trace-id">traceId: <code>{{ item.traceId }}</code></span>
                <span class="head-time">{{ item.createdAt }}</span>
              </div>
            </div>

            <!-- 对话还原气泡 -->
            <div class="conversation-box">
              <div class="chat-row user-row">
                <span class="avatar-label user">用户</span>
                <div class="chat-bubble user-bubble">
                  {{ item.question }}
                </div>
              </div>

              <div class="chat-row ai-row">
                <span class="avatar-label ai">AI</span>
                <div class="chat-bubble ai-bubble">
                  {{ item.answer }}
                </div>
              </div>

              <div v-if="item.userComment" class="user-comment-alert">
                <div class="comment-icon">💬</div>
                <div class="comment-content">
                  <span class="comment-label">用户点踩原因/留言：</span>
                  <span class="comment-text">「{{ item.userComment }}」</span>
                </div>
              </div>
            </div>

            <!-- 归因打标动作条 -->
            <div class="action-footer">
              <span class="action-label">一键归因打标：</span>
              <div class="chips-group">
                <button
                  v-for="key in CATEGORY_KEYS"
                  :key="key"
                  type="button"
                  class="action-btn-tag"
                  :class="`tag-${key.toLowerCase()}`"
                  :title="ANNOTATION_CATEGORY_MAP[key].hint"
                  :disabled="acting"
                  @click="annotateItem(item, key)"
                >
                  {{ ANNOTATION_CATEGORY_MAP[key].label }}
                </button>
              </div>
            </div>
          </div>
        </div>

        <!-- 统一分页底栏 -->
        <AdminPagination
          v-if="todoList.length > 0"
          v-model:current-page="todoCurrentPage"
          v-model:page-size="todoPageSize"
          :total="todoList.length"
          :page-sizes="[10, 20, 50]"
        />
      </div>

      <!-- 已标注列表 -->
      <div v-if="activeTab === 'done'" class="tab-content">
        <!-- 归档统计概览条 -->
        <div class="done-summary-bar">
          <div class="summary-left">
            <span class="summary-title">已归类 {{ stats.annotatedCount || doneList.length }} 条点踩记录</span>
            <span class="summary-breakdown">
              知识缺失 {{ stats.categoryDistribution.KNOWLEDGE_GAP || 0 }} ·
              检索错误 {{ stats.categoryDistribution.RETRIEVAL_ERROR || 0 }} ·
              数据冲突 {{ stats.categoryDistribution.DATA_CONFLICT || 0 }} ·
              回答质量差 {{ stats.categoryDistribution.QUALITY_ISSUE || 0 }} ·
              无效反馈 {{ stats.categoryDistribution.INVALID || 0 }}
            </span>
          </div>
          <RouterLink to="/cs/quality">
            <el-button link type="primary" size="small">查看 RAG 质量报表 →</el-button>
          </RouterLink>
        </div>

        <div v-if="doneList.length === 0" class="empty-state">
          <div class="empty-icon">📂</div>
          <div class="empty-title">暂无已标注记录</div>
          <div class="empty-desc">在待标注队列中完成分类归因后，记录将沉淀并汇总于此。</div>
        </div>

        <div v-else class="feedback-items">
          <div
            v-for="item in pagedDoneList"
            :key="item.id"
            class="feedback-item-card is-done"
          >
            <!-- 卡片头部 -->
            <div class="item-head">
              <div class="head-left">
                <span class="tag-done" :class="formatFeedbackCategoryTag(item.annotationCategory).tagClass">
                  已标注：{{ formatFeedbackCategoryTag(item.annotationCategory).label }}
                </span>
                <span v-if="item.ticketId" class="tag-ticket">工单 #{{ item.ticketId }}</span>
                <span class="head-operator">操作人：{{ item.annotator || '系统运营员' }}</span>
              </div>
              <div class="head-right">
                <span class="trace-id">traceId: <code>{{ item.traceId }}</code></span>
                <span class="head-time">{{ item.annotatedAt || item.createdAt }}</span>
              </div>
            </div>

            <!-- 对话摘要 -->
            <div class="conversation-box compact">
              <div class="compact-row">
                <span class="compact-label">用户问：</span>
                <span class="compact-text">{{ item.question }}</span>
              </div>
              <div class="compact-row">
                <span class="compact-label">AI 答：</span>
                <span class="compact-text text-secondary">{{ item.answer }}</span>
              </div>
              <div v-if="item.userComment" class="compact-row comment">
                <span class="compact-label text-danger">用户留言：</span>
                <span class="compact-text text-danger">「{{ item.userComment }}」</span>
              </div>
            </div>

            <!-- 动作导航 -->
            <div class="done-actions-footer">
              <div class="link-group">
                <RouterLink
                  v-if="item.ticketId"
                  :to="`/cs/takeover?ticketId=${encodeURIComponent(item.ticketId)}`"
                  class="footer-link"
                >
                  🎧 返回人工接管台 →
                </RouterLink>
                <RouterLink
                  v-if="formatFeedbackCategoryTag(item.annotationCategory).targetRoute"
                  :to="formatFeedbackCategoryTag(item.annotationCategory).targetRoute"
                  class="footer-link"
                >
                  🚀 {{ formatFeedbackCategoryTag(item.annotationCategory).targetActionLabel }} →
                </RouterLink>
              </div>

              <el-button
                size="small"
                text
                :disabled="acting"
                @click="resetItem(item)"
              >
                撤销重标
              </el-button>
            </div>
          </div>
        </div>

        <!-- 统一分页底栏 -->
        <AdminPagination
          v-if="doneList.length > 0"
          v-model:current-page="doneCurrentPage"
          v-model:page-size="donePageSize"
          :total="doneList.length"
          :page-sizes="[10, 20, 50]"
        />
      </div>
    </div>
  </div>
</template>

<style scoped>
.feedback-page {
  padding: 8px 0 24px;
  width: 100%;
  box-sizing: border-box;
}

.page-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 16px;
  flex-wrap: wrap;
  gap: 12px;
}

.page-title {
  margin: 0 0 4px;
  font-size: 20px;
  font-weight: 700;
  color: var(--text-primary, #0f172a);
}

.page-desc {
  margin: 0;
  font-size: 13px;
  color: var(--text-secondary, #64748b);
}

.header-right {
  display: flex;
  gap: 10px;
  align-items: center;
}

/* 顶部 KPI */
.kpi-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
  margin-bottom: 16px;
  width: 100%;
}

.kpi-card {
  background: var(--surface);
  border: 1px solid var(--border-color, #e2e8f0);
  border-radius: 8px;
  padding: 14px 16px;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.03);
  min-width: 0;
}

.kpi-label {
  font-size: 13px;
  font-weight: 500;
  color: var(--text-secondary, #64748b);
  margin-bottom: 6px;
}

.kpi-value {
  font-size: 26px;
  font-weight: 700;
  line-height: 1.2;
}

.kpi-unit {
  font-size: 14px;
  font-weight: 500;
  color: var(--ink-2);
}

.text-danger {
  color: #ef4444;
}

.text-success {
  color: #10b981;
}

.text-primary {
  color: #2563eb;
}

.text-amber {
  color: #f59e0b;
}

.text-purple {
  color: #8b5cf6;
}

.kpi-foot {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 10px;
  font-size: 12px;
}

.kpi-badge {
  padding: 2px 6px;
  border-radius: 4px;
  font-size: 11px;
  font-weight: 600;
}

.badge-danger {
  background: var(--bg);
  color: #b91c1c;
}

.badge-pass {
  background: var(--bg);
  color: #166534;
}

.kpi-trend {
  font-weight: 600;
  color: #10b981;
}

.kpi-sub {
  color: var(--ink-2);
}

.kpi-sub-link {
  color: #2563eb;
  text-decoration: none;
  font-weight: 500;
}

.kpi-sub-link:hover {
  text-decoration: underline;
}

/* 聚焦工单通知 */
.focus-notice-card {
  background: var(--bg);
  border: 1px solid #bfdbfe;
  border-radius: 10px;
  padding: 14px 18px;
  margin-bottom: 20px;
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.focus-left {
  display: flex;
  gap: 12px;
  align-items: center;
}

.focus-icon {
  font-size: 20px;
}

.focus-title {
  font-size: 14px;
  font-weight: 600;
  color: #1e3a8a;
  margin-bottom: 2px;
}

.focus-desc {
  font-size: 12px;
  color: #3b82f6;
}

/* 主卡片与选项卡 */
.feedback-card {
  background: var(--surface);
  border: 1px solid var(--border-color, #e2e8f0);
  border-radius: 10px;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.04);
  overflow: hidden;
}

.feedback-tabs {
  display: flex;
  background: var(--bg);
  border-bottom: 1px solid #e2e8f0;
  padding: 0 16px;
  gap: 8px;
}

.tab-btn {
  border: none;
  background: transparent;
  padding: 14px 18px;
  font-size: 14px;
  font-weight: 500;
  color: var(--ink-2);
  cursor: pointer;
  position: relative;
  display: flex;
  align-items: center;
  gap: 8px;
  transition: all 0.15s ease;
}

.tab-btn:hover {
  color: var(--ink);
}

.tab-btn.active {
  color: #2563eb;
  font-weight: 600;
}

.tab-btn.active::after {
  content: '';
  position: absolute;
  bottom: -1px;
  left: 0;
  right: 0;
  height: 2px;
  background: #2563eb;
}

.tab-badge {
  font-size: 11px;
  background: var(--bg);
  color: var(--ink);
  padding: 1px 7px;
  border-radius: 10px;
}

.tab-badge.has-items {
  background: var(--bg);
  color: #b91c1c;
  font-weight: 700;
}

.tab-content {
  padding: 20px;
}

/* 待标注与已标注列表 */
.feedback-items {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.feedback-item-card {
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  background: var(--surface);
  padding: 16px;
  transition: all 0.2s ease;
}

.feedback-item-card:hover {
  border-color: var(--line);
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.04);
}

.feedback-item-card.is-focused {
  border-color: #2563eb;
  box-shadow: 0 0 0 1px #2563eb;
  background: var(--surface);
}

.item-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12px;
  flex-wrap: wrap;
  gap: 10px;
}

.head-left {
  display: flex;
  align-items: center;
  gap: 8px;
}

.tag-dislike {
  background: var(--bg);
  color: #dc2626;
  font-size: 11px;
  font-weight: 600;
  padding: 2px 8px;
  border-radius: 4px;
}

.tag-ticket {
  background: #fef3c7;
  color: #92400e;
  font-size: 11px;
  font-weight: 600;
  padding: 2px 8px;
  border-radius: 4px;
}

.tag-scene {
  background: var(--bg);
  color: var(--ink);
  font-size: 11px;
  padding: 2px 8px;
  border-radius: 4px;
}

.head-right {
  display: flex;
  align-items: center;
  gap: 12px;
  font-size: 12px;
  color: var(--ink-2);
}

.trace-id code {
  font-family: ui-monospace, monospace;
  color: var(--ink-2);
  background: var(--bg);
  padding: 1px 4px;
  border-radius: 3px;
}

/* 对话还原气泡 */
.conversation-box {
  background: var(--bg);
  border: 1px solid #f1f5f9;
  border-radius: 8px;
  padding: 14px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.chat-row {
  display: flex;
  gap: 10px;
  align-items: flex-start;
}

.avatar-label {
  font-size: 11px;
  font-weight: 700;
  padding: 2px 6px;
  border-radius: 4px;
  flex-shrink: 0;
  margin-top: 2px;
}

.avatar-label.user {
  background: var(--bg);
  color: #0369a1;
}

.avatar-label.ai {
  background: var(--bg);
  color: #7e22ce;
}

.chat-bubble {
  font-size: 13px;
  line-height: 1.6;
  padding: 8px 12px;
  border-radius: 6px;
  max-width: 90%;
}

.user-bubble {
  background: var(--surface);
  border: 1px solid #e2e8f0;
  color: var(--ink);
  font-weight: 500;
}

.ai-bubble {
  background: var(--surface);
  border: 1px solid #e2e8f0;
  color: var(--ink);
}

.user-comment-alert {
  margin-top: 4px;
  background: var(--bg);
  border: 1px dashed #fed7aa;
  border-radius: 6px;
  padding: 8px 12px;
  display: flex;
  gap: 8px;
  align-items: center;
}

.comment-icon {
  font-size: 14px;
}

.comment-label {
  font-size: 12px;
  font-weight: 600;
  color: #c2410c;
}

.comment-text {
  font-size: 12px;
  color: #9a3412;
  font-weight: 500;
}

/* 动作条 */
.action-footer {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 14px;
  flex-wrap: wrap;
}

.action-label {
  font-size: 13px;
  font-weight: 600;
  color: var(--ink);
}

.chips-group {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}

.action-btn-tag {
  border: 1px solid #cbd5e1;
  background: var(--surface);
  color: var(--ink);
  padding: 5px 12px;
  font-size: 12px;
  font-weight: 500;
  border-radius: 6px;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  transition: all 0.15s ease;
}

.action-btn-tag:hover {
  border-color: #2563eb;
  color: #2563eb;
  background: var(--bg);
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.05);
}

.action-btn-tag.tag-knowledge_gap:hover {
  border-color: #f59e0b;
  color: #b45309;
  background: #fef3c7;
}

.action-btn-tag.tag-retrieval_error:hover {
  border-color: #ef4444;
  color: #b91c1c;
  background: var(--bg);
}

.action-btn-tag.tag-quality_issue:hover {
  border-color: #8b5cf6;
  color: #6d28d9;
  background: var(--bg);
}

.action-btn-tag.tag-data_conflict:hover {
  border-color: #f97316;
  color: #c2410c;
  background: #ffedd5;
}

/* 已标注卡片特有样式 */
.tag-done {
  font-size: 11px;
  font-weight: 600;
  padding: 2px 8px;
  border-radius: 4px;
}

.tag--amber {
  background: #fef3c7;
  color: #92400e;
}

.tag--red {
  background: var(--bg);
  color: #b91c1c;
}

.tag--purple {
  background: var(--bg);
  color: #6b21a8;
}

.tag--blue {
  background: var(--bg);
  color: #1e40af;
}

.tag--gray {
  background: var(--bg);
  color: var(--ink);
}

.head-operator {
  font-size: 12px;
  color: var(--ink-2);
}

.conversation-box.compact {
  padding: 10px 12px;
  gap: 6px;
}

.compact-row {
  font-size: 12px;
  line-height: 1.5;
  display: flex;
  gap: 4px;
}

.compact-label {
  font-weight: 600;
  color: var(--ink);
  flex-shrink: 0;
}

.compact-text {
  color: var(--ink);
}

.compact-text.text-secondary {
  color: var(--ink-2);
}

.done-summary-bar {
  background: var(--bg);
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  padding: 12px 16px;
  margin-bottom: 16px;
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.summary-title {
  font-size: 13px;
  font-weight: 700;
  color: var(--ink);
  margin-right: 12px;
}

.summary-breakdown {
  font-size: 12px;
  color: var(--ink-2);
}

.done-actions-footer {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-top: 12px;
}

.link-group {
  display: flex;
  gap: 16px;
}

.footer-link {
  font-size: 12px;
  color: #2563eb;
  text-decoration: none;
  font-weight: 500;
}

.footer-link:hover {
  text-decoration: underline;
}

/* 空状态 */
.empty-state {
  padding: 50px 0;
  text-align: center;
}

.empty-icon {
  font-size: 36px;
  margin-bottom: 8px;
}

.empty-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--ink);
}

.empty-desc {
  font-size: 12px;
  color: var(--ink-2);
  margin-top: 4px;
}

@media (max-width: 1200px) {
  .kpi-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 640px) {
  .kpi-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
