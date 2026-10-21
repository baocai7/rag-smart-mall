<script setup lang="ts">
/**
 * B19 黄金问题集 —— 完整全功能高拟真基准题库与自动化评测工作台。
 * 严格对照原型 golden-set.html：
 * 1. 评测数据集版本冻结保障评测可复现性
 * 2. 基准测试案例表（问题、期望行为、期望来源、执行结果）
 * 3. 自动化评测调度（Recall@10、MRR、通过率、失败溯源定位）
 * 4. 新建评测数据集抽屉与案例筛选
 */
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { VideoPlay, Plus } from '@element-plus/icons-vue'
import {
  adminQualityApi,
  type EvaluationRunResult,
  type GoldenDataset,
  type GoldenTestCase,
} from '@/api/admin-quality'

const loading = ref(false)
const runningEval = ref(false)
const datasets = ref<GoldenDataset[]>([])
const selectedDatasetId = ref('set-v5')
const testCases = ref<GoldenTestCase[]>([])
const caseFilter = ref<'ALL' | 'PASS' | 'FAIL'>('ALL')

const lastRun = ref<EvaluationRunResult>({
  evalId: 'EVAL-20261021-03',
  datasetId: 'set-v5',
  datasetName: '商城问答黄金集 v5',
  totalCases: 120,
  passedCases: 115,
  recallAt10: 0.912,
  mrr: 0.847,
  citationPrecision: 0.963,
  failedCasesCount: 5,
  failureAnalysis:
    '#003 失败原因：检索召回了 FAQ 旧版本块，建议检查 K87 文档版本切换后的索引一致性。已自动创建排查任务。',
  completedAt: '06:00:00',
})

// 新建数据集弹窗
const createDialogVisible = ref(false)
const createForm = reactive({
  name: '',
  description: '',
})

function asCase(row: unknown): GoldenTestCase {
  return row as GoldenTestCase
}

const selectedDataset = computed(() => {
  return datasets.value.find(d => d.id === selectedDatasetId.value) || datasets.value[0]
})

const filteredCases = computed(() => {
  if (caseFilter.value === 'ALL') return testCases.value
  return testCases.value.filter(c => c.lastResult === caseFilter.value)
})

async function loadDatasets() {
  loading.value = true
  try {
    datasets.value = await adminQualityApi.getDatasets()
    if (datasets.value.length > 0 && !selectedDatasetId.value) {
      selectedDatasetId.value = datasets.value[0].id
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
    testCases.value = await adminQualityApi.getTestCases(selectedDatasetId.value)
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '加载基准测试案例失败')
  }
}

async function selectDataset(dataset: GoldenDataset) {
  selectedDatasetId.value = dataset.id
  caseFilter.value = 'ALL'
  await loadCases()
}

async function handleRunEvaluation() {
  if (!selectedDatasetId.value) return
  runningEval.value = true
  ElMessage.info(`正在触发「${selectedDataset.value?.name}」自动化基准评测，测试用例正在排队执行…`)
  try {
    const result = await adminQualityApi.runEvaluation(selectedDatasetId.value)
    lastRun.value = result
    ElMessage.success(`评测运行 ${result.evalId} 执行完成：Recall@10 为 ${result.recallAt10}`)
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
    ElMessage.success(`成功创建评测数据集「${created.name}」`)
    createDialogVisible.value = false
    await loadDatasets()
    selectedDatasetId.value = created.id
    await loadCases()
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '创建数据集失败')
  }
}

onMounted(() => {
  loadDatasets()
})
</script>

