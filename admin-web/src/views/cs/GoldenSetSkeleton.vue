<script setup lang="ts">
import '@/styles/functional-pages.scss'
/**
 * B19 黄金问题集 —— 完整全功能高拟真基准题库与自动化评测工作台。
 * 严格对照原型 golden-set.html：
 * 1. 评测数据集版本冻结保障评测可复现性
 * 2. 基准测试案例表（问题、期望行为、期望来源、执行结果）
 * 3. 自动化评测调度（Recall@10、MRR、通过率、失败溯源定位）
 * 4. 新建评测数据集弹窗与案例即时切换
 * 5. 接入全局统一 AdminPagination
 * 6. 自适应弹性布局（minmax(0, 1fr) 防横向撑爆与溢出截断）
 */
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  adminQualityApi,
  type EvaluationRunResult,
  type GoldenDataset,
  type GoldenTestCase,
} from '@/api/admin-quality'
import {
  DEMO_GOLDEN_DATASETS,
  DEMO_BASELINE_TEST_CASES,
  DEMO_LAST_EVAL_RUN,
  calculatePassRate,
} from './golden-set-data'
import AdminPagination from '@/components/common/AdminPagination.vue'

const route = useRoute()
const router = useRouter()

const loading = ref(false)
const runningEval = ref(false)
const datasets = ref<GoldenDataset[]>([...DEMO_GOLDEN_DATASETS])
const selectedDatasetId = ref('set-v5')
const testCases = ref<GoldenTestCase[]>([...DEMO_BASELINE_TEST_CASES])
const caseFilter = ref<'ALL' | 'PASS' | 'FAIL'>('ALL')
const searchKeyword = ref('')

// 分页状态
const currentPage = ref(1)
const pageSize = ref(10)

// 失败详情模态窗
const selectedCaseForDetail = ref<GoldenTestCase | null>(null)
const caseDetailVisible = ref(false)

function showCaseDetail(row: unknown) {
  selectedCaseForDetail.value = row as GoldenTestCase
  caseDetailVisible.value = true
}

function syncQueryKeyword() {
  const kw = typeof route.query.kw === 'string' ? route.query.kw.trim() : (typeof route.query.q === 'string' ? route.query.q.trim() : '')
  if (kw) {
    searchKeyword.value = kw
  }
  const filter = typeof route.query.filter === 'string' ? route.query.filter.toUpperCase() : ''
  if (filter === 'PASS' || filter === 'FAIL' || filter === 'ALL') {
    caseFilter.value = filter
  }
}

const lastRun = ref<EvaluationRunResult>({ ...DEMO_LAST_EVAL_RUN })

// 新建数据集弹窗
const createDialogVisible = ref(false)
const createForm = reactive({
  name: '',
  description: '',
})

const activeDataset = computed(() => {
  return datasets.value.find((ds) => ds.id === selectedDatasetId.value) || datasets.value[0]
})

const filteredCases = computed(() => {
  let list = testCases.value
  if (caseFilter.value !== 'ALL') {
    list = list.filter((c) => c.lastResult === caseFilter.value)
  }
  const kw = searchKeyword.value.trim().toLowerCase()
  if (kw) {
    list = list.filter(
      (c) =>
        c.question.toLowerCase().includes(kw) ||
        c.expectedBehavior.toLowerCase().includes(kw) ||
        c.expectedSource.toLowerCase().includes(kw) ||
        c.caseNo.toLowerCase().includes(kw),
    )
  }
  return list
})

const pagedCases = computed(() => {
  const start = (currentPage.value - 1) * pageSize.value
  return filteredCases.value.slice(start, start + pageSize.value)
})

watch([caseFilter, searchKeyword, selectedDatasetId], () => {
  currentPage.value = 1
})

function clearSearch() {
  searchKeyword.value = ''
  if (route.query.kw || route.query.q) {
    const nextQuery = { ...route.query }
    delete nextQuery.kw
    delete nextQuery.q
    void router.replace({ query: nextQuery })
  }
}

