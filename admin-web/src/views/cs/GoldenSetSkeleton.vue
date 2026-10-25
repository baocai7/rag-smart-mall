<script setup lang="ts">
/**
 * B19 黄金问题集 —— 完整全功能高拟真基准题库与自动化评测工作台。
 * 严格对照原型 golden-set.html：
 * 1. 评测数据集版本冻结保障评测可复现性
 * 2. 基准测试案例表（问题、期望行为、期望来源、执行结果）
 * 3. 自动化评测调度（Recall@10、MRR、通过率、失败溯源定位）
 * 4. 新建评测数据集弹窗与案例即时切换
 */
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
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
  formatCaseResultTag,
} from './golden-set-data'

const loading = ref(false)
const runningEval = ref(false)
const datasets = ref<GoldenDataset[]>([...DEMO_GOLDEN_DATASETS])
const selectedDatasetId = ref('set-v5')
const testCases = ref<GoldenTestCase[]>([...DEMO_BASELINE_TEST_CASES])
const caseFilter = ref<'ALL' | 'PASS' | 'FAIL'>('ALL')

const lastRun = ref<EvaluationRunResult>({ ...DEMO_LAST_EVAL_RUN })

// 新建数据集弹窗
const createDialogVisible = ref(false)
const createForm = reactive({
  name: '',
  description: '',
})

const filteredCases = computed(() => {
  if (caseFilter.value === 'ALL') return testCases.value
  return testCases.value.filter((c) => c.lastResult === caseFilter.value)
})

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
  await loadCases()
}

async function handleRunEvaluation() {
  if (!selectedDatasetId.value) return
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
  void loadDatasets()
})
</script>

<template>
  <div class="admin-page golden-set-page" v-loading="loading">
    <!-- 顶栏（严格对齐原型 admin-top） -->
    <div class="admin-top">
      <div>
        <span class="micro">客服与质量 · B19</span>
        <h1 class="h1">黄金问题集</h1>
      </div>
      <div style="display: flex; gap: 10px; align-items: center">
        <button
          type="button"
          class="btn btn--ghost"
          @click="openCreateDialog"
        >
          ＋ 新建数据集
        </button>
        <button
          type="button"
          class="btn btn--primary"
          :disabled="runningEval"
          @click="handleRunEvaluation"
        >
          {{ runningEval ? '评测中...' : '▶ 运行评测' }}
        </button>
      </div>
    </div>

    <div class="grid-2" style="grid-template-columns: 320px 1fr; gap: 16px">
      <!-- 数据集侧栏（严格对照原型） -->
      <section class="card panel">
        <h3 class="h3" style="margin-bottom: 12px">数据集</h3>
        <div style="display: flex; flex-direction: column; gap: 8px">
          <div
            v-for="ds in datasets"
            :key="ds.id"
            class="card panel"
            :style="
              ds.id === selectedDatasetId
                ? 'border-color: var(--primary, #1e56a0); background: var(--primary-softer, #f0f7ff); padding: 12px; cursor: pointer'
                : 'padding: 12px; cursor: pointer'
            "
            @click="selectDataset(ds)"
          >
            <strong style="font-size: 14px">{{ ds.name }}</strong>
            <p class="caption" style="margin: 4px 0 0">{{ ds.statusLabel }}</p>
          </div>
        </div>
        <div class="notice notice--info" style="margin-top: 12px">
          评测中的数据集版本会被冻结，防止边改边测导致结果不可复现。
        </div>
      </section>

      <!-- 案例列表与最近运行（严格对照原型） -->
      <div>
        <div class="card table-card mb-16">
          <table class="data">
            <thead>
              <tr>
                <th style="width: 60px">#</th>
                <th>问题</th>
                <th>期望行为</th>
                <th>期望来源</th>
                <th style="width: 100px">最近结果</th>
              </tr>
            </thead>
            <tbody>
              <tr v-if="filteredCases.length === 0">
                <td colspan="5" style="text-align: center; color: var(--muted, #909399)">
                  当前数据集暂无测试案例
                </td>
              </tr>
              <tr v-for="c in filteredCases" :key="c.id">
                <td>{{ c.caseNo }}</td>
                <td><strong>{{ c.question }}</strong></td>
                <td>{{ c.expectedBehavior }}</td>
                <td>{{ c.expectedSource }}</td>
                <td>
                  <span class="tag" :class="formatCaseResultTag(c.lastResult).tagClass">
                    {{ formatCaseResultTag(c.lastResult).label }}
                  </span>
                </td>
              </tr>
            </tbody>
          </table>
        </div>

        <!-- 最近评测运行面板 -->
        <section class="card panel">
          <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 12px">
            <h3 class="h3" style="margin: 0">最近评测运行</h3>
            <span class="tag tag--green">{{ lastRun.evalId }} 完成</span>
          </div>

          <div class="stat-grid" style="grid-template-columns: repeat(3, 1fr)">
            <div>
              <p class="num" style="font-size: 24px; margin: 4px 0">
                {{ lastRun.passedCases }}/{{ lastRun.totalCases }}
              </p>
              <span class="caption">通过案例</span>
            </div>
            <div>
              <p class="num" style="font-size: 24px; margin: 4px 0">{{ lastRun.recallAt10 }}</p>
              <span class="caption">Recall@10</span>
            </div>
            <div>
              <p class="num" style="font-size: 24px; margin: 4px 0">{{ lastRun.failedCasesCount }}</p>
              <span class="caption">失败案例（#003 等）</span>
            </div>
          </div>

          <div v-if="lastRun.failureAnalysis" class="notice notice--warn" style="margin-top: 14px">
            {{ lastRun.failureAnalysis }}
          </div>
        </section>
      </div>
    </div>

    <!-- 新建数据集弹窗 -->
    <el-dialog
      v-model="createDialogVisible"
      title="新建黄金评测集"
      width="480px"
      destroy-on-close
    >
      <el-form label-position="top">
        <el-form-item label="数据集名称" required>
          <el-input v-model="createForm.name" placeholder="如：商城问答黄金集 v6" />
        </el-form-item>
        <el-form-item label="描述与测试意图">
          <el-input
            v-model="createForm.description"
            type="textarea"
            :rows="3"
            placeholder="评测范围，如：覆盖商品规格问答与多轮追问回归验证"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <button type="button" class="btn btn--ghost btn--sm" @click="createDialogVisible = false">取消</button>
        <button type="button" class="btn btn--primary btn--sm" @click="submitCreateDataset">立即创建</button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.golden-set-page {
  padding: 8px 4px 24px;
}
.mb-16 {
  margin-bottom: 16px;
}
.stat-grid {
  display: grid;
  gap: 16px;
}
.num {
  font-weight: 700;
  color: var(--text-primary, #303133);
}
@media (max-width: 900px) {
  .grid-2 {
    grid-template-columns: 1fr !important;
  }
}
</style>
