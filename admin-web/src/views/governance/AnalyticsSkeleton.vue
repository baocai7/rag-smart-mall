<script setup lang="ts">
/**
 * B26 搜索分析 —— 对照原型 analytics.html。
 * 真实接入 /admin/catalog/search-analytics 与 /admin/catalog/search-analytics/trends。
 */
import { computed, onMounted, ref } from 'vue'
import {
  adminAnalyticsApi,
  type SearchAnalyticsItem,
  type SearchAnalyticsTrendPoint,
} from '@/api/admin-analytics'

const loading = ref(false)
const trends = ref<SearchAnalyticsTrendPoint[]>([])
const logs = ref<SearchAnalyticsItem[]>([])
const totalLogs = ref(0)
const page = ref(1)
const size = ref(15)
const errorAlert = ref<string | null>(null)

// 默认过去 14 天
const now = new Date()
const twoWeeksAgo = new Date(now.getTime() - 14 * 24 * 3600 * 1000)
const formatDate = (d: Date) => d.toISOString().slice(0, 10)

const dateRange = ref<[string, string]>([formatDate(twoWeeksAgo), formatDate(now)])
const filterOutcome = ref<string>('')
const filterMode = ref<string>('')

const totalSearches = computed(() =>
  trends.value.reduce((acc, cur) => acc + cur.searches, 0),
)

const totalNoResults = computed(() =>
  trends.value.reduce((acc, cur) => acc + cur.noResults, 0),
)

const noResultsRate = computed(() => {
  if (totalSearches.value === 0) return '0.0%'
  return ((totalNoResults.value / totalSearches.value) * 100).toFixed(1) + '%'
})

const avgLatency = computed(() => {
  if (trends.value.length === 0) return '—'
  const active = trends.value.filter((t) => t.searches > 0)
  if (active.length === 0) return '0.0 ms'
  const sum = active.reduce((acc, cur) => acc + cur.averageLatencyMs, 0)
  return (sum / active.length).toFixed(1) + ' ms'
})

const totalDegraded = computed(() =>
  trends.value.reduce((acc, cur) => acc + cur.degraded + cur.unavailable, 0),
)

async function loadAnalyticsData() {
  loading.value = true
  errorAlert.value = null
  const [from, to] = dateRange.value
  try {
    const [trendRes, logRes] = await Promise.all([
      adminAnalyticsApi.dailyTrends(from, to).catch(() => [] as SearchAnalyticsTrendPoint[]),
      adminAnalyticsApi.list({
        from,
        to,
        outcome: filterOutcome.value || undefined,
        mode: filterMode.value || undefined,
        page: page.value,
        size: size.value,
      }).catch(() => ({ items: [], total: 0, page: 1, size: 15 })),
    ])

    trends.value = trendRes
    logs.value = logRes.items
    totalLogs.value = logRes.total
  } catch (err: unknown) {
    errorAlert.value = err instanceof Error ? err.message : '加载搜索分析失败'
  } finally {
    loading.value = false
  }
}

function handleDateChange() {
  page.value = 1
  loadAnalyticsData()
}

function handleFilter() {
  page.value = 1
  loadAnalyticsData()
}

function handlePageChange(p: number) {
  page.value = p
  loadAnalyticsData()
}

onMounted(() => {
  loadAnalyticsData()
})
</script>

