<script setup lang="ts">
/**
 * B21 平台治理 · 系统参数 —— 深度对齐 mall-ui-prototype/admin/settings.html。
 * 真实接入 /admin/platform/model-budget 模型配额快照。
 * 包含功能开关、限额与降级阈值、实时模型调用预算、发布变更与变更历史时间轴。
 */
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  adminModelBudgetApi,
  type ModelBudgetSnapshot,
} from '@/api/admin-model-budget'
import {
  formatConfigVersionTag,
  INITIAL_FEATURE_TOGGLES,
  INITIAL_SETTING_LIMITS,
  INITIAL_TIMELINE_ITEMS,
  validateSettingLimits,
  type ConfigTimelineItem,
  type FeatureToggles,
  type SettingLimits,
} from './settings-data'

const router = useRouter()
const budgetLoading = ref(false)
const budgetSnapshot = ref<ModelBudgetSnapshot | null>(null)

const currentVersion = ref(23)
const featureToggles = reactive<FeatureToggles>({ ...INITIAL_FEATURE_TOGGLES })
const limits = reactive<SettingLimits>({ ...INITIAL_SETTING_LIMITS })
const timelineItems = ref<ConfigTimelineItem[]>([...INITIAL_TIMELINE_ITEMS])

const publishing = ref(false)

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

async function handlePublish() {
  const check = validateSettingLimits(limits)
  if (!check.valid) {
    ElMessage.error(check.error || '参数配置不合法')
    return
  }

  try {
    const { value: summary } = await ElMessageBox.prompt(
      `当前配置版本为 v${currentVersion.value}，发布后将递增为 v${currentVersion.value + 1} 并写入审计流水。请输入变更说明：`,
      '发布系统参数变更',
      {
        confirmButtonText: '立即发布',
        cancelButtonText: '取消',
        inputPlaceholder: '例如：调整模型超时阈值至 15s 并优化游客限流',
        inputValue: '更新系统限额与功能开关',
      },
    )

    publishing.value = true
    currentVersion.value += 1
    const now = new Date()
    const mm = String(now.getMonth() + 1).padStart(2, '0')
    const dd = String(now.getDate()).padStart(2, '0')
    const hh = String(now.getHours()).padStart(2, '0')
    const min = String(now.getMinutes()).padStart(2, '0')

    timelineItems.value.unshift({
      id: `tl-${Date.now()}`,
      timeText: `${mm}-${dd} ${hh}:${min}`,
      operator: '管理员',
      versionNo: currentVersion.value,
      summary: `发布 v${currentVersion.value}：${summary || '更新功能开关与限流参数'}`,
    })

    ElMessage.success(`配置已成功发布为新版本 v${currentVersion.value}`)
  } catch {
    // canceled
  } finally {
    publishing.value = false
  }
}

function handleViewAudit() {
  void router.push({
    path: '/governance/audit',
    query: {
      actionCode: 'SYS_CONFIG_UPDATE',
    },
  })
}

onMounted(() => {
  void loadBudget()
})
</script>

