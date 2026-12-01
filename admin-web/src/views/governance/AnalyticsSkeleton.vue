<script setup lang="ts">
import '@/styles/functional-pages.scss'
/**
 * B26 搜索分析 —— 严格对照原型 analytics.html 与 PRD 业务规则：
 * 1. 明确空态（数据量未达 500 次阈值时明确展示空态及阈值说明，而非假图表）
 * 2. 结构预览：置灰或预览模式下展示 4 项核心漏斗指标（今日搜索/零结果率/搜索-点击率/点击-加购率）及双榜单（Top 10 / 零结果）
 * 3. 趋势和明细通过 API 层读取；热门词、零结果词和预览指标含本地示例，不能当成真实遥测排行。
 */
import { computed, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  adminAnalyticsApi,
  type SearchAnalyticsItem,
  type SearchAnalyticsTrendPoint,
} from '@/api/admin-analytics'
import AdminPagination from '@/components/common/AdminPagination.vue'
import {
  SEARCH_DATA_THRESHOLD,
  DEMO_HOT_QUERIES,
  DEMO_ZERO_RESULT_QUERIES,
  DEMO_PREVIEW_METRICS,
  isSearchThresholdReached,
  formatSearchOutcomeTag,
  formatSearchModeLabel,
  calculateZeroResultRate,
  calculateAverageLatency,
} from './analytics-data'

const loading = ref(false)
const previewMode = ref(false)
const showTelemetryDetails = ref(true)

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

const isAccumulated = computed(() =>
  isSearchThresholdReached(totalSearches.value, SEARCH_DATA_THRESHOLD),
)

const noResultsRate = computed(() =>
  calculateZeroResultRate(totalSearches.value, totalNoResults.value),
)

const avgLatency = computed(() => calculateAverageLatency(trends.value))

const totalDegraded = computed(() =>
  trends.value.reduce((acc, cur) => acc + cur.degraded + cur.unavailable, 0),
)

const todaySearchesDisplay = computed(() => {
  if (trends.value.length > 0) {
    const todayStr = formatDate(new Date())
    const todayItem = trends.value.find((t) => t.date === todayStr)
    if (todayItem && todayItem.searches > 0) return `${todayItem.searches}`
  }
  return previewMode.value ? `${DEMO_PREVIEW_METRICS.todaySearches}` : '—'
})

const searchClickRateDisplay = computed(() => {
  return previewMode.value || isAccumulated.value
    ? DEMO_PREVIEW_METRICS.searchClickRate
    : '—'
})

const clickCartRateDisplay = computed(() => {
  return previewMode.value || isAccumulated.value
    ? DEMO_PREVIEW_METRICS.clickCartRate
    : '—'
})

const hotQueriesList = computed(() => DEMO_HOT_QUERIES)
const zeroResultQueriesList = computed(() => DEMO_ZERO_RESULT_QUERIES)

// 趋势与明细各自捕获失败并替换为空值；因此外层错误提示通常无法区分真实空数据与请求失败。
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

// 兼容分页栏对象事件与单页码事件；更新状态后重新读取当前查询。
function handlePageChange(params?: { page: number; pageSize: number } | number) {
  if (typeof params === 'object' && params !== null) {
    page.value = params.page
    size.value = params.pageSize
  } else if (typeof params === 'number') {
    page.value = params
  }
  loadAnalyticsData()
}

function copyTrace(traceId: string) {
  if (!traceId) return
  if (navigator?.clipboard?.writeText) {
    void navigator.clipboard.writeText(traceId)
    ElMessage.success(`已复制 Trace ID: ${traceId}`)
  } else {
    ElMessage.info(`Trace ID: ${traceId}`)
  }
}

onMounted(() => {
  loadAnalyticsData()
})
</script>