<template>
  <div class="gov-page">
    <header class="page-head">
      <div>
        <p class="micro">平台治理 · B26</p>
        <h1>搜索分析</h1>
        <p class="caption">
          统计商品检索趋势、零结果率、降级事件与脱敏遥测明细；严格保护用户隐私，仅存不可逆查询指纹。
        </p>
      </div>
      <div class="head-actions">
        <el-button size="small" :loading="loading" @click="loadAnalyticsData">刷新</el-button>
      </div>
    </header>

    <el-alert
      v-if="errorAlert"
      type="error"
      :closable="false"
      show-icon
      class="mb-16"
      title="分析数据读取提示"
      :description="errorAlert"
    />

    <!-- 周期指标卡 -->
    <div class="stat-grid mb-16">
      <el-card shadow="never" class="stat-card">
        <span class="caption">周期搜索总量</span>
        <p class="num">{{ totalSearches }}</p>
        <span class="trend">近 {{ trends.length }} 天累计搜索量</span>
      </el-card>

      <el-card shadow="never" class="stat-card">
        <span class="caption">零结果率</span>
        <p class="num" :style="{ color: totalNoResults > 0 ? 'var(--el-color-warning)' : 'inherit' }">
          {{ noResultsRate }}
        </p>
        <span class="trend">未命中商品记录次数：{{ totalNoResults }}</span>
      </el-card>

      <el-card shadow="never" class="stat-card">
        <span class="caption">平均检索耗时</span>
        <p class="num">{{ avgLatency }}</p>
        <span class="trend">Elasticsearch + 向量召回平均延迟</span>
      </el-card>

      <el-card shadow="never" class="stat-card">
        <span class="caption">降级与不可用</span>
        <p class="num" :style="{ color: totalDegraded > 0 ? 'var(--el-color-danger)' : 'inherit' }">
          {{ totalDegraded }}
        </p>
        <span class="trend">降级为纯 BM25 或熔断次数</span>
      </el-card>
    </div>

    <!-- 筛选面板 -->
    <el-card shadow="never" class="filter-card mb-16">
      <div class="filter-row">
        <span>统计周期：</span>
        <el-date-picker
          v-model="dateRange"
          type="daterange"
          range-separator="至"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          value-format="YYYY-MM-DD"
          :clearable="false"
          style="width: 250px"
          @change="handleDateChange"
        />
        <span>结果状态：</span>
        <el-select
          v-model="filterOutcome"
          placeholder="全部状态"
          clearable
          style="width: 140px"
          @change="handleFilter"
        >
          <el-option label="命中 (HIT)" value="HIT" />
          <el-option label="无结果 (NO_RESULTS)" value="NO_RESULTS" />
          <el-option label="降级 (DEGRADED)" value="DEGRADED" />
          <el-option label="服务不可用" value="SEARCH_UNAVAILABLE" />
        </el-select>
        <span>检索模式：</span>
        <el-select
          v-model="filterMode"
          placeholder="全部模式"
          clearable
          style="width: 130px"
          @change="handleFilter"
        >
          <el-option label="HYBRID 混合" value="HYBRID" />
          <el-option label="BM25 文本" value="BM25" />
          <el-option label="KNN 向量" value="KNN" />
        </el-select>
      </div>
    </el-card>

    <div class="grid-2 mb-16">
      <!-- 按日趋势表 -->
      <el-card shadow="never">
        <template #header>
          <div class="card-head">
            <strong>每日搜索趋势（近 {{ trends.length }} 天）</strong>
          </div>
        </template>
        <el-table
          v-loading="loading"
          :data="trends"
          size="small"
          stripe
          empty-text="暂无趋势数据"
          max-height="340"
        >
          <el-table-column prop="date" label="日期" width="110" />
          <el-table-column prop="searches" label="搜索量" width="80" align="right" />
          <el-table-column prop="noResults" label="零结果" width="80" align="right">
            <template #default="{ row }">
              <span :style="{ color: row.noResults > 0 ? 'var(--el-color-warning)' : 'inherit' }">
                {{ row.noResults }}
              </span>
            </template>
          </el-table-column>
          <el-table-column prop="degraded" label="降级" width="70" align="right">
            <template #default="{ row }">
              <span :style="{ color: row.degraded > 0 ? 'var(--el-color-danger)' : 'inherit' }">
                {{ row.degraded }}
              </span>
            </template>
          </el-table-column>
          <el-table-column prop="averageLatencyMs" label="平均耗时" min-width="90" align="right">
            <template #default="{ row }">
              {{ row.averageLatencyMs.toFixed(1) }} ms
            </template>
          </el-table-column>
        </el-table>
      </el-card>

      <!-- 隐私与脱敏指引卡片 -->
      <el-card shadow="never" class="notice-card">
        <template #header>
          <div class="card-head">
            <strong>隐私保护与 HMAC 脱敏架构说明</strong>
          </div>
        </template>
        <div class="notice-body">
          <p>
            为严格符合《个人信息保护法》与平台合规审计规范，搜索分析模块执行以下脱敏标准：
          </p>
          <ul>
            <li><strong>不可逆哈希指纹：</strong>日志中仅保留查询词经 HMAC-SHA256 盐值哈希后的十六进制指纹（<code>queryFingerprint</code>），物理数据库中绝不存储明文查询词。</li>
            <li><strong>无用户标识关联：</strong>遥测记录中不包含 UserID、Cookie、IP 真实地址或手机号，切断行为画像关联。</li>
            <li><strong>全链路 Trace 追溯：</strong>每次检索产生唯一 <code>traceId</code>，供技术排查与耗时诊断，支持端到端日志关联。</li>
          </ul>
        </div>
      </el-card>
    </div>

    <!-- 脱敏遥测流水明细表 -->
    <el-card shadow="never">
      <template #header>
        <div class="card-head">
          <strong>脱敏搜索遥测明细流水（共 {{ totalLogs }} 条）</strong>
        </div>
      </template>
      <el-table
        v-loading="loading"
        :data="logs"
        stripe
        empty-text="暂无搜索遥测明细"
      >
        <el-table-column label="ID" prop="id" width="80" />
        <el-table-column label="查询指纹 (HMAC)" min-width="200">
          <template #default="{ row }">
            <code>{{ row.queryFingerprint }}</code>
          </template>
        </el-table-column>
        <el-table-column label="结果状态" width="120">
          <template #default="{ row }">
            <el-tag
              :type="row.outcome === 'HIT' ? 'success' : row.outcome === 'NO_RESULTS' ? 'warning' : 'danger'"
              size="small"
            >
              {{ row.outcome }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="检索模式" prop="mode" width="110" />
        <el-table-column label="命中数" prop="hitCount" width="90" align="right" />
        <el-table-column label="耗时" width="100" align="right">
          <template #default="{ row }">
            {{ row.latencyMs }} ms
          </template>
        </el-table-column>
        <el-table-column label="Trace ID" min-width="170">
          <template #default="{ row }">
            <code v-if="row.traceId">{{ row.traceId }}</code>
            <span v-else class="caption">—</span>
          </template>
        </el-table-column>
        <el-table-column label="时间" width="170">
          <template #default="{ row }">
            {{ new Date(row.createdAt).toLocaleString() }}
          </template>
        </el-table-column>
      </el-table>

      <div class="pagination-row mt-16">
        <el-pagination
          v-model:current-page="page"
          :page-size="size"
          :total="totalLogs"
          layout="prev, pager, next, total"
          @current-change="handlePageChange"
        />
      </div>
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
.stat-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 16px;
}
.stat-card {
  display: flex;
  flex-direction: column;
}
.num {
  margin: 8px 0;
  font-size: 24px;
  font-weight: 700;
  color: var(--el-text-color-primary);
}
.trend {
  font-size: 12px;
  color: #909399;
}
.filter-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
}
.grid-2 {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
}
.notice-body {
  font-size: 13px;
  line-height: 1.8;
  color: #606266;
}
.notice-body ul {
  margin: 8px 0 0;
  padding-left: 1.2em;
}
.pagination-row {
  display: flex;
  justify-content: flex-end;
}
@media (max-width: 900px) {
  .stat-grid {
    grid-template-columns: 1fr 1fr;
  }
  .grid-2 {
    grid-template-columns: 1fr;
  }
}
</style>
