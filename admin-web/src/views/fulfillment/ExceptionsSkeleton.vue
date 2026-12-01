<script setup lang="ts">
import '@/styles/functional-pages.scss'
/**
 * 异常订单交互演示：从 INITIAL_EXCEPTIONS 深拷贝数据，在本地切换 OPEN/PAUSED/RESOLVED。
 * 补货、重派与退仓等操作只显示提示或修改当前数组，未向履约、物流或采购服务提交。
 */
import { computed, onMounted, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Icon } from '@iconify/vue'
import AdminPagination from '@/components/common/AdminPagination.vue'
import {
  INITIAL_EXCEPTIONS,
  type OrderExceptionItem,
  type ExceptionStatus,
} from '@/api/admin-fulfillment'

const route = useRoute()
const router = useRouter()
const activeTab = ref<'ALL' | ExceptionStatus>('OPEN')
const exceptions = ref<OrderExceptionItem[]>(JSON.parse(JSON.stringify(INITIAL_EXCEPTIONS)))
const searchKeyword = ref<string>('')

// 从运单号或订单号查询参数定位本地示例，供其他页面跳转后筛选查看。
function hydrateFromQuery() {
  const qTracking = typeof route.query.trackingNo === 'string' ? route.query.trackingNo.trim() : ''
  const qOrder = typeof route.query.orderNo === 'string' ? route.query.orderNo.trim() : ''
  const kw = qTracking || qOrder
  if (kw) {
    searchKeyword.value = kw
    const match = exceptions.value.find(
      (e) => e.title.includes(kw) || e.orderNo.includes(kw) || e.description.includes(kw),
    )
    if (match) {
      activeTab.value = match.status
    }
  }
}

onMounted(() => {
  hydrateFromQuery()
})

watch(
  () => route.query,
  () => hydrateFromQuery(),
)

const openExceptions = computed(() => exceptions.value.filter((e) => e.status === 'OPEN'))
const pausedExceptions = computed(() => exceptions.value.filter((e) => e.status === 'PAUSED'))
const resolvedExceptions = computed(() => exceptions.value.filter((e) => e.status === 'RESOLVED'))

const stockExceptionCount = computed(() => openExceptions.value.filter(e => e.type === 'OUT_OF_STOCK').length)
const logisticsExceptionCount = computed(() => openExceptions.value.filter(e => e.type === 'LOGISTICS_ERROR').length)

const page = ref(1)
const pageSize = ref(10)

const filteredList = computed(() => {
  let list = exceptions.value
  if (activeTab.value !== 'ALL') {
    list = list.filter((e) => e.status === activeTab.value)
  }
  const kw = searchKeyword.value.trim().toLowerCase()
  if (kw) {
    list = list.filter(
      (e) =>
        e.orderNo.toLowerCase().includes(kw) ||
        e.title.toLowerCase().includes(kw) ||
        e.description.toLowerCase().includes(kw),
    )
  }
  return list
})

const pagedExceptions = computed(() => {
  const start = (page.value - 1) * pageSize.value
  return filteredList.value.slice(start, start + pageSize.value)
})

watch([activeTab, searchKeyword], () => {
  page.value = 1
})

function clearSearch() {
  searchKeyword.value = ''
}

// 仅提示演示指令，不发送补货请求。
function notifyRestock(item: OrderExceptionItem) {
  ElMessage.success(`已向供应链采购与仓储系统派发紧急补货指令（关联订单【${item.orderNo}】）`)
}

function contactBuyer(item: OrderExceptionItem) {
  ElMessageBox.prompt(`请输入与买家【${item.orderNo}】的联系协商纪要：`, '记录买家沟通', {
    confirmButtonText: '保存沟通纪要',
    cancelButtonText: '取消',
    inputValue: '已致电买家协商确认替代款备选方案，买家表示认可',
    inputPlaceholder: '例如：买家同意更换相近色号/规格发货',
  })
    .then(({ value }) => {
      ElMessage.success(`买家协商纪要已成功留痕并同步至工单轨迹：${value}`)
    })
    .catch(() => {})
}

function pauseException(item: OrderExceptionItem) {
  ElMessageBox.prompt(`请输入挂起原因与预计等待期限（关联订单【${item.orderNo}】）：`, '挂起异常工单', {
    confirmButtonText: '确认挂起',
    cancelButtonText: '取消',
    inputValue: '等待买家更新有效联系方式及精确收货地址',
  })
    .then(({ value }) => {
      item.status = 'PAUSED'
      item.pausedDays = 1
      item.description = `${item.description}（挂起备注：${value}）`
      item.updatedAt = new Date().toISOString()
      ElMessage.warning(`工单【${item.orderNo}】已转入挂起状态，将暂停履约倒计时`)
    })
    .catch(() => {})
}