async function loadDatasets() {
  loading.value = true
  try {
    const list = await adminQualityApi.getDatasets()
    if (list && list.length > 0) {
      datasets.value = list
      if (!selectedDatasetId.value) {
        selectedDatasetId.value = list[0].id
      }
    }
    await loadCases()
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '加载评测数据集失败')
  } finally {
    loading.value = false
  }
}

async function loadCases() {
  if (!selectedDatasetId.value) return
  try {
    const cases = await adminQualityApi.getTestCases(selectedDatasetId.value)
    testCases.value = cases || []
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '加载基准测试案例失败')
  }
}

async function selectDataset(dataset: GoldenDataset) {
  selectedDatasetId.value = dataset.id
  caseFilter.value = 'ALL'
  currentPage.value = 1
  await loadCases()
}

async function handleRunEvaluation() {
  if (!selectedDatasetId.value) return
  try {
    await ElMessageBox.confirm(
      `确定对当前数据集「${activeDataset.value?.name}」启动全量自动化回归评测吗？评测将调度模型与向量库进行 120+ 题离线召回与意图校验。`,
      '启动回归评测',
      {
        confirmButtonText: '立即执行',
        cancelButtonText: '取消',
        type: 'info',
      },
    )
  } catch {
    return
  }

  runningEval.value = true
  ElMessage.info('评测运行已排队，正在执行黄金集离线评测…')
  try {
    const result = await adminQualityApi.runEvaluation(selectedDatasetId.value)
    lastRun.value = result
    ElMessage.success(`评测运行 ${result.evalId} 完成：Recall@10 为 ${result.recallAt10}`)
    await loadCases()
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '评测执行失败')
  } finally {
    runningEval.value = false
  }
}

function openCreateDialog() {
  createForm.name = ''
  createForm.description = ''
  createDialogVisible.value = true
}

async function submitCreateDataset() {
  if (!createForm.name.trim()) {
    ElMessage.warning('请输入数据集名称')
    return
  }
  try {
    const created = await adminQualityApi.createDataset({
      name: createForm.name.trim(),
      description: createForm.description.trim(),
    })
    ElMessage.success(`已创建新数据集「${created.name}」`)
    createDialogVisible.value = false
    await loadDatasets()
    selectedDatasetId.value = created.id
    await loadCases()
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '创建数据集失败')
  }
}

onMounted(() => {
  syncQueryKeyword()
  void loadDatasets()
})

watch(
  () => route.query,
  () => syncQueryKeyword(),
)
</script>

