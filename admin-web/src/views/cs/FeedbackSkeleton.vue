<script setup lang="ts">
/**
 * B17 反馈标注 —— 严格对照原型 feedback.html 与 PRD 业务规则：
 * 1. 点踩反馈关联唯一 traceId，展示问答对话与用户留言；
 * 2. 待标注 / 已标注 双 Tab 切换与计数胶囊；
 * 3. 5 类核心归因标注（知识缺失、检索召回错误、回答质量差、数据冲突、无效反馈）一键打标；
 * 4. 标注闭环联动进入知识库管理、黄金题库、模型治理与质量报表。
 */
import { computed, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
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

const CATEGORY_KEYS: AnnotationCategory[] = [
  'KNOWLEDGE_GAP',
  'RETRIEVAL_ERROR',
  'QUALITY_ISSUE',
  'DATA_CONFLICT',
  'INVALID',
]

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

const todoList = computed(() => feedbacks.value.filter((item) => item.status === 'PENDING'))
const doneList = computed(() => feedbacks.value.filter((item) => item.status === 'ANNOTATED'))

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
    ElMessage.success(resolveFeedbackActionNotice(category))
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
  <div class="admin-page feedback-page">
    <!-- 顶栏（严格对齐原型 admin-top） -->
    <div class="admin-top">
      <div>
        <span class="micro">客服与质量 · B17</span>
        <h1 class="h1">反馈标注</h1>
      </div>
      <div class="admin-top__actions" style="display: flex; gap: 12px; align-items: center">
        <span class="caption">点踩反馈关联 traceId，标注后进入知识修复或 Prompt 优化</span>
        <button
          class="btn btn--ghost btn--sm"
          type="button"
          :disabled="loading || acting"
          @click="loadData"
        >
          刷新
        </button>
      </div>
    </div>

    <!-- 原型标准 Tabs 切换 -->
    <div class="tabs mb-16">
      <button
        :class="{ active: activeTab === 'todo' }"
        @click="activeTab = 'todo'"
      >
        待标注<span class="count">{{ todoList.length }}</span>
      </button>
      <button
        :class="{ active: activeTab === 'done' }"
        @click="activeTab = 'done'"
      >
        已标注<span v-if="doneList.length > 0" class="count">{{ doneList.length }}</span>
      </button>
    </div>

    <!-- 待标注面板（严格对照原型 #fb-todo） -->
    <div v-show="activeTab === 'todo'">
      <div v-if="loading && !todoList.length" class="empty">
        <p class="caption">加载待标注反馈…</p>
      </div>
      <div v-else-if="todoList.length > 0">
        <div
          v-for="item in todoList"
          :key="item.id"
          class="card panel mb-12"
        >
          <div style="display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; gap: 8px">
            <span class="tag tag--red">👎 点踩</span>
            <span class="caption">
              traceId: <code>{{ item.traceId }}</code> · {{ item.createdAt }} · {{ item.scene }}
            </span>
          </div>

          <div class="notice notice--warn" style="margin: 12px 0">
            <strong>用户问：</strong>{{ item.question }}<br />
            <strong>AI 答：</strong>{{ item.answer }}
            <span v-if="item.userComment">
              ——用户点踩并留言：<b>「{{ item.userComment }}」</b>
            </span>
          </div>

          <div style="display: flex; gap: 8px; flex-wrap: wrap; align-items: center">
            <span class="caption">标注为：</span>
            <button
              v-for="key in CATEGORY_KEYS"
              :key="key"
              type="button"
              class="chip"
              :title="ANNOTATION_CATEGORY_MAP[key].hint"
              :disabled="acting"
              @click="annotateItem(item, key)"
            >
              {{ ANNOTATION_CATEGORY_MAP[key].label }}
            </button>
          </div>
        </div>
      </div>
      <div v-else class="empty">
        <h3>所有点踩反馈已标注完成</h3>
        <p>当前待标注队列已清空，新的点踩反馈将自动同步进此工作台。</p>
      </div>
    </div>

    <!-- 已标注归档面板（严格对照原型 #fb-done） -->
    <div v-show="activeTab === 'done'">
      <div class="empty mb-16" style="padding: 16px 20px; text-align: left">
        <h3 style="margin-bottom: 6px">今日已标注 {{ stats.annotatedCount || doneList.length }} 条</h3>
        <p style="margin: 0; color: var(--muted, #909399)">
          知识缺失 {{ stats.categoryDistribution.KNOWLEDGE_GAP || 0 }} ·
          检索错误 {{ stats.categoryDistribution.RETRIEVAL_ERROR || 0 }} ·
          数据冲突 {{ stats.categoryDistribution.DATA_CONFLICT || 0 }} ·
          Prompt质量差 {{ stats.categoryDistribution.QUALITY_ISSUE || 0 }} ·
          无效反馈 {{ stats.categoryDistribution.INVALID || 0 }} —— 已自动汇总进「RAG 质量报表」。
        </p>
      </div>

      <div v-if="doneList.length > 0">
        <div
          v-for="item in doneList"
          :key="item.id"
          class="card panel mb-12"
        >
          <div style="display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; gap: 8px">
            <div style="display: flex; gap: 8px; align-items: center">
              <span class="tag" :class="formatFeedbackCategoryTag(item.annotationCategory).tagClass">
                已标注：{{ formatFeedbackCategoryTag(item.annotationCategory).label }}
              </span>
              <span class="caption">
                traceId: <code>{{ item.traceId }}</code> · {{ item.annotatedAt || item.createdAt }} · 操作人：{{ item.annotator || '系统运营员' }}
              </span>
            </div>
            <div style="display: flex; gap: 8px; align-items: center">
              <RouterLink
                v-if="formatFeedbackCategoryTag(item.annotationCategory).targetRoute"
                :to="formatFeedbackCategoryTag(item.annotationCategory).targetRoute"
                class="btn btn--text btn--sm"
              >
                {{ formatFeedbackCategoryTag(item.annotationCategory).targetActionLabel }} →
              </RouterLink>
              <button
                type="button"
                class="btn btn--text btn--sm"
                style="color: var(--muted, #909399)"
                :disabled="acting"
                @click="resetItem(item)"
              >
                重新标注
              </button>
            </div>
          </div>

          <div class="caption mt-8" style="font-size: 13px; line-height: 1.6">
            <p style="margin: 4px 0"><strong>问：</strong>{{ item.question }}</p>
            <p style="margin: 4px 0"><strong>答：</strong>{{ item.answer }}</p>
            <p v-if="item.userComment" style="margin: 4px 0; color: var(--danger, #f56c6c)">
              <strong>用户留言：</strong>{{ item.userComment }}
            </p>
          </div>
        </div>
      </div>
      <div v-else class="empty">
        <h3>暂无已标注记录</h3>
        <p>在「待标注」Tab 中对点踩反馈完成归因标注后，将自动汇总展示于此。</p>
      </div>
    </div>
  </div>
</template>

<style scoped>
.feedback-page {
  padding: 8px 4px 24px;
}
.mb-16 {
  margin-bottom: 16px;
}
.mb-12 {
  margin-bottom: 12px;
}
.mt-8 {
  margin-top: 8px;
}
</style>
