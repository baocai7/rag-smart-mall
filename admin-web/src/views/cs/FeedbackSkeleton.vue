<script setup lang="ts">
/**
 * B17 反馈标注 —— 对照原型 feedback.html。
 * 点踩反馈关联 traceId，支持原因分类标注，闭环进入知识库修复或 Prompt 调优流程。
 */
import { computed, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { ElMessage } from 'element-plus'

interface FeedbackItem {
  id: string
  traceId: string
  createdAt: string
  scene: string
  question: string
  answer: string
  reasonLabel: string
  userComment?: string
  status: 'PENDING' | 'ANNOTATED'
  annotationCategory?: string
  annotatedAt?: string
  annotator?: string
}

const CATEGORY_OPTIONS = [
  { value: 'KNOWLEDGE_GAP', label: '知识缺失', hint: '需在知识库补充切片或说明书' },
  { value: 'RETRIEVAL_ERROR', label: '检索召回错误', hint: '向量/BM25 相似度阈值未命中' },
  { value: 'QUALITY_ISSUE', label: '回答质量差', hint: '需在模型档案与 Prompt 管理中调优系统提示词' },
  { value: 'DATA_CONFLICT', label: '数据冲突', hint: '规格表与文档描述不一致' },
  { value: 'INVALID', label: '无效反馈', hint: '用户提问超出范围或误操作' },
]

const INITIAL_FEEDBACKS: FeedbackItem[] = [
  {
    id: 'fb-101',
    traceId: 'tr-20261021-08f2',
    createdAt: '今天 18:42',
    scene: 'AI 助手全页',
    question: '智听 Pro 能连 Switch 吗？',
    answer: '「支持蓝牙连接的设备都可以使用。」',
    reasonLabel: '答非所问',
    userComment: 'Switch 蓝牙音频有延迟和编码限制，没有给出具体适配说明。',
    status: 'PENDING',
  },
  {
    id: 'fb-102',
    traceId: 'tr-20261021-07a1',
    createdAt: '今天 17:15',
    scene: '商品详情抽屉',
    question: '这个键盘有背光吗？',
    answer: '引用《K87 说明书》回答「支持三段式背光」。',
    reasonLabel: '事实错误',
    userComment: '商品详情页规格表明确标注为无背光版，文档与规格冲突。',
    status: 'PENDING',
  },
  {
    id: 'fb-103',
    traceId: 'tr-20261021-06c3',
    createdAt: '今天 15:30',
    scene: 'AI 导购模式',
    question: '推荐一款续航超过 24 小时的耳机',
    answer: '推荐了「智听 Air」，宣称单次续航 30 小时。',
    reasonLabel: '信息过时',
    userComment: '官方数据单次续航为 6 小时，搭配充电盒才可达 24 小时以上。',
    status: 'PENDING',
  },
]

const STORAGE_KEY = 'admin_feedback_annotations_v1'

const activeTab = ref<'todo' | 'done'>('todo')
const feedbacks = ref<FeedbackItem[]>([])

function loadFeedbacks() {
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    if (raw) {
      feedbacks.value = JSON.parse(raw)
      return
    }
  } catch {
    // handled
  }
  feedbacks.value = [...INITIAL_FEEDBACKS]
}

function saveFeedbacks() {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(feedbacks.value))
  } catch {
    // handled
  }
}

const todoList = computed(() => feedbacks.value.filter((item) => item.status === 'PENDING'))
const doneList = computed(() => feedbacks.value.filter((item) => item.status === 'ANNOTATED'))

function annotateItem(item: FeedbackItem, category: string) {
  item.status = 'ANNOTATED'
  item.annotationCategory = category
  item.annotatedAt = new Date().toLocaleString()
  item.annotator = '管理员'
  saveFeedbacks()
  const label = CATEGORY_OPTIONS.find((c) => c.value === category)?.label || category
  ElMessage.success(`已将反馈 #${item.id} 标注为「${label}」`)
}

function resetItem(item: FeedbackItem) {
  item.status = 'PENDING'
  item.annotationCategory = undefined
  item.annotatedAt = undefined
  item.annotator = undefined
  saveFeedbacks()
  ElMessage.info(`已撤销反馈 #${item.id} 的标注状态`)
}

function getCategoryLabel(cat?: string) {
  return CATEGORY_OPTIONS.find((c) => c.value === cat)?.label || cat || '未分类'
}

onMounted(() => {
  loadFeedbacks()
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
        <el-tag type="info">待标注：{{ todoList.length }} 条 · 已标注：{{ doneList.length }} 条</el-tag>
      </div>
    </header>

    <el-tabs v-model="activeTab" type="card">
      <el-tab-pane :label="`待标注 (${todoList.length})`" name="todo">
        <div v-if="todoList.length > 0">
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
                <span class="caption ml-8">traceId: <code>{{ item.traceId }}</code> · {{ item.createdAt }} · {{ item.scene }}</span>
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
              <span class="caption">标注问题分类：</span>
              <el-button
                v-for="opt in CATEGORY_OPTIONS"
                :key="opt.value"
                size="small"
                round
                @click="annotateItem(item, opt.value)"
              >
                {{ opt.label }}
              </el-button>
            </div>
          </el-card>
        </div>
        <el-empty v-else description="所有点踩反馈已标注完成" />
      </el-tab-pane>

      <el-tab-pane :label="`已标注 (${doneList.length})`" name="done">
        <div v-if="doneList.length > 0">
          <el-card
            v-for="item in doneList"
            :key="item.id"
            shadow="never"
            class="feedback-card feedback-card--done mb-12"
          >
            <div class="card-top">
              <div class="card-meta">
                <el-tag type="success">已标注：{{ getCategoryLabel(item.annotationCategory) }}</el-tag>
                <span class="caption ml-8">
                  traceId: <code>{{ item.traceId }}</code> · 标注时间：{{ item.annotatedAt }} · 操作人：{{ item.annotator }}
                </span>
              </div>
              <div class="card-actions">
                <el-button link type="primary" size="small" @click="resetItem(item)">
                  重新标注
                </el-button>
              </div>
            </div>

            <div class="dialog-text caption mt-8">
              <p><strong>问：</strong>{{ item.question }}</p>
              <p><strong>答：</strong>{{ item.answer }}</p>
              <p v-if="item.userComment"><strong>用户留言：</strong>{{ item.userComment }}</p>
            </div>

            <div class="next-step-row mt-12">
              <span class="caption">推荐改进动作：</span>
              <RouterLink
                v-if="item.annotationCategory === 'KNOWLEDGE_GAP' || item.annotationCategory === 'DATA_CONFLICT'"
                to="/knowledge/sources"
                class="action-link"
              >
                <el-button size="small" type="primary" plain>
                  去知识库管理修订文档与分块
                </el-button>
              </RouterLink>
              <RouterLink
                v-else-if="item.annotationCategory === 'QUALITY_ISSUE'"
                to="/governance/models"
                class="action-link"
              >
                <el-button size="small" type="success" plain>
                  去治理中心调优 Prompt 模板
                </el-button>
              </RouterLink>
              <RouterLink
                v-else
                to="/governance/health"
                class="action-link"
              >
                <el-button size="small" plain>
                  查看健康与告警日志
                </el-button>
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
.mt-8 {
  margin-top: 8px;
}
.mt-12 {
  margin-top: 12px;
}
.ml-8 {
  margin-left: 8px;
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
</style>