<template>
  <div data-functional-page="GoldenSetSkeleton" class="admin-page golden-set-page" v-loading="loading">
    <!-- 顶栏 -->
    <div class="page-header">
      <div class="header-left">
        <h1 class="page-title">黄金问题集</h1>
        <p class="page-desc">基准评测题库与自动化回归测试台，版本冻结保障评测结果可复现、可追溯</p>
      </div>
      <div class="header-right">
        <el-button @click="openCreateDialog">
          ＋ 新建数据集
        </el-button>
        <el-button
          type="primary"
          :loading="runningEval"
          @click="handleRunEvaluation"
        >
          ▶ 运行自动化评测
        </el-button>
      </div>
    </div>

    <!-- 顶部 4 大核心指标卡 -->
    <div class="kpi-grid">
      <div class="kpi-card">
        <div class="kpi-label">当前数据集规模</div>
        <div class="kpi-value">{{ activeDataset?.totalCases || testCases.length }} <span class="kpi-unit">题</span></div>
        <div class="kpi-foot">
          <span class="kpi-badge badge-active">{{ activeDataset?.frozen ? '版本冻结' : '编辑中' }}</span>
          <span class="kpi-sub">{{ activeDataset?.name }}</span>
        </div>
      </div>

      <div class="kpi-card">
        <div class="kpi-label">最近评测通过率</div>
        <div class="kpi-value text-success">
          {{ calculatePassRate(lastRun.passedCases, lastRun.totalCases) }}
        </div>
        <div class="kpi-foot">
          <span class="kpi-trend trend-up">通过 {{ lastRun.passedCases }} / {{ lastRun.totalCases }}</span>
          <span class="kpi-sub">运行 {{ lastRun.evalId }}</span>
        </div>
      </div>

      <div class="kpi-card">
        <div class="kpi-label">Recall@10 检索召回</div>
        <div class="kpi-value text-primary">{{ lastRun.recallAt10 }}</div>
        <div class="kpi-foot">
          <span class="kpi-badge badge-info">达标目标 ≥ 0.90</span>
          <span class="kpi-sub">Top-10 命中</span>
        </div>
      </div>

      <div class="kpi-card">
        <div class="kpi-label">MRR 倒数平均排名</div>
        <div class="kpi-value">{{ lastRun.mrr }}</div>
        <div class="kpi-foot">
          <span class="kpi-trend trend-neutral">精准度 {{ (lastRun.citationPrecision * 100).toFixed(1) }}%</span>
          <span class="kpi-sub">引用置信度</span>
        </div>
      </div>
    </div>

    <!-- 主体双栏区域 -->
    <div class="workspace-grid">
      <!-- 左侧：数据集选择与管理 -->
      <div class="card dataset-sidebar">
        <div class="sidebar-header">
          <div class="sidebar-title">评测数据集版本</div>
          <span class="sidebar-count">{{ datasets.length }} 个</span>
        </div>
        <div class="dataset-list">
          <div
            v-for="ds in datasets"
            :key="ds.id"
            class="dataset-item"
            :class="{ active: ds.id === selectedDatasetId }"
            @click="selectDataset(ds)"
          >
            <div class="dataset-top">
              <span class="dataset-name">{{ ds.name }}</span>
              <span
                class="status-pill"
                :class="ds.status === 'ACTIVE' ? 'pill-green' : 'pill-gray'"
              >
                {{ ds.status === 'ACTIVE' ? '当前使用' : '已归档' }}
              </span>
            </div>
            <div class="dataset-meta">
              <span>{{ ds.totalCases }} 题</span>
              <span class="meta-dot">·</span>
              <span>{{ ds.frozen ? '版本已冻结' : '允许编辑' }}</span>
            </div>
            <p v-if="ds.description" class="dataset-desc">{{ ds.description }}</p>
          </div>
        </div>

        <div class="dataset-footer-notice">
          <div class="notice-icon">🔒</div>
          <div class="notice-text">
            基准评测数据集版本强制冻结，防止在回归测试过程中篡改用例导致评测结果失真。
          </div>
        </div>
      </div>

      <!-- 右侧：基准测试案例列表与最近运行结果 -->
      <div class="cases-area">
        <!-- 表格主卡片 -->
        <div class="card table-card">
          <div class="table-toolbar">
            <div class="segmented-tabs">
              <button
                type="button"
                class="seg-btn"
                :class="{ active: caseFilter === 'ALL' }"
                @click="caseFilter = 'ALL'"
              >
                全部用例 <span class="badge">{{ testCases.length }}</span>
              </button>
              <button
                type="button"
                class="seg-btn"
                :class="{ active: caseFilter === 'PASS' }"
                @click="caseFilter = 'PASS'"
              >
                通过 <span class="badge badge-pass">{{ testCases.filter((c) => c.lastResult === 'PASS').length }}</span>
              </button>
              <button
                type="button"
                class="seg-btn"
                :class="{ active: caseFilter === 'FAIL' }"
                @click="caseFilter = 'FAIL'"
              >
                失败 <span class="badge badge-fail">{{ testCases.filter((c) => c.lastResult === 'FAIL').length }}</span>
              </button>
            </div>

            <div class="search-box">
              <el-input
                v-model="searchKeyword"
                placeholder="搜索问题或期望来源…"
                clearable
                style="width: 200px"
              />
              <el-button v-if="searchKeyword" size="small" @click="clearSearch">
                清空
              </el-button>
            </div>
          </div>

          <!-- 关键词过滤提示 -->
          <div v-if="searchKeyword" class="search-notice">
            <span>📌 正在筛选含「<strong>{{ searchKeyword }}</strong>」的基准案例（共匹配到 {{ filteredCases.length }} 条）</span>
            <el-button link type="primary" size="small" @click="clearSearch">清除条件</el-button>
          </div>

          <!-- 表格主体 -->
          <el-table
            :data="pagedCases"
            stripe
            style="width: 100%"
            class="golden-table"
          >
            <el-table-column prop="caseNo" label="#" width="60" align="center">
              <template #default="{ row }">
                <span class="case-no">{{ row.caseNo }}</span>
              </template>
            </el-table-column>

            <el-table-column label="基准提问" min-width="160" show-overflow-tooltip>
              <template #default="{ row }">
                <span class="question-title">{{ row.question }}</span>
              </template>
            </el-table-column>

            <el-table-column label="期望行为 / 标准回答" min-width="160" show-overflow-tooltip>
              <template #default="{ row }">
                <span class="expected-behavior">{{ row.expectedBehavior }}</span>
              </template>
            </el-table-column>

            <el-table-column label="期望知识来源" width="140" show-overflow-tooltip>
              <template #default="{ row }">
                <span class="source-tag">{{ row.expectedSource }}</span>
              </template>
            </el-table-column>

            <el-table-column label="最近结果" width="85" align="center">
              <template #default="{ row }">
                <el-tag
                  :type="row.lastResult === 'PASS' ? 'success' : row.lastResult === 'FAIL' ? 'danger' : 'info'"
                  size="small"
                  effect="light"
                  round
                >
                  {{ row.lastResult === 'PASS' ? '✓ 通过' : row.lastResult === 'FAIL' ? '✗ 失败' : '排队中' }}
                </el-tag>
              </template>
            </el-table-column>

            <el-table-column label="说明 / 归因" width="140" align="center">
              <template #default="{ row }">
                <div v-if="row.lastResult === 'FAIL'" class="failure-cell">
                  <el-tooltip :content="row.failureReason || '点击查看归因详情'" placement="top" :max-width="320">
                    <span class="fail-badge" @click="showCaseDetail(row)">
                      ⚠️ 召回异常 (查看)
                    </span>
                  </el-tooltip>
                </div>
                <span v-else class="text-success-label">✓ 符合预期</span>
              </template>
            </el-table-column>

            <template #empty>
              <div class="empty-placeholder">
                <div class="empty-icon">📂</div>
                <div class="empty-title">暂无符合条件的测试用例</div>
                <p class="empty-desc">当前数据集或筛选条件下未检索到相关基准题</p>
              </div>
            </template>
          </el-table>

          <!-- 统一分页底栏 -->
          <AdminPagination
            v-model:current-page="currentPage"
            v-model:page-size="pageSize"
            :total="filteredCases.length"
            :page-sizes="[10, 20, 50, 100]"
          />
        </div>

        <!-- 最近评测报告与失败归因卡片 -->
        <div class="card report-card">
          <div class="report-header">
            <div class="report-title-group">
              <h3 class="report-title">自动化评测报告归因</h3>
              <span class="report-tag">运行编号：{{ lastRun.evalId }}</span>
            </div>
            <span class="report-time">{{ lastRun.completedAt }}</span>
          </div>

          <div v-if="lastRun.failureAnalysis" class="analysis-box">
            <div class="analysis-icon">🔍</div>
            <div class="analysis-content">
              <div class="analysis-heading">失败溯源与优化建议</div>
              <p class="analysis-text">{{ lastRun.failureAnalysis }}</p>
            </div>
          </div>
          <div v-else class="analysis-box success">
            <div class="analysis-icon">🎉</div>
            <div class="analysis-content">
              <div class="analysis-heading">全部基准测试项均已通过</div>
              <p class="analysis-text">所有问答与工具检索均符合基准集预期，各项指标表现健康。</p>
            </div>
          </div>
        </div>
      </div>
    </div>

    <!-- 案例归因详情弹窗 -->
    <el-dialog data-functional-overlay="GoldenSetSkeleton"
      v-model="caseDetailVisible"
      title="基准测试案例归因详情"
      width="540px"
      destroy-on-close
    >
      <div v-if="selectedCaseForDetail" class="case-detail-dialog-body">
        <div class="detail-grid">
          <div class="detail-item">
            <span class="detail-label">用例编号：</span>
            <span class="case-no">#{{ selectedCaseForDetail.caseNo }}</span>
          </div>
          <div class="detail-item">
            <span class="detail-label">当前结果：</span>
            <el-tag :type="selectedCaseForDetail.lastResult === 'PASS' ? 'success' : 'danger'" size="small">
              {{ selectedCaseForDetail.lastResult === 'PASS' ? '通过' : '失败' }}
            </el-tag>
          </div>
        </div>

        <div class="detail-block">
          <div class="block-title">基准提问</div>
          <div class="block-content">{{ selectedCaseForDetail.question }}</div>
        </div>

        <div class="detail-block">
          <div class="block-title">期望行为 / 标准回答</div>
          <div class="block-content">{{ selectedCaseForDetail.expectedBehavior }}</div>
        </div>

        <div class="detail-block">
          <div class="block-title">期望知识来源</div>
          <div class="block-content">
            <span class="source-tag">{{ selectedCaseForDetail.expectedSource }}</span>
          </div>
        </div>

        <div v-if="selectedCaseForDetail.failureReason" class="failure-analysis-card">
          <div class="fail-head">
            <span class="fail-icon">⚠️</span>
            <span class="fail-title">失败溯源原因与索引一致性排查</span>
          </div>
          <p class="fail-body">{{ selectedCaseForDetail.failureReason }}</p>
        </div>
      </div>
      <template #footer>
        <div class="dialog-footer">
          <el-button @click="caseDetailVisible = false">关闭</el-button>
          <RouterLink to="/knowledge/sources">
            <el-button type="primary">前往知识库排查</el-button>
          </RouterLink>
        </div>
      </template>
    </el-dialog>

    <!-- 新建数据集弹窗 -->
    <el-dialog data-functional-overlay="GoldenSetSkeleton"
      v-model="createDialogVisible"
      title="新建黄金评测集"
      width="500px"
      destroy-on-close
    >
      <el-form label-position="top">
        <el-form-item label="数据集名称" required>
          <el-input v-model="createForm.name" placeholder="例如：商城问答黄金集 v6（大促专项）" />
        </el-form-item>
        <el-form-item label="描述与评测意图">
          <el-input
            v-model="createForm.description"
            type="textarea"
            :rows="3"
            placeholder="评测范围，如：覆盖商品规格问答、多轮追问回归与边界合规校验"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <div class="dialog-footer">
          <el-button @click="createDialogVisible = false">取消</el-button>
          <el-button type="primary" @click="submitCreateDataset">立即创建</el-button>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.golden-set-page {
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

/* KPI 指标网格：采用 minmax(0, 1fr) 防止子项溢出 */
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
  font-size: 12px;
  font-weight: 500;
  color: var(--text-secondary, #64748b);
  margin-bottom: 4px;
}

.kpi-value {
  font-size: 24px;
  font-weight: 700;
  color: var(--text-primary, #0f172a);
  line-height: 1.2;
}

.kpi-unit {
  font-size: 13px;
  font-weight: 500;
  color: var(--text-secondary, #64748b);
}

.text-success {
  color: #10b981;
}

.text-primary {
  color: #2563eb;
}

.kpi-foot {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-top: 8px;
  font-size: 11px;
  flex-wrap: wrap;
}

.kpi-badge {
  padding: 1px 5px;
  border-radius: 4px;
  font-size: 11px;
  font-weight: 600;
}

.badge-active {
  background: var(--bg);
  color: #2563eb;
}

.badge-info {
  background: var(--bg);
  color: var(--ink);
}

.kpi-trend {
  font-weight: 600;
}

.trend-up {
  color: #10b981;
}

.trend-neutral {
  color: var(--ink-2);
}

.kpi-sub {
  color: var(--ink-2);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* 工作区网格：左栏 260px，右栏 minmax(0, 1fr) 严防撑爆 */
.workspace-grid {
  display: grid;
  grid-template-columns: 260px minmax(0, 1fr);
  gap: 16px;
  align-items: start;
  width: 100%;
}

/* 左侧数据集侧栏 */
.dataset-sidebar {
  background: var(--surface);
  border: 1px solid var(--border-color, #e2e8f0);
  border-radius: 8px;
  padding: 14px;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.03);
  min-width: 0;
}

.sidebar-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12px;
}

.sidebar-title {
  font-size: 13px;
  font-weight: 700;
  color: var(--text-primary, #0f172a);
}

.sidebar-count {
  font-size: 11px;
  color: var(--ink-2);
  background: var(--bg);
  padding: 1px 6px;
  border-radius: 10px;
}

.dataset-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.dataset-item {
  border: 1px solid #e2e8f0;
  border-radius: 6px;
  padding: 10px 12px;
  cursor: pointer;
  transition: all 0.2s ease;
  background: var(--surface);
}

.dataset-item:hover {
  border-color: var(--line);
  background: var(--bg);
}

.dataset-item.active {
  border-color: #2563eb;
  background: var(--bg);
  box-shadow: 0 0 0 1px #2563eb;
}

.dataset-top {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 4px;
}

.dataset-name {
  font-size: 13px;
  font-weight: 600;
  color: var(--ink);
}

.status-pill {
  font-size: 11px;
  padding: 1px 5px;
  border-radius: 4px;
  font-weight: 500;
}

.pill-green {
  background: var(--bg);
  color: #166534;
}

.pill-gray {
  background: var(--bg);
  color: var(--ink-2);
}

.dataset-meta {
  font-size: 11px;
  color: var(--ink-2);
  display: flex;
  gap: 4px;
  align-items: center;
}

.meta-dot {
  color: var(--ink-2);
}

.dataset-desc {
  font-size: 11px;
  color: var(--ink-2);
  margin: 4px 0 0;
  line-height: 1.4;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.dataset-footer-notice {
  margin-top: 14px;
  padding: 10px;
  background: var(--bg);
  border: 1px dashed #cbd5e1;
  border-radius: 6px;
  display: flex;
  gap: 6px;
  align-items: flex-start;
}

.notice-icon {
  font-size: 13px;
  line-height: 1.3;
}

.notice-text {
  font-size: 11px;
  color: var(--ink-2);
  line-height: 1.4;
}

/* 右侧测试用例主区域 */
.cases-area {
  display: flex;
  flex-direction: column;
  gap: 14px;
  min-width: 0;
  width: 100%;
}

.table-card {
  background: var(--surface);
  border: 1px solid var(--border-color, #e2e8f0);
  border-radius: 8px;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.03);
  overflow: hidden;
  min-width: 0;
  width: 100%;
}

.table-toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 10px 14px;
  border-bottom: 1px solid #f1f5f9;
  flex-wrap: wrap;
  gap: 10px;
}

.segmented-tabs {
  display: flex;
  background: var(--bg);
  padding: 2px;
  border-radius: 6px;
  gap: 2px;
}

.seg-btn {
  border: none;
  background: transparent;
  padding: 5px 10px;
  font-size: 12px;
  font-weight: 500;
  color: var(--ink-2);
  border-radius: 4px;
  cursor: pointer;
  display: flex;
  align-items: center;
  gap: 4px;
  transition: all 0.15s ease;
}

.seg-btn:hover {
  color: var(--ink);
}

.seg-btn.active {
  background: var(--surface);
  color: var(--ink);
  box-shadow: 0 1px 2px rgba(0, 0, 0, 0.05);
  font-weight: 600;
}

.seg-btn .badge {
  font-size: 11px;
  background: var(--bg);
  padding: 0 5px;
  border-radius: 8px;
  color: var(--ink);
}

.seg-btn .badge-pass {
  background: var(--bg);
  color: #166534;
}

.seg-btn .badge-fail {
  background: var(--bg);
  color: #991b1b;
}

.search-box {
  display: flex;
  gap: 6px;
  align-items: center;
}

.search-notice {
  padding: 6px 14px;
  background: var(--bg);
  border-bottom: 1px solid #dbeafe;
  font-size: 12px;
  color: #1e40af;
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.case-no {
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 12px;
  color: var(--ink-2);
  font-weight: 600;
}

.question-title {
  font-weight: 600;
  color: var(--ink);
  font-size: 13px;
}

.expected-behavior {
  font-size: 12px;
  color: var(--ink);
}

.source-tag {
  display: inline-block;
  padding: 1px 6px;
  background: var(--bg);
  border-radius: 4px;
  font-size: 11px;
  color: var(--ink);
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
}

.failure-cell {
  display: flex;
  justify-content: center;
}

.fail-badge {
  display: inline-block;
  font-size: 11px;
  color: #b91c1c;
  background: var(--bg);
  padding: 2px 6px;
  border-radius: 4px;
  cursor: pointer;
  font-weight: 600;
  transition: all 0.15s ease;
}

.fail-badge:hover {
  background: #fecaca;
  text-decoration: underline;
}

.text-success-label {
  color: #10b981;
  font-size: 12px;
}

.empty-placeholder {
  padding: 30px 0;
  text-align: center;
}

.empty-icon {
  font-size: 28px;
  margin-bottom: 6px;
}

.empty-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--ink);
}

.empty-desc {
  font-size: 11px;
  color: var(--ink-2);
  margin: 2px 0 0;
}

/* 报告与归因卡片 */
.report-card {
  background: var(--surface);
  border: 1px solid var(--border-color, #e2e8f0);
  border-radius: 8px;
  padding: 14px 16px;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.03);
  min-width: 0;
}

.report-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 10px;
}

.report-title-group {
  display: flex;
  align-items: center;
  gap: 8px;
}

.report-title {
  margin: 0;
  font-size: 13px;
  font-weight: 700;
  color: var(--ink);
}

.report-tag {
  font-size: 11px;
  background: var(--bg);
  color: var(--ink);
  padding: 1px 6px;
  border-radius: 4px;
  font-family: ui-monospace, monospace;
}

.report-time {
  font-size: 11px;
  color: var(--ink-2);
}

.analysis-box {
  background: var(--bg);
  border: 1px solid #fef3c7;
  border-radius: 6px;
  padding: 10px 12px;
  display: flex;
  gap: 10px;
  align-items: flex-start;
}

.analysis-box.success {
  background: var(--bg);
  border-color: var(--line);
}

.analysis-icon {
  font-size: 16px;
}

.analysis-heading {
  font-size: 12px;
  font-weight: 600;
  color: #92400e;
  margin-bottom: 2px;
}

.analysis-box.success .analysis-heading {
  color: #166534;
}

.analysis-text {
  margin: 0;
  font-size: 12px;
  color: #78350f;
  line-height: 1.5;
}

.analysis-box.success .analysis-text {
  color: #15803d;
}

/* 详情弹窗 */
.case-detail-dialog-body {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.detail-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
  padding-bottom: 10px;
  border-bottom: 1px solid #f1f5f9;
}

.detail-item {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
}

.detail-label {
  color: var(--ink-2);
}

.detail-block {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.block-title {
  font-size: 12px;
  font-weight: 600;
  color: var(--ink);
}

.block-content {
  font-size: 13px;
  color: var(--ink);
  background: var(--bg);
  padding: 8px 10px;
  border-radius: 6px;
  border: 1px solid #f1f5f9;
}

.failure-analysis-card {
  background: var(--bg);
  border: 1px solid #fed7aa;
  border-radius: 6px;
  padding: 10px 12px;
}

.fail-head {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-bottom: 4px;
}

.fail-icon {
  font-size: 14px;
}

.fail-title {
  font-size: 12px;
  font-weight: 700;
  color: #c2410c;
}

.fail-body {
  margin: 0;
  font-size: 12px;
  color: #9a3412;
  line-height: 1.5;
}

.dialog-footer {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
}

@media (max-width: 1200px) {
  .kpi-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .workspace-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (max-width: 640px) {
  .kpi-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
