<script setup lang="ts">
/**
 * B12 异常订单 —— 高拟真交互与三态流转工作台。
 * 对照原型 exceptions.html。
 * OPEN / PAUSED / RESOLVED 三态流转，处理缺货、物流中断与地址异常。
 */
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  INITIAL_EXCEPTIONS,
  type OrderExceptionItem,
  type ExceptionStatus,
} from '@/api/admin-fulfillment'

const route = useRoute()
const activeTab = ref<ExceptionStatus>('OPEN')
const exceptions = ref<OrderExceptionItem[]>(JSON.parse(JSON.stringify(INITIAL_EXCEPTIONS)))
const highlightedKeyword = ref<string>('')

function hydrateFromQuery() {
  const qTracking = typeof route.query.trackingNo === 'string' ? route.query.trackingNo.trim() : ''
  const qOrder = typeof route.query.orderNo === 'string' ? route.query.orderNo.trim() : ''
  const kw = qTracking || qOrder
  if (kw) {
    highlightedKeyword.value = kw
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

function notifyRestock(item: OrderExceptionItem) {
  ElMessage.success(`已向供应链采购系统发送补货工单通知（订单 ${item.orderNo}）`)
}

function contactBuyer(item: OrderExceptionItem) {
  ElMessageBox.prompt(`请输入联系买家沟通记录（订单 ${item.orderNo}）：`, '联系买家', {
    confirmButtonText: '保存沟通纪要',
    cancelButtonText: '取消',
    inputValue: '已致电买家协商确认替代款方案',
  })
    .then(({ value }) => {
      ElMessage.success(`买家沟通纪要已留痕：${value}`)
    })
    .catch(() => {})
}

function pauseException(item: OrderExceptionItem) {
  ElMessageBox.prompt(`请输入挂起原因与预计等待时间（订单 ${item.orderNo}）：`, '挂起异常', {
    confirmButtonText: '确认挂起',
    cancelButtonText: '取消',
    inputValue: '等待买家更新收货地址信息',
  })
    .then(({ value }) => {
      item.status = 'PAUSED'
      item.pausedDays = 1
      item.description = `${item.description} (挂起备注: ${value})`
      item.updatedAt = new Date().toISOString()
      ElMessage.warning(`订单 ${item.orderNo} 已转入挂起状态`)
    })
    .catch(() => {})
}

function resumeException(item: OrderExceptionItem) {
  item.status = 'OPEN'
  item.updatedAt = new Date().toISOString()
  ElMessage.success(`订单 ${item.orderNo} 挂起已解除，已恢复待处理队列`)
}

function resolveException(item: OrderExceptionItem) {
  ElMessageBox.prompt(`请输入最终处理结论与解决说明（订单 ${item.orderNo}）：`, '完成解决', {
    confirmButtonText: '归档解决',
    cancelButtonText: '取消',
    inputValue: '已协商补发赠品并重推履约流程',
  })
    .then(({ value }) => {
      item.status = 'RESOLVED'
      item.resolvedNote = value
      item.resolvedAt = new Date().toISOString()
      item.updatedAt = new Date().toISOString()
      ElMessage.success(`订单 ${item.orderNo} 异常已妥善解决并归档`)
    })
    .catch(() => {})
}

function reDispatch(item: OrderExceptionItem) {
  ElMessage.success(`已联系顺丰/京东物流重新预约派送：${item.title}`)
}

function returnToWarehouse(item: OrderExceptionItem) {
  ElMessageBox.confirm(`确认将包裹退回发货仓库（订单 ${item.orderNo}）？`, '退回仓库', {
    confirmButtonText: '确认退回',
    cancelButtonText: '取消',
    type: 'warning',
  })
    .then(() => {
      item.status = 'RESOLVED'
      item.resolvedNote = '包裹无法联系收件人，已退回发货仓入库'
      item.resolvedAt = new Date().toISOString()
      item.updatedAt = new Date().toISOString()
      ElMessage.info(`订单 ${item.orderNo} 已安排退运回仓`)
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
</script>

<template>
  <div class="fulfillment-page">
    <header class="page-head">
      <div>
        <p class="micro">订单履约 · B12</p>
        <h1>异常订单</h1>
        <p class="caption">
          OPEN / PAUSED / RESOLVED 三态流转，覆盖缺货、物流中断与地址异常的高拟真闭环工作台。
        </p>
      </div>
    </header>

    <el-alert
      v-if="highlightedKeyword"
      type="warning"
      show-icon
      closable
      class="mb-16"
      :title="`正在联动定位运单/订单【${highlightedKeyword}】相关异常工单`"
      description="已为您高亮该异常单卡片，支持直接再次派送、退回仓库或联系买家协商。"
      @close="highlightedKeyword = ''"
    />

    <div class="tabs-bar">
      <el-radio-group v-model="activeTab" size="default">
        <el-radio-button value="OPEN">
          待处理 ({{ openExceptions.length }})
        </el-radio-button>
        <el-radio-button value="PAUSED">
          挂起 ({{ pausedExceptions.length }})
        </el-radio-button>
        <el-radio-button value="RESOLVED">
          已解决 ({{ resolvedExceptions.length }})
        </el-radio-button>
      </el-radio-group>
    </div>

    <!-- 待处理面板 -->
    <div v-if="activeTab === 'OPEN'" class="tab-pane">
      <div v-if="openExceptions.length === 0" class="empty-box">
        <el-empty description="当前暂无待处理异常订单" />
      </div>
      <div
        v-for="item in openExceptions"
        :key="item.id"
        class="card panel exception-card"
        :class="{
          'border-danger': item.type === 'OUT_OF_STOCK',
          'border-warning': item.type === 'LOGISTICS_ERROR',
          'border-info': item.type === 'ADDRESS_ERROR',
          'is-highlighted':
            highlightedKeyword &&
            (item.title.includes(highlightedKeyword) ||
              item.orderNo.includes(highlightedKeyword) ||
              item.description.includes(highlightedKeyword)),
        }"
      >
        <div class="card-top">
          <div>
            <strong class="card-title">{{ item.title }}</strong>
            <p class="caption mt-4">{{ item.description }}</p>
            <span class="timestamp">发生时间：{{ formatTime(item.createdAt) }}</span>
          </div>
          <div>
            <el-tag v-if="item.type === 'OUT_OF_STOCK'" type="danger" effect="plain">
              OPEN · 缺货
            </el-tag>
            <el-tag v-else-if="item.type === 'LOGISTICS_ERROR'" type="warning" effect="plain">
              OPEN · 物流
            </el-tag>
            <el-tag v-else type="info" effect="plain">
              OPEN · 地址
            </el-tag>
          </div>
        </div>

        <div class="card-actions">
          <template v-if="item.type === 'OUT_OF_STOCK'">
            <el-button type="primary" size="small" @click="notifyRestock(item)">通知补货</el-button>
            <el-button size="small" @click="contactBuyer(item)">联系买家</el-button>
            <el-button size="small" @click="pauseException(item)">挂起</el-button>
            <el-button type="success" size="small" plain @click="resolveException(item)">标记解决</el-button>
          </template>
          <template v-else-if="item.type === 'LOGISTICS_ERROR'">
            <el-button type="primary" size="small" @click="reDispatch(item)">再次派送</el-button>
            <el-button size="small" @click="returnToWarehouse(item)">退回仓库</el-button>
            <el-button size="small" @click="pauseException(item)">挂起</el-button>
            <el-button type="success" size="small" plain @click="resolveException(item)">标记解决</el-button>
          </template>
          <template v-else>
            <el-button type="primary" size="small" @click="contactBuyer(item)">联系买家</el-button>
            <el-button size="small" @click="pauseException(item)">挂起</el-button>
            <el-button type="success" size="small" plain @click="resolveException(item)">标记解决</el-button>
          </template>
        </div>
      </div>
    </div>

    <!-- 挂起面板 -->
    <div v-else-if="activeTab === 'PAUSED'" class="tab-pane">
      <div v-if="pausedExceptions.length === 0" class="empty-box">
        <el-empty description="当前暂无挂起状态的异常订单" />
      </div>
      <div
        v-for="item in pausedExceptions"
        :key="item.id"
        class="card panel exception-card border-muted"
      >
        <div class="card-top">
          <div>
            <strong class="card-title">{{ item.title }}</strong>
            <p class="caption mt-4">{{ item.description }}</p>
            <span class="timestamp">更新时间：{{ formatTime(item.updatedAt) }}</span>
          </div>
          <div>
            <el-tag type="info">PAUSED · 已挂起 {{ item.pausedDays || 1 }} 天</el-tag>
          </div>
        </div>
        <div class="card-actions">
          <el-button type="primary" size="small" @click="resumeException(item)">恢复处理</el-button>
          <el-button type="success" size="small" plain @click="resolveException(item)">归档解决</el-button>
        </div>
      </div>
    </div>

    <!-- 已解决面板 -->
    <div v-else class="tab-pane">
      <div v-if="resolvedExceptions.length === 0" class="empty-box">
        <el-empty description="暂无已归档解决记录" />
      </div>
      <div v-else class="resolved-container">
        <el-card shadow="never" class="mb-16">
          <div class="summary-line">
            <h3>累计已解决 {{ resolvedExceptions.length }} 笔异常单</h3>
            <p class="caption">已解决异常保留完整处理纪要与时间流水，可联动 B25 审计日志追溯全貌。</p>
          </div>
        </el-card>

        <el-table :data="resolvedExceptions" stripe style="width: 100%">
          <el-table-column prop="orderNo" label="订单号" width="160" />
          <el-table-column prop="title" label="异常标题" min-width="180" />
          <el-table-column prop="resolvedNote" label="解决说明与纪要" min-width="220">
            <template #default="{ row }">
              <span class="text-success">{{ row.resolvedNote || '常规协商处理完成' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="归档时间" width="180">
            <template #default="{ row }">
              {{ formatTime(row.resolvedAt || row.updatedAt) }}
            </template>
          </el-table-column>
          <el-table-column label="状态" width="100">
            <template #default>
              <el-tag type="success" size="small">RESOLVED</el-tag>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>
  </div>
</template>

<style scoped>
.fulfillment-page {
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
  color: #606266;
  font-size: 13px;
  line-height: 1.5;
}
.mt-4 {
  margin-top: 4px;
}
.mb-16 {
  margin-bottom: 16px;
}
.tabs-bar {
  margin-bottom: 16px;
}
.tab-pane {
  min-height: 240px;
}
.exception-card {
  background: #ffffff;
  border: 1px solid #e4e7ed;
  border-radius: 6px;
  padding: 16px;
  margin-bottom: 14px;
  transition: all 0.2s ease;
}
.border-danger {
  border-left: 4px solid #f56c6c !important;
}
.border-warning {
  border-left: 4px solid #e6a23c !important;
}
.border-info {
  border-left: 4px solid #909399 !important;
}
.border-muted {
  border-left: 4px solid #c0c4cc !important;
}
.is-highlighted {
  border-left-width: 6px !important;
  box-shadow: 0 0 0 2px #409eff;
  background: #fdfefe;
}
.card-top {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
}
.card-title {
  font-size: 15px;
  color: #303133;
}
.timestamp {
  display: block;
  font-size: 12px;
  color: #909399;
  margin-top: 6px;
}
.card-actions {
  display: flex;
  gap: 10px;
  margin-top: 14px;
  flex-wrap: wrap;
}
.empty-box {
  padding: 32px 0;
}
.summary-line h3 {
  margin: 0 0 4px;
  font-size: 16px;
}
.text-success {
  color: #67c23a;
}
</style>