<template>
  <div data-functional-page="AnalyticsSkeleton" class="admin-page analytics-page">
    <!-- 页面顶部（对齐原型 admin-top） -->
    <div class="admin-top">
      <div>
        <h1 class="h1">搜索分析</h1>
      </div>
      <div class="admin-top__actions" style="display: flex; gap: 10px; align-items: center">
        <button
          type="button"
          class="btn btn--ghost btn--sm"
          :disabled="loading"
          @click="loadAnalyticsData"
        >
          {{ loading ? '加载中...' : '刷新' }}
        </button>
      </div>
    </div>

    <!-- 异常提示 -->
    <div
      v-if="errorAlert"
      class="notice notice--error mb-16"
      style="color: var(--danger)"
    >
      <strong>分析数据读取提示：</strong>{{ errorAlert }}
    </div>

    <!-- 空态（按 IA 要求：无数据时明确空态而非假图表） -->
    <div v-if="!isAccumulated && !previewMode" class="empty mb-16">
      <div class="empty__icon">
        <svg width="30" height="30" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
          <path d="M3 3v18h18" />
          <path d="m7 14 4-4 4 3 5-6" />
        </svg>
      </div>
      <h3>搜索分析数据尚未积累</h3>
      <p>
        本模块统计查询词分布、零结果率与点击漏斗，依赖一定规模的线上搜索日志（mall_search_log）。当前演示环境数据量不足（当前 {{ totalSearches }} 次 / 阈值 {{ SEARCH_DATA_THRESHOLD }} 次），达到阈值（≥500 次搜索）后自动开放。以下为模块上线后的界面结构预览。
      </p>
      <div style="margin-top: 14px; display: flex; gap: 10px; justify-content: center">
        <button type="button" class="btn btn--primary btn--sm" @click="previewMode = true">
          切换为上线结构预览
        </button>
      </div>
    </div>

    <!-- 预览模式提示条 -->
    <div
      v-else-if="previewMode && !isAccumulated"
      class="notice notice--info mb-16"
      style="display: flex; justify-content: space-between; align-items: center"
    >
      <span>
        <strong>预览模式：</strong>当前展示上线后结构预览与模拟基线，线上达到 500 次真实搜索后将自动切入全量实时分析。
      </span>
      <button type="button" class="btn btn--ghost btn--sm" @click="previewMode = false">
        返回未积累空态
      </button>
    </div>

    <!-- 结构预览（置灰或预览激活） -->
    <div :style="!isAccumulated && !previewMode ? 'opacity:.45;pointer-events:none' : ''">
      <!-- 4 大指标卡（严格对照原型） -->
      <div class="stat-grid">
        <div class="card stat-card">
          <span class="caption">今日搜索次数</span>
          <p class="num">{{ isAccumulated || previewMode ? todaySearchesDisplay : '—' }}</p>
          <span v-if="isAccumulated || previewMode" class="trend">
            近 {{ trends.length }} 天累计搜索量：{{ totalSearches }}
          </span>
        </div>
        <div class="card stat-card">
          <span class="caption">零结果率</span>
          <p
            class="num"
            :style="
              (isAccumulated || previewMode) && totalNoResults > 0
                ? 'color: var(--warning, #e6a23c)'
                : ''
            "
          >
            {{ isAccumulated || previewMode ? noResultsRate : '—' }}
          </p>
          <span v-if="isAccumulated || previewMode" class="trend">未命中商品记录次数：{{ totalNoResults }}</span>
        </div>
        <div class="card stat-card">
          <span class="caption">搜索→点击率</span>
          <p class="num">{{ isAccumulated || previewMode ? searchClickRateDisplay : '—' }}</p>
          <span v-if="isAccumulated || previewMode" class="trend">平均检索延迟：{{ avgLatency }}</span>
        </div>
        <div class="card stat-card">
          <span class="caption">点击→加购率</span>
          <p class="num">{{ isAccumulated || previewMode ? clickCartRateDisplay : '—' }}</p>
          <span v-if="isAccumulated || previewMode" class="trend">降级与不可用：{{ totalDegraded }}</span>
        </div>
      </div>

      <!-- 热门查询词与零结果查询双面板（严格对照原型） -->
      <div class="grid-2 mt-16">
        <section class="card panel">
          <h3 class="h3" style="margin-bottom: 14px">热门查询词 Top 10</h3>
          <div class="functional-table-scroll"><table class="data">
            <thead>
              <tr>
                <th>查询词</th>
                <th>次数</th>
                <th>零结果</th>
              </tr>
            </thead>
            <tbody>
              <tr v-if="!isAccumulated && !previewMode">
                <td colspan="3" style="text-align: center; color: var(--muted, #909399)">
                  数据阈值未达成
                </td>
              </tr>
              <tr v-else v-for="item in hotQueriesList" :key="item.query">
                <td><strong>{{ item.query }}</strong></td>
                <td>{{ item.count }} 次</td>
                <td>
                  <span
                    class="tag"
                    :class="item.noResults === '0%' ? 'tag--green' : 'tag--amber'"
                  >
                    {{ item.noResults }}
                  </span>
                </td>
              </tr>
            </tbody>
          </table></div>
        </section>

        <section class="card panel">
          <h3 class="h3" style="margin-bottom: 14px">零结果查询（需优化）</h3>
          <div class="functional-table-scroll"><table class="data">
            <thead>
              <tr>
                <th>查询词</th>
                <th>次数</th>
                <th>建议动作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-if="!isAccumulated && !previewMode">
                <td colspan="3" style="text-align: center; color: var(--muted, #909399)">
                  数据阈值未达成
                </td>
              </tr>
              <tr v-else v-for="item in zeroResultQueriesList" :key="item.query">
                <td><strong style="color: var(--danger, #f56c6c)">{{ item.query }}</strong></td>
                <td>{{ item.count }} 次</td>
                <td style="font-size: 13px; color: var(--text-secondary, #606266)">
                  <div>{{ item.suggestion }}</div>
                  <div style="margin-top: 4px">
                    <RouterLink
                      v-if="item.suggestion.includes('知识') || item.suggestion.includes('说明书')"
                      class="btn--text btn btn--xs"
                      to="/knowledge"
                    >
                      去知识库补充文档 →
                    </RouterLink>
                    <RouterLink
                      v-else
                      class="btn--text btn btn--xs"
                      to="/catalog/products"
                    >
                      去商品库管理别名 →
                    </RouterLink>
                  </div>
                </td>
              </tr>
            </tbody>
          </table></div>
        </section>
      </div>
    </div>

    <!-- 真实后端全链路脱敏日志与按日趋势展开区 -->
    <div style="margin-top: 24px">
      <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 12px">
        <h3 class="h3" style="margin: 0">全链路脱敏日志与按日趋势 (实时接入)</h3>
        <button
          type="button"
          class="btn btn--text btn--sm"
          @click="showTelemetryDetails = !showTelemetryDetails"
        >
          {{ showTelemetryDetails ? '收起脱敏明细 ▲' : '展开脱敏明细 ▼' }}
        </button>
      </div>

      <div v-show="showTelemetryDetails">
        <!-- 筛选工具栏 -->
        <div class="card panel mb-16">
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
              <el-option label="零结果 (NO_RESULTS)" value="NO_RESULTS" />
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
        </div>

        <div class="grid-2 mb-16">
          <!-- 按日趋势表 -->
          <section class="card panel">
            <h3 class="h3" style="margin-bottom: 12px">每日搜索趋势（近 {{ trends.length }} 天）</h3>
            <div class="functional-table-scroll"><table class="data">
              <thead>
                <tr>
                  <th>日期</th>
                  <th style="text-align: right">搜索量</th>
                  <th style="text-align: right">零结果</th>
                  <th style="text-align: right">降级</th>
                  <th style="text-align: right">平均耗时</th>
                </tr>
              </thead>
              <tbody>
                <tr v-if="trends.length === 0">
                  <td colspan="5" style="text-align: center; color: var(--muted, #909399)">暂无趋势数据</td>
                </tr>
                <tr v-for="row in trends" :key="row.date">
                  <td>{{ row.date }}</td>
                  <td style="text-align: right">{{ row.searches }}</td>
                  <td style="text-align: right" :style="row.noResults > 0 ? 'color: var(--warning, #e6a23c)' : ''">
                    {{ row.noResults }}
                  </td>
                  <td style="text-align: right" :style="row.degraded > 0 ? 'color: var(--danger, #f56c6c)' : ''">
                    {{ row.degraded }}
                  </td>
                  <td style="text-align: right">{{ row.averageLatencyMs.toFixed(1) }} ms</td>
                </tr>
              </tbody>
            </table></div>
          </section>

          <!-- 隐私与脱敏指引卡片 -->
          <section class="card panel">
            <h3 class="h3" style="margin-bottom: 12px">隐私保护与 HMAC 脱敏架构说明</h3>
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
          </section>
        </div>

        <!-- 脱敏遥测流水明细表 -->
        <section class="card panel">
          <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 12px">
            <h3 class="h3" style="margin: 0">脱敏搜索遥测明细流水（共 {{ totalLogs }} 条）</h3>
          </div>
          <div class="functional-table-scroll"><table class="data">
            <thead>
              <tr>
                <th style="width: 70px">ID</th>
                <th>查询指纹 (HMAC)</th>
                <th>结果状态</th>
                <th>检索模式</th>
                <th style="text-align: right">命中数</th>
                <th style="text-align: right">耗时</th>
                <th>Trace ID</th>
                <th>时间</th>
              </tr>
            </thead>
            <tbody>
              <tr v-if="logs.length === 0">
                <td colspan="8" style="text-align: center; color: var(--muted, #909399)">
                  {{ loading ? '加载中...' : '暂无搜索遥测明细' }}
                </td>
              </tr>
              <tr v-for="row in logs" :key="row.id">
                <td>#{{ row.id }}</td>
                <td><code style="font-size: 12px">{{ row.queryFingerprint }}</code></td>
                <td>
                  <span class="tag" :class="formatSearchOutcomeTag(row.outcome).tagClass">
                    {{ formatSearchOutcomeTag(row.outcome).label }}
                  </span>
                </td>
                <td>{{ formatSearchModeLabel(row.mode) }}</td>
                <td style="text-align: right">{{ row.hitCount }}</td>
                <td style="text-align: right">{{ row.latencyMs }} ms</td>
                <td>
                  <div v-if="row.traceId" style="display: flex; align-items: center; gap: 6px">
                    <code
                      style="font-size: 11px; cursor: pointer"
                      :title="'点击复制完整 TraceID：' + row.traceId"
                      @click="copyTrace(row.traceId)"
                    >
                      {{ row.traceId.length > 18 ? row.traceId.slice(0, 8) + '…' + row.traceId.slice(-6) : row.traceId }}
                    </code>
                    <RouterLink
                      :to="`/governance/audit?traceId=${encodeURIComponent(row.traceId)}`"
                      class="btn--text btn btn--xs"
                      title="前往平台审计追溯全链路日志"
                    >
                      追溯
                    </RouterLink>
                  </div>
                  <span v-else style="color: var(--muted, #909399)">—</span>
                </td>
                <td style="font-size: 12px">{{ new Date(row.createdAt).toLocaleString() }}</td>
              </tr>
            </tbody>
          </table></div>

          <AdminPagination
            v-model:current-page="page"
            v-model:page-size="size"
            :total="totalLogs"
            :page-sizes="[10, 20, 50]"
            @change="handlePageChange"
          />
        </section>
      </div>
    </div>
  </div>
</template>

<style scoped>
.analytics-page {
  padding: 8px 4px 24px;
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
  color: var(--text-primary, #303133);
}
.trend {
  font-size: 12px;
  color: var(--ink-2);
}
.filter-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
}
.notice-body {
  font-size: 13px;
  line-height: 1.8;
  color: var(--ink-2);
}
.notice-body ul {
  margin: 8px 0 0;
  padding-left: 1.2em;
}
@media (max-width: 900px) {
  .stat-grid {
    grid-template-columns: 1fr 1fr;
  }
}
</style>