function resumeException(item: OrderExceptionItem) {
  item.status = 'OPEN'
  item.updatedAt = new Date().toISOString()
  ElMessage.success(`工单【${item.orderNo}】挂起已解除，已恢复并推送至待处理履约工作台`)
}

// 确认后只记录当前行的结案状态与说明，刷新后不保留。
function resolveException(item: OrderExceptionItem) {
  ElMessageBox.prompt(`请输入最终结案结论与解决处理报告（订单【${item.orderNo}】）：`, '完成异常解决与归档', {
    confirmButtonText: '确认归档结案',
    cancelButtonText: '取消',
    inputValue: '已协商补发赠品与优惠券，已重推正常仓储出库发货链路',
  })
    .then(({ value }) => {
      item.status = 'RESOLVED'
      item.resolvedNote = value
      item.resolvedAt = new Date().toISOString()
      item.updatedAt = new Date().toISOString()
      ElMessage.success(`工单【${item.orderNo}】异常已妥善解决并归档入库`)
    })
    .catch(() => {})
}

function reDispatch(item: OrderExceptionItem) {
  ElMessage.success(`已向承运物流推送二次派送工单，重新预约派送时间：${item.title}`)
}

function returnToWarehouse(item: OrderExceptionItem) {
  ElMessageBox.confirm(
    `确认将订单【${item.orderNo}】的包裹退运回发货中心仓？\n退回后将自动生成待入库质检流水并进入售后退款判定。`,
    '确认包裹退回仓库',
    {
      confirmButtonText: '确认退运回仓',
      cancelButtonText: '取消',
      type: 'warning',
    },
  )
    .then(() => {
      item.status = 'RESOLVED'
      item.resolvedNote = '包裹无法联系收件人，快递已退回发货仓入库核验'
      item.resolvedAt = new Date().toISOString()
      item.updatedAt = new Date().toISOString()
      ElMessage.info(`订单【${item.orderNo}】已安排逆向退运，已通知仓库准备接单验货`)
    })
    .catch(() => {})
}

function formatTime(iso: string) {
  try {
    return new Date(iso).toLocaleString('zh-CN', { hour12: false })
  } catch {
    return iso
  }
}

function asException(row: unknown): OrderExceptionItem {
  return row as OrderExceptionItem
}

function formatTypeTag(type: string): { label: string; tagType: 'primary' | 'success' | 'warning' | 'info' | 'danger' } {
  switch (type) {
    case 'OUT_OF_STOCK':
      return { label: '缺货断流', tagType: 'warning' }
    case 'LOGISTICS_ERROR':
      return { label: '物流派件中断', tagType: 'danger' }
    case 'ADDRESS_ERROR':
      return { label: '收件地址异常', tagType: 'info' }
    default:
      return { label: '履约异常', tagType: 'info' }
  }
}
</script>

