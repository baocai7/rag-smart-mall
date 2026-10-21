<script setup lang="ts">
/**
 * B21 系统参数与每日模型预算 —— 对照原型 settings.html。
 * 真实接入 /admin/platform/model-budget 模型配额快照。
 */
import { onMounted, ref } from 'vue'
import {
  adminModelBudgetApi,
  type ModelBudgetSnapshot,
} from '@/api/admin-model-budget'

const budgetLoading = ref(false)
const budgetSnapshot = ref<ModelBudgetSnapshot | null>(null)

const featureToggles = ref({
  aiChat: true,
  aiGuide: true,
  recommendation: true,
  guestAiChat: true,
})

const limits = ref({
  guestRateLimit: '20',
  userRateLimit: '100',
  maxCitations: '5',
  modelTimeoutSeconds: '15',
  orderRetentionMinutes: '30',
})

async function loadBudget() {
  budgetLoading.value = true
  try {
    const data = await adminModelBudgetApi.getSnapshot()
    budgetSnapshot.value = data
  } catch {
    // handled
  } finally {
    budgetLoading.value = false
  }
}

onMounted(() => {
  loadBudget()
})
</script>

<template>
  <div class="gov-page">
    <header class="page-head">
      <div>
        <p class="micro">平台治理 · B21</p>
        <h1>系统参数与配额</h1>
        <p class="caption">
          集中管理功能开关、调用限额与降级阈值；实时监控百炼/外部大模型每日调用预算与消耗。
        </p>
      </div>
      <div class="head-actions">
        <el-tag type="primary">配置版本 v23 · 运行中</el-tag>
        <el-button size="small" :loading="budgetLoading" @click="loadBudget">刷新配额</el-button>
      </div>
    </header>

    <!-- 真实模型预算卡片 -->
    <el-card v-if="budgetSnapshot" shadow="never" class="budget-card mb-16">
      <template #header>
        <div class="card-head flex-between">
          <strong>每日大模型调用预算实时监测（/admin/platform/model-budget）</strong>
          <span class="caption">
            配额重置时间：{{ new Date(budgetSnapshot.resetsAt).toLocaleString() }}
          </span>
        </div>
      </template>
      <div class="grid-2">
        <div class="budget-item">
          <div class="budget-header">
            <span>Chat 大语言模型问答调用</span>
            <strong>{{ budgetSnapshot.chatUsed }} / {{ budgetSnapshot.chatLimit }} 次</strong>
          </div>
          <el-progress
            :percentage="Math.min(100, Math.round((budgetSnapshot.chatUsed / (budgetSnapshot.chatLimit || 1)) * 100))"
            :status="budgetSnapshot.chatUsed >= budgetSnapshot.chatLimit ? 'exception' : 'success'"
          />
          <p class="hint">超额后自动开启 fail-closed 门禁，问答安全降级为本地规则提示。</p>
        </div>

        <div class="budget-item">
          <div class="budget-header">
            <span>Embedding 向量计算调用</span>
            <strong>{{ budgetSnapshot.embeddingUsed }} / {{ budgetSnapshot.embeddingLimit }} 次</strong>
          </div>
          <el-progress
            :percentage="Math.min(100, Math.round((budgetSnapshot.embeddingUsed / (budgetSnapshot.embeddingLimit || 1)) * 100))"
            :status="budgetSnapshot.embeddingUsed >= budgetSnapshot.embeddingLimit ? 'exception' : 'warning'"
          />
          <p class="hint">超额后暂停商品及知识库向量索引新任务领取，避免消耗额外额度。</p>
        </div>
      </div>
    </el-card>

    <div class="grid-2">
      <el-card shadow="never">
        <template #header>
          <div class="card-head">
            <strong>功能开关</strong>
          </div>
        </template>
        <div class="toggle-list">
          <div class="toggle-item">
            <div>
              <strong>AI 问答</strong>
              <p class="caption">关闭后前台入口隐藏</p>
            </div>
            <el-switch v-model="featureToggles.aiChat" disabled />
          </div>
          <div class="toggle-item">
            <div>
              <strong>AI 导购模式</strong>
              <p class="caption">对话式引导推荐</p>
            </div>
            <el-switch v-model="featureToggles.aiGuide" disabled />
          </div>
          <div class="toggle-item">
            <div>
              <strong>首页推荐位</strong>
              <p class="caption">按热门 / 新品 / 场景规则展示；不采集行为做个性化推荐</p>
            </div>
            <el-switch v-model="featureToggles.recommendation" disabled />
          </div>
          <div class="toggle-item">
            <div>
              <strong>游客 AI 问答</strong>
              <p class="caption">未登录也可使用（限流更严格）</p>
            </div>
            <el-switch v-model="featureToggles.guestAiChat" disabled />
          </div>
        </div>
      </el-card>

      <el-card shadow="never">
        <template #header>
          <div class="card-head">
            <strong>限额与降级参数（设计约定）</strong>
          </div>
        </template>
        <div class="field-list">
          <div class="field-item">
            <label>游客问答限流（次/小时/IP）</label>
            <el-input v-model="limits.guestRateLimit" disabled />
          </div>
          <div class="field-item">
            <label>登录用户问答限流（次/小时）</label>
            <el-input v-model="limits.userRateLimit" disabled />
          </div>
          <div class="field-item">
            <label>单次回答最大引用数</label>
            <el-input v-model="limits.maxCitations" disabled />
          </div>
          <div class="field-item">
            <label>模型超时阈值（秒）</label>
            <el-input v-model="limits.modelTimeoutSeconds" disabled />
            <p class="hint">超时后自动降级为关键词检索回答并标注「降级模式」</p>
          </div>
          <div class="field-item">
            <label>订单支付保留时长（分钟）</label>
            <el-input v-model="limits.orderRetentionMinutes" disabled />
          </div>
        </div>
      </el-card>
    </div>

    <el-card shadow="never" class="mt-16">
      <template #header>
        <div class="card-head">
          <strong>配置变更审计记录</strong>
        </div>
      </template>
      <el-timeline>
        <el-timeline-item timestamp="2026-10-20 00:00 · 自动化策略" type="primary">
          <p class="timeline-text">每日模型调用配额重置：Chat 1,000 次，Embedding 5,000 次</p>
        </el-timeline-item>
        <el-timeline-item timestamp="2026-09-01 10:00 · 管理员" type="info">
          <p class="timeline-text">发布 v23：游客限流 10 → 20 次/小时</p>
        </el-timeline-item>
        <el-timeline-item timestamp="2026-08-28 15:20 · 管理员" type="info">
          <p class="timeline-text">发布 v22：开启 AI 导购模式</p>
        </el-timeline-item>
      </el-timeline>
    </el-card>
  </div>
</template>

<style scoped>
.gov-page {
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
.head-actions {
  display: flex;
  gap: 12px;
  align-items: center;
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
.mb-16 {
  margin-bottom: 16px;
}
.mt-16 {
  margin-top: 16px;
}
.flex-between {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.budget-card {
  border-left: 4px solid var(--el-color-primary);
}
.budget-item {
  padding: 8px;
}
.budget-header {
  display: flex;
  justify-content: space-between;
  margin-bottom: 8px;
  font-size: 14px;
}
.grid-2 {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
}
.toggle-list {
  display: flex;
  flex-direction: column;
}
.toggle-item {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 12px 0;
  border-bottom: 1px solid var(--el-border-color-lighter);
}
.toggle-item:last-child {
  border-bottom: none;
}
.field-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.field-item label {
  display: block;
  font-size: 13px;
  color: #606266;
  margin-bottom: 6px;
}
.hint {
  margin: 6px 0 0;
  font-size: 12px;
  color: #909399;
}
.timeline-text {
  margin: 0;
  font-size: 13px;
}
@media (max-width: 900px) {
  .grid-2 {
    grid-template-columns: 1fr;
  }
}
</style>