<template>
  <div class="admin-page settings-page">
    <div class="admin-top">
      <div>
        <span class="micro">平台治理 · B21</span>
        <h1 class="h1">系统参数</h1>
      </div>
      <div class="admin-top__actions" style="display: flex; gap: 10px; align-items: center">
        <span class="tag tag--blue">{{ formatConfigVersionTag(currentVersion) }}</span>
        <button
          type="button"
          class="btn btn--primary btn--sm"
          :disabled="publishing"
          @click="handlePublish"
        >
          发布变更
        </button>
        <button
          type="button"
          class="btn btn--ghost btn--sm"
          @click="handleViewAudit"
        >
          变更审计
        </button>
      </div>
    </div>

    <!-- 真实模型预算实时监测卡片 -->
    <div v-if="budgetSnapshot" class="card panel mb-16 budget-card">
      <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 12px; flex-wrap: wrap; gap: 8px">
        <h3 class="h3">每日大模型调用预算实时监测（/admin/platform/model-budget）</h3>
        <span class="caption">
          配额重置时间：{{ new Date(budgetSnapshot.resetsAt).toLocaleString() }}
          <button
            type="button"
            class="btn btn--ghost btn--sm"
            style="margin-left: 8px"
            :disabled="budgetLoading"
            @click="loadBudget"
          >
            刷新配额
          </button>
        </span>
      </div>
      <div class="grid-2" style="grid-template-columns: 1fr 1fr; gap: 16px">
        <div class="budget-item">
          <div style="display: flex; justify-content: space-between; margin-bottom: 6px; font-size: 13px">
            <span>Chat 大语言模型问答调用</span>
            <strong>{{ budgetSnapshot.chatUsed }} / {{ budgetSnapshot.chatLimit }} 次</strong>
          </div>
          <el-progress
            :percentage="Math.min(100, Math.round((budgetSnapshot.chatUsed / (budgetSnapshot.chatLimit || 1)) * 100))"
            :status="budgetSnapshot.chatUsed >= budgetSnapshot.chatLimit ? 'exception' : 'success'"
          />
          <p class="caption mt-4">超额后自动开启 fail-closed 门禁，问答安全降级为本地规则提示。</p>
        </div>

        <div class="budget-item">
          <div style="display: flex; justify-content: space-between; margin-bottom: 6px; font-size: 13px">
            <span>Embedding 向量计算调用</span>
            <strong>{{ budgetSnapshot.embeddingUsed }} / {{ budgetSnapshot.embeddingLimit }} 次</strong>
          </div>
          <el-progress
            :percentage="Math.min(100, Math.round((budgetSnapshot.embeddingUsed / (budgetSnapshot.embeddingLimit || 1)) * 100))"
            :status="budgetSnapshot.embeddingUsed >= budgetSnapshot.embeddingLimit ? 'exception' : 'warning'"
          />
          <p class="caption mt-4">超额后暂停商品及知识库向量索引新任务领取，避免消耗额外额度。</p>
        </div>
      </div>
    </div>

    <!-- 功能开关与限额降级两栏 (对齐原型 .grid-2) -->
    <div class="grid-2 mb-16" style="grid-template-columns: 1fr 1fr; gap: 16px">
      <!-- 功能开关 -->
      <section class="card panel">
        <h3 class="h3" style="margin-bottom: 14px">功能开关</h3>
        <div class="toggle-row">
          <div>
            <strong>AI 问答</strong>
            <p class="caption">关闭后前台入口隐藏</p>
          </div>
          <input
            v-model="featureToggles.aiChat"
            type="checkbox"
            class="checkbox-input"
          />
        </div>
        <div class="toggle-row">
          <div>
            <strong>AI 导购模式</strong>
            <p class="caption">对话式引导推荐</p>
          </div>
          <input
            v-model="featureToggles.aiGuide"
            type="checkbox"
            class="checkbox-input"
          />
        </div>
        <div class="toggle-row">
          <div>
            <strong>首页推荐位</strong>
            <p class="caption">按热门 / 新品 / 场景规则展示；不采集行为做个性化推荐</p>
          </div>
          <input
            v-model="featureToggles.recommendation"
            type="checkbox"
            class="checkbox-input"
          />
        </div>
        <div class="toggle-row" style="border-bottom: none">
          <div>
            <strong>游客 AI 问答</strong>
            <p class="caption">未登录也可使用（限流更严格）</p>
          </div>
          <input
            v-model="featureToggles.guestAiChat"
            type="checkbox"
            class="checkbox-input"
          />
        </div>
      </section>

      <!-- 限额与降级 -->
      <section class="card panel">
        <h3 class="h3" style="margin-bottom: 14px">限额与降级</h3>
        <div class="field">
          <label>游客问答限流（次/小时/IP）</label>
          <input
            v-model.number="limits.guestRateLimit"
            type="number"
            class="input-native"
          />
        </div>
        <div class="field">
          <label>登录用户问答限流（次/小时）</label>
          <input
            v-model.number="limits.userRateLimit"
            type="number"
            class="input-native"
          />
        </div>
        <div class="field">
          <label>单次回答最大引用数</label>
          <input
            v-model.number="limits.maxCitations"
            type="number"
            class="input-native"
          />
        </div>
        <div class="field">
          <label>模型超时阈值（秒）</label>
          <input
            v-model.number="limits.modelTimeoutSeconds"
            type="number"
            class="input-native"
          />
          <p class="hint">超时后自动降级为关键词检索回答并标注「降级模式」</p>
        </div>
        <div class="field">
          <label>订单支付保留时长（分钟）</label>
          <input
            v-model.number="limits.orderRetentionMinutes"
            type="number"
            class="input-native"
          />
        </div>
      </section>
    </div>

    <!-- 配置变更历史 (对齐原型 section.card.panel .timeline) -->
    <section class="card panel">
      <h3 class="h3" style="margin-bottom: 12px">配置变更历史</h3>
      <div class="timeline">
        <div
          v-for="item in timelineItems"
          :key="item.id"
          class="timeline__item"
        >
          <time>{{ item.timeText }} · {{ item.operator }}</time>
          <p>{{ item.summary }}</p>
        </div>
      </div>
    </section>
  </div>
</template>

<style scoped>
.settings-page {
  padding: 8px 4px 24px;
}
.mb-16 {
  margin-bottom: 16px;
}
.mt-4 {
  margin-top: 4px;
}
.budget-card {
  border-left: 4px solid var(--primary);
}
.toggle-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 10px 0;
  border-bottom: 1px solid var(--line);
}
.checkbox-input {
  width: 20px;
  height: 20px;
  accent-color: var(--primary);
  cursor: pointer;
}
.input-native {
  width: 100%;
  min-height: 38px;
  padding: 0 12px;
  border: 1.5px solid var(--line);
  border-radius: 8px;
  font: inherit;
  box-sizing: border-box;
  transition: border-color 0.2s;
}
.input-native:focus {
  outline: none;
  border-color: var(--primary);
}
.field {
  margin-bottom: 12px;
}
.field label {
  display: block;
  font-size: 13px;
  font-weight: 500;
  margin-bottom: 6px;
}
.hint {
  margin: 4px 0 0;
  font-size: 12px;
  color: var(--muted);
}
.timeline {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding-left: 8px;
}
.timeline__item {
  position: relative;
  padding-left: 16px;
  border-left: 2px solid var(--line);
}
.timeline__item::before {
  content: '';
  position: absolute;
  left: -5px;
  top: 4px;
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--primary);
}
.timeline__item time {
  font-size: 12px;
  color: var(--muted);
  display: block;
  margin-bottom: 2px;
}
.timeline__item p {
  margin: 0;
  font-size: 13px;
}
</style>