<template>
  <div class="cs-page" v-loading="loading">
    <header class="page-head">
      <div>
        <p class="micro">客服与质量 · B19</p>
        <h1>黄金问题集</h1>
        <p class="caption">
          设计骨架对照原型 golden-set.html。维护基准问答评测题库，版本冻结保障评测可复现性，自动化检验 RAG 检索与回答质量。
        </p>
      </div>
      <div class="head-actions">
        <el-button :icon="Plus" size="small" @click="openCreateDialog">＋ 新建数据集</el-button>
        <el-button
          type="primary"
          :icon="VideoPlay"
          size="small"
          :loading="runningEval"
          @click="handleRunEvaluation"
        >
          ▶ 运行评测
        </el-button>
      </div>
    </header>

    <div class="dataset-layout">
      <!-- 数据集侧栏 -->
      <div class="dataset-sidebar">
        <el-card shadow="never">
          <template #header>
            <div class="card-head">
              <strong>评测数据集</strong>
              <el-tag size="small" type="info">{{ datasets.length }} 个基准集</el-tag>
            </div>
          </template>
          <div class="set-list">
            <div
              v-for="ds in datasets"
              :key="ds.id"
              class="set-card"
              :class="{ 'set-card--active': ds.id === selectedDatasetId }"
              @click="selectDataset(ds)"
            >
              <div class="set-card-header">
                <strong>{{ ds.name }}</strong>
                <el-tag v-if="ds.frozen" type="success" size="small" effect="plain">冻结</el-tag>
              </div>
              <p class="caption">{{ ds.statusLabel }}</p>
            </div>
          </div>
          <el-alert
            type="info"
            :closable="false"
            show-icon
            class="mt-14"
            title="版本冻结规则"
            description="评测中的数据集版本会被自动冻结，防止边改边测导致评测结果不可复现。"
          />
        </el-card>
      </div>

      <!-- 案例详情与运行结果 -->
      <div class="cases-area">
        <el-card shadow="never" class="mb-16">
          <template #header>
            <div class="table-card-head">
              <strong>基准测试案例 · {{ selectedDataset?.name }}</strong>
              <el-radio-group v-model="caseFilter" size="small">
                <el-radio-button label="ALL">全部 ({{ testCases.length }})</el-radio-button>
                <el-radio-button label="PASS">通过</el-radio-button>
                <el-radio-button label="FAIL">失败</el-radio-button>
              </el-radio-group>
            </div>
          </template>
          <el-table :data="filteredCases" empty-text="当前数据集暂无测试案例" stripe>
            <el-table-column label="#" width="65">
              <template #default="{ row }">
                <span class="case-no">{{ asCase(row).caseNo }}</span>
              </template>
            </el-table-column>
            <el-table-column label="问题" min-width="180">
              <template #default="{ row }">
                <strong>{{ asCase(row).question }}</strong>
              </template>
            </el-table-column>
            <el-table-column prop="expectedBehavior" label="期望行为" min-width="190" />
            <el-table-column prop="expectedSource" label="期望来源" min-width="140" />
            <el-table-column label="最近结果" width="100">
              <template #default="{ row }">
                <el-tag
                  :type="asCase(row).lastResult === 'PASS' ? 'success' : 'danger'"
                  size="small"
                >
                  {{ asCase(row).lastResult === 'PASS' ? '通过' : '失败' }}
                </el-tag>
              </template>
            </el-table-column>
          </el-table>
        </el-card>

        <el-card shadow="never">
          <template #header>
            <div class="card-head">
              <strong>最近评测运行结果</strong>
              <el-tag type="success" effect="plain">{{ lastRun.evalId }} 完成</el-tag>
            </div>
          </template>
          <div class="eval-stats">
            <div class="stat-box">
              <p class="num text-primary">
                {{ lastRun.passedCases }}/{{ lastRun.totalCases }}
              </p>
              <span class="caption">通过案例</span>
            </div>
            <div class="stat-box">
              <p class="num text-success">{{ lastRun.recallAt10 }}</p>
              <span class="caption">Recall@10</span>
            </div>
            <div class="stat-box">
              <p class="num text-danger">{{ lastRun.failedCasesCount }}</p>
              <span class="caption">失败案例（#003 等）</span>
            </div>
          </div>
          <el-alert
            type="warning"
            :closable="false"
            show-icon
            class="mt-14"
            title="失败案例分析与归因"
            :description="lastRun.failureAnalysis"
          />
        </el-card>
      </div>
    </div>

    <!-- 新建数据集弹窗 -->
    <el-dialog
      v-model="createDialogVisible"
      title="新建评测黄金数据集"
      width="460px"
      append-to-body
    >
      <el-form label-position="top">
        <el-form-item label="数据集名称" required>
          <el-input v-model="createForm.name" placeholder="如：家电数码问答黄金集 v1" />
        </el-form-item>
        <el-form-item label="数据集描述与覆盖范围">
          <el-input
            v-model="createForm.description"
            type="textarea"
            :rows="3"
            placeholder="说明基准测试覆盖的场景、品类及质量目标"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createDialogVisible = false">取消</el-button>
        <el-button type="primary" @click="submitCreateDataset">创建数据集</el-button>
      </template>
    </el-dialog>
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
.mt-14 {
  margin-top: 14px;
}
.dataset-layout {
  display: grid;
  grid-template-columns: 320px 1fr;
  gap: 16px;
}
.card-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.table-card-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
}
.set-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.set-card {
  padding: 12px;
  border: 1px solid var(--el-border-color);
  border-radius: 8px;
  cursor: pointer;
  transition: all 0.2s ease;
}
.set-card:hover {
  border-color: var(--el-color-primary-light-5);
}
.set-card--active {
  border-color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
}
.set-card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 4px;
}
.case-no {
  font-family: monospace;
  font-weight: 600;
  color: #909399;
}
.eval-stats {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 16px;
  text-align: center;
}
.stat-box .num {
  font-size: 24px;
  font-weight: 700;
  margin: 0 0 6px;
}
.text-primary {
  color: var(--el-color-primary);
}
.text-success {
  color: var(--el-color-success);
}
.text-danger {
  color: var(--el-color-danger);
}
@media (max-width: 900px) {
  .dataset-layout {
    grid-template-columns: 1fr;
  }
}
</style>