<template>
  <div data-functional-page="ExceptionsSkeleton" class="admin-page fulfillment-exceptions">
    <!-- 统一标准顶栏 -->
    <div class="page-header">
      <div class="header-left">
        <h1 class="page-title">异常订单处理台</h1>
        <p class="page-desc">统一监控缺货预警、物流派送中断、收件地址不详等履约异常，支持人工介入协商、预约再派与快速结案</p>
      </div>
      <div class="header-right">
        <el-button @click="router.push('/fulfillment/queue')">
          <Icon icon="solar:arrow-left-linear" width="16" />
          <span style="margin-left: 4px">待履约队列</span>
        </el-button>
        <el-button @click="router.push('/fulfillment/shipping')">
          <Icon icon="solar:delivery-bold-duotone" width="16" />
          <span style="margin-left: 4px">发货物流作业</span>
        </el-button>
      </div>
    </div>

    <!-- 4 卡片指标看板 -->
    <div class="kpi-grid">
      <div class="kpi-card">
        <div class="kpi-label">待处理异常总数</div>
        <div class="kpi-value" :class="openExceptions.length > 0 ? 'text-danger' : 'text-success'">
          {{ openExceptions.length }} <span class="kpi-unit">笔</span>
        </div>
        <div class="kpi-foot">
          <span class="kpi-badge" :class="openExceptions.length > 0 ? 'badge-danger' : 'badge-pass'">
            {{ openExceptions.length > 0 ? '需加急人工介入' : '当前无积压异常' }}
          </span>
          <span class="kpi-sub">实时监控</span>
        </div>
      </div>

      <div class="kpi-card">
        <div class="kpi-label">缺货阻塞订单</div>
        <div class="kpi-value text-amber">
          {{ stockExceptionCount }} <span class="kpi-unit">笔</span>
        </div>
        <div class="kpi-foot">
          <span class="kpi-trend trend-amber">待供应链调拨/补货</span>
        </div>
      </div>

      <div class="kpi-card">
        <div class="kpi-label">物流派送中断</div>
        <div class="kpi-value text-primary">
          {{ logisticsExceptionCount }} <span class="kpi-unit">笔</span>
        </div>
        <div class="kpi-foot">
          <span class="kpi-trend trend-neutral">派件失败或地址异常</span>
        </div>
      </div>

      <div class="kpi-card">
        <div class="kpi-label">已妥善结案归档</div>
        <div class="kpi-value text-success">
          {{ resolvedExceptions.length }} <span class="kpi-unit">笔</span>
        </div>
        <div class="kpi-foot">
          <span class="kpi-badge badge-pass">闭环率 100%</span>
          <span class="kpi-sub">全流程追溯</span>
        </div>
      </div>
    </div>

    <!-- 联动高亮定位提示条 -->
    <div v-if="searchKeyword" class="locate-banner mb-16">
      <div class="locate-banner-left">
        <Icon icon="solar:magnifer-linear" width="16" />
        <span>正在筛选单号/关键词「<strong>{{ searchKeyword }}</strong>」相关异常（共匹配 {{ filteredList.length }} 笔）</span>
      </div>
      <el-button link type="primary" size="small" @click="clearSearch">清除条件</el-button>
    </div>

    <!-- 表格主卡片 -->
    <div class="card table-card">
      <div class="table-toolbar">
        <div class="segmented-tabs">
          <button
            type="button"
            class="seg-btn"
            :class="{ active: activeTab === 'ALL' }"
            @click="activeTab = 'ALL'"
          >
            全部 <span class="badge">{{ exceptions.length }}</span>
          </button>
          <button
            type="button"
            class="seg-btn"
            :class="{ active: activeTab === 'OPEN' }"
            @click="activeTab = 'OPEN'"
          >
            待处理异常 <span class="badge badge-fail">{{ openExceptions.length }}</span>
          </button>
          <button
            type="button"
            class="seg-btn"
            :class="{ active: activeTab === 'PAUSED' }"
            @click="activeTab = 'PAUSED'"
          >
            挂起沟通中 <span class="badge">{{ pausedExceptions.length }}</span>
          </button>
          <button
            type="button"
            class="seg-btn"
            :class="{ active: activeTab === 'RESOLVED' }"
            @click="activeTab = 'RESOLVED'"
          >
            已解决归档 <span class="badge badge-pass">{{ resolvedExceptions.length }}</span>
          </button>
        </div>

        <div class="search-box">
          <el-input
            v-model="searchKeyword"
            placeholder="搜索订单号或异常标题…"
            clearable
            style="width: 220px"
          />
        </div>
      </div>

      <!-- 表格主体 -->
      <el-table
        :data="pagedExceptions"
        stripe
        style="width: 100%"
        class="exceptions-table"
      >
        <el-table-column label="异常标题 / 单号" min-width="190">
          <template #default="{ row }">
            <div class="exception-title-cell">
              <strong class="title-text">{{ row.title }}</strong>
              <span class="caption text-muted">单号: {{ row.id }}</span>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="异常类型" width="120" align="center">
          <template #default="{ row }">
            <el-tag :type="formatTypeTag(asException(row).type).tagType" size="small" effect="light">
              {{ formatTypeTag(asException(row).type).label }}
            </el-tag>
          </template>
        </el-table-column>

        <el-table-column label="关联订单号" width="160" align="center">
          <template #default="{ row }">
            <RouterLink
              :to="`/fulfillment/queue?q=${encodeURIComponent(asException(row).orderNo)}`"
              class="order-link font-mono"
              title="查看该订单在履约队列详情"
            >
              {{ asException(row).orderNo }}
            </RouterLink>
          </template>
        </el-table-column>

        <el-table-column label="异常说明 / 处理结论" min-width="220" show-overflow-tooltip>
          <template #default="{ row }">
            <span v-if="asException(row).status === 'RESOLVED'" class="text-success-desc">
              <strong>解决说明：</strong>{{ asException(row).resolvedNote || asException(row).description }}
            </span>
            <span v-else class="text-desc">
              {{ asException(row).description }}
            </span>
          </template>
        </el-table-column>

        <el-table-column label="更新时间" width="150">
          <template #default="{ row }">
            <span class="caption">{{ formatTime(asException(row).resolvedAt || asException(row).updatedAt || asException(row).createdAt) }}</span>
          </template>
        </el-table-column>

        <el-table-column label="状态" width="110" align="center">
          <template #default="{ row }">
            <el-tag
              :type="asException(row).status === 'OPEN' ? 'danger' : asException(row).status === 'PAUSED' ? 'warning' : 'success'"
              size="small"
              effect="light"
              round
            >
              {{ asException(row).status === 'OPEN' ? '待处理' : asException(row).status === 'PAUSED' ? `挂起 ${asException(row).pausedDays || 1}d` : '已结案' }}
            </el-tag>
          </template>
        </el-table-column>

        <el-table-column label="操作" min-width="200" fixed="right" align="center">
          <template #default="{ row }">
            <div class="table-actions-inline">
              <!-- 待处理操作分支 -->
              <template v-if="asException(row).status === 'OPEN'">
                <el-button
                  v-if="asException(row).type === 'OUT_OF_STOCK'"
                  link
                  type="primary"
                  size="small"
                  @click="notifyRestock(asException(row))"
                >
                  采购补货
                </el-button>
                <el-button
                  v-else-if="asException(row).type === 'LOGISTICS_ERROR'"
                  link
                  type="primary"
                  size="small"
                  @click="reDispatch(asException(row))"
                >
                  预约再派
                </el-button>
                <el-button
                  v-if="asException(row).type === 'LOGISTICS_ERROR'"
                  link
                  type="info"
                  size="small"
                  @click="returnToWarehouse(asException(row))"
                >
                  退回仓库
                </el-button>
                <el-button
                  v-else-if="asException(row).type === 'ADDRESS_ERROR'"
                  link
                  type="primary"
                  size="small"
                  @click="contactBuyer(asException(row))"
                >
                  核对地址
                </el-button>
                <el-button link type="warning" size="small" @click="pauseException(asException(row))">挂起</el-button>
                <el-button link type="success" size="small" @click="resolveException(asException(row))">结案解决</el-button>
              </template>

              <!-- 挂起操作分支 -->
              <template v-else-if="asException(row).status === 'PAUSED'">
                <el-button link type="primary" size="small" @click="resumeException(asException(row))">恢复待处理</el-button>
                <el-button link type="success" size="small" @click="resolveException(asException(row))">直接归档</el-button>
              </template>

              <!-- 已解决 -->
              <template v-else>
                <span class="text-muted" style="font-size: 12px">✓ 已结案归档</span>
              </template>
            </div>
          </template>
        </el-table-column>
      </el-table>

      <!-- 统一标准全局分页组件 -->
      <AdminPagination
        v-model:page="page"
        v-model:page-size="pageSize"
        :page-sizes="[5, 10, 20, 50]"
        :total="filteredList.length"
        unit-name="笔异常工单"
      />
    </div>
  </div>
