<script setup lang="ts">
/**
 * B17 反馈标注 —— 严格对照原型 feedback.html。
 * 点踩反馈关联 traceId，支持原因分类标注，闭环进入知识库修复或 Prompt 调优流程。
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
    const label = ANNOTATION_CATEGORY_MAP[category]?.label || category
    ElMessage.success(`已标注反馈 #${item.id} 为「${label}」`)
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

function getCategoryMeta(cat?: AnnotationCategory) {
  if (!cat) return null
  return ANNOTATION_CATEGORY_MAP[cat] || null
}

onMounted(() => {
  void loadData()
})
</script>

<template>
  <div class="cs-page">
    <header class="page-head">
      <div>
        <p class="micro">客服与质量 · B17</p>
        <h1>反馈标注工作台</h1>
        <p class="caption">
          点踩反馈关联 traceId，支持一键分类标注，闭环进入知识库切片修复或 Prompt 调优流程。
        </p>
      </div>
      <div class="head-actions">
        <el-tag type="info">待标注：{{ stats.pendingCount }} 条 · 已标注：{{ stats.annotatedCount }} 条</el-tag>
        <button
          class="btn btn--ghost btn--sm ml-8"
          type="button"
          :disabled="loading || acting"
          @click="loadData"
        >
          刷新
        </button>
      </div>
    </header>

    <div class="metrics-row mb-16">
      <div class="metric-pill">
        <span>待标注待办</span>
        <strong>{{ stats.pendingCount }}</strong>
      </div>
      <div class="metric-pill">
        <span>知识缺失归因</span>
        <strong>{{ stats.categoryDistribution.KNOWLEDGE_GAP }}</strong>
      </div>
      <div class="metric-pill">
        <span>检索召回错误</span>
        <strong>{{ stats.categoryDistribution.RETRIEVAL_ERROR }}</strong>
      </div>
      <div class="metric-pill">
        <span>Prompt 质量差</span>
        <strong>{{ stats.categoryDistribution.QUALITY_ISSUE }}</strong>
      </div>
      <div class="metric-pill">
        <span>商品数据冲突</span>
        <strong>{{ stats.categoryDistribution.DATA_CONFLICT }}</strong>
      </div>
    </div>

    <el-tabs v-model="activeTab" type="card">
      <el-tab-pane :label="`待标注 (${todoList.length})`" name="todo">
        <div v-if="loading && !todoList.length" class="empty-loading">
          <p class="caption">加载待标注反馈…</p>
        </div>
        <div v-else-if="todoList.length > 0">
          <el-card
            v-for="item in todoList"
            :key="item.id"
            shadow="never"
            class="feedback-card mb-12"
          >
            <div class="card-top">
              <div class="card-meta">
                <el-tag type="danger" effect="plain">👎 点踩</el-tag>
                <el-tag v-if="item.reasonLabel" size="small" type="warning" class="ml-8">
                  {{ item.reasonLabel }}
                </el-tag>
                <span class="caption ml-8">
                  traceId: <code>{{ item.traceId }}</code> · {{ item.createdAt }} · {{ item.scene }}
                </span>
              </div>
            </div>

            <el-alert
              type="warning"
              :closable="false"
              class="dialog-box"
            >
              <template #title>
                <div class="dialog-text">
                  <p><strong>用户问：</strong>{{ item.question }}</p>
                  <p><strong>AI 答：</strong>{{ item.answer }}</p>
                  <p v-if="item.userComment" class="text-danger">
                    <strong>用户反馈留言：</strong>{{ item.userComment }}
                  </p>
                </div>
              </template>
            </el-alert>

            <div class="chips-row">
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
          </el-card>
        </div>
        <el-empty v-else description="所有点踩反馈已标注完成" />
      </el-tab-pane>

      <el-tab-pane :label="`已标注 (${doneList.length})`" name="done">
        <div v-if="loading && !doneList.length" class="empty-loading">
          <p class="caption">加载已标注归档…</p>
        </div>
        <div v-else-if="doneList.length > 0">
          <el-card
            v-for="item in doneList"
            :key="item.id"
            shadow="never"
            class="feedback-card feedback-card--done mb-12"
          >
            <div class="card-top">
              <div class="card-meta">
                <el-tag type="success">
                  已标注：{{ getCategoryMeta(item.annotationCategory)?.label || item.annotationCategory }}
                </el-tag>
                <span class="caption ml-8">
                  traceId: <code>{{ item.traceId }}</code> · 标注时间：{{ item.annotatedAt }} · 操作人：{{ item.annotator }}
                </span>
              </div>
              <div class="card-actions">
                <button
                  type="button"
                  class="btn btn--text btn--sm"
                  :disabled="acting"
                  @click="resetItem(item)"
                >
                  重新标注
                </button>
              </div>
            </div>

            <div class="dialog-text caption mt-8">
              <p><strong>问：</strong>{{ item.question }}</p>
              <p><strong>答：</strong>{{ item.answer }}</p>
              <p v-if="item.userComment"><strong>用户留言：</strong>{{ item.userComment }}</p>
            </div>

            <div v-if="getCategoryMeta(item.annotationCategory)" class="next-step-row mt-12">
              <span class="caption">闭环流转建议：</span>
              <RouterLink
                :to="getCategoryMeta(item.annotationCategory)!.targetRoute"
                class="action-link"
              >
                <button type="button" class="btn btn--primary btn--sm">
                  {{ getCategoryMeta(item.annotationCategory)!.targetActionLabel }} →
                </button>
              </RouterLink>
            </div>
          </el-card>
        </div>
        <el-empty v-else description="暂无已归档标注记录" />
      </el-tab-pane>
    </el-tabs>
  </div>
</template>

<style scoped>
.cs-page {
  padding: 8px 4px 24px;
}
.page-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  margin-bottom: 16px;
}
.page-head h1 {
  margin: 4px 0 8px;
  font-size: 22px;
}
.micro {
  margin: 0;
  font-size: 12px;
  letter-spacing: 0.06em;
  color: #909399;
  text-transform: uppercase;
}
.caption {
  margin: 0;
  color: #909399;
  font-size: 13px;
}
.mb-12 {
  margin-bottom: 12px;
}
.mb-16 {
  margin-bottom: 16px;
}
.mt-8 {
  margin-top: 8px;
}
.mt-12 {
  margin-top: 12px;
}
.ml-8 {
  margin-left: 8px;
}
.metrics-row {
  display: flex;
  gap: 12px;
  flex-wrap: wrap;
}
.metric-pill {
  flex: 1;
  min-width: 140px;
  background: var(--bg-surface, #fff);
  border: 1px solid var(--line-light, #ebeef5);
  border-radius: 6px;
  padding: 10px 14px;
  display: flex;
  flex-direction: column;
}
.metric-pill span {
  font-size: 12px;
  color: #909399;
}
.metric-pill strong {
  font-size: 20px;
  margin-top: 4px;
  color: var(--ink, #303133);
}
.feedback-card {
  border-left: 4px solid var(--el-color-danger);
}
.feedback-card--done {
  border-left: 4px solid var(--el-color-success);
}
.card-top {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}
.card-meta {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
}
.dialog-box {
  margin: 10px 0;
}
.dialog-text p {
  margin: 4px 0;
  font-size: 13px;
  line-height: 1.5;
}
.text-danger {
  color: var(--el-color-danger);
}
.chips-row {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
  align-items: center;
  margin-top: 10px;
}
.next-step-row {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}
.action-link {
  text-decoration: none;
}
.empty-loading {
  padding: 32px;
  text-align: center;
}
</style>