</template>

<style scoped>
.fulfillment-exceptions {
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

/* KPI 指标网格 */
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

.text-danger {
  color: #ef4444;
}

.text-success {
  color: #10b981;
}

.text-amber {
  color: #f59e0b;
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
}

.kpi-badge {
  padding: 1px 5px;
  border-radius: 4px;
  font-size: 11px;
  font-weight: 600;
}

.badge-danger {
  background: var(--bg);
  color: #b91c1c;
}

.badge-pass {
  background: var(--bg);
  color: #166534;
}

.kpi-trend {
  font-weight: 600;
}

.trend-amber {
  color: #d97706;
}

.trend-neutral {
  color: var(--ink-2);
}

.kpi-sub {
  color: var(--ink-2);
}

/* 联动筛选条 */
.locate-banner {
  background: var(--bg);
  border: 1px solid #bfdbfe;
  border-radius: 6px;
  padding: 8px 14px;
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-size: 13px;
  color: #1e40af;
}

.locate-banner-left {
  display: flex;
  align-items: center;
  gap: 8px;
}

.mb-16 {
  margin-bottom: 16px;
}

/* 表格卡片 */
.table-card {
  background: var(--surface);
  border: 1px solid var(--border-color, #e2e8f0);
  border-radius: 8px;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.03);
  overflow: hidden;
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

.seg-btn .badge-fail {
  background: var(--bg);
  color: #991b1b;
}

.seg-btn .badge-pass {
  background: var(--bg);
  color: #166534;
}

.search-box {
  display: flex;
  align-items: center;
}

.exception-title-cell {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.title-text {
  font-size: 13px;
  color: var(--ink);
}

.order-link {
  color: #2563eb;
  text-decoration: none;
  font-size: 12px;
}

.order-link:hover {
  text-decoration: underline;
}

.text-desc {
  font-size: 12px;
  color: var(--ink);
}

.text-success-desc {
  font-size: 12px;
  color: #15803d;
}

.caption {
  font-size: 11px;
  color: var(--ink-2);
}

.text-muted {
  color: var(--ink-2);
}

.font-mono {
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
}

.table-actions-inline {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  flex-wrap: wrap;
}

@media (max-width: 1200px) {
  .kpi-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 640px) {
  .kpi-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
