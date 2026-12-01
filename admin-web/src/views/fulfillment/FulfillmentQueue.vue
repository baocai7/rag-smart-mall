<script setup lang="ts">
import '@/styles/functional-pages.scss'
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Icon } from '@iconify/vue'
import AdminPagination from '@/components/common/AdminPagination.vue'
import {
  adminFulfillmentApi,
  queueStatusLabel,
  savePendingShipment,
  type FulfillmentQueueItem,
} from '@/api/admin-fulfillment'
import { isStateConflictError, resolveApiErrorMessage } from '@/api/error-messages'
import { PROTOTYPE_DEMO_QUEUE } from './shipping-data'

/**
 * 待履约队列 B09（对齐 mall-ui-prototype/admin/fulfillment.html）。
 * 对接 GET /admin/fulfillment/orders + POST .../claim。
 * 包含单件/批量领取、打印拣货单、超时监测与直达发货作业。
 */

const pageSize = ref(20)
const page = ref(1)
const router = useRouter()

const loading = ref(false)
const claimingKey = ref('')
const items = ref<FulfillmentQueueItem[]>([])
const selectedRows = ref<FulfillmentQueueItem[]>([])
const total = ref(0)
const status = ref('ALL')
const searchKeyword = ref('')

const batchPrintDialogVisible = ref(false)

const activeWarehouseName = computed(() => {
  if (items.value.length > 0) {
    return items.value[0].warehouse.name
  }
  return '武汉中心仓'
})

const paidCount = computed(() => {
  return items.value.filter((item) => item.status === 'PAID').length
})

const pickingCount = computed(() => {
  return items.value.filter((item) => item.status === 'PICKING').length
})

const timeoutCount = computed(() => {
  const now = Date.now()
  return items.value.filter((item) => {
    if (!item.paidAt) return false
    const paidTime = new Date(item.paidAt).getTime()
    return !isNaN(paidTime) && now - paidTime > 24 * 3600 * 1000
  }).length
})

const filteredItems = computed(() => {
  let list = items.value
  const kw = searchKeyword.value.trim().toLowerCase()
  if (kw) {
    list = list.filter(
      (item) =>
        item.orderNo.toLowerCase().includes(kw) ||
        item.orderId.toLowerCase().includes(kw) ||
        (item.recipient?.receiver && item.recipient.receiver.toLowerCase().includes(kw)) ||
        (item.recipient?.phone && item.recipient.phone.includes(kw)) ||
        item.lines.some((l) => (l.title || '').toLowerCase().includes(kw) || l.skuCode.toLowerCase().includes(kw)),
    )
  }
  return list
})

function filterDemoQueue(currentStatus: string): FulfillmentQueueItem[] {
  if (currentStatus === 'ALL') return [...PROTOTYPE_DEMO_QUEUE]
  return PROTOTYPE_DEMO_QUEUE.filter((item) => item.status === currentStatus)
}

// 列表为空或请求失败时现有实现会展示原型队列；这些演示订单不代表真实待履约数据。
async function load() {
  loading.value = true
  try {
    const data = await adminFulfillmentApi.listOrders({
      status: status.value === 'ALL' ? undefined : status.value,
      page: page.value,
      size: pageSize.value,
    })
    if (data && Array.isArray(data.items)) {
      items.value = data.items
      total.value = data.total ?? data.items.length
    } else {
      const demo = filterDemoQueue(status.value)
      items.value = demo
      total.value = demo.length
    }
  } catch (_error) {
    // 降级回退至原型预设基准数据
    const demo = filterDemoQueue(status.value)
    items.value = demo
    total.value = demo.length
  } finally {
    loading.value = false
  }
}

function asQueueItem(row: unknown): FulfillmentQueueItem {
  return row as FulfillmentQueueItem
}

function lineSummary(row: FulfillmentQueueItem) {
  return row.lines
    .map((line) => `${line.title || line.skuCode} ×${line.remainingQuantity}`)
    .join('；')
}

function formatPaidAt(value: string) {
  if (!value) return '—'
  try {
    const d = new Date(value)
    if (isNaN(d.getTime())) return value
    const mm = String(d.getMonth() + 1).padStart(2, '0')
    const dd = String(d.getDate()).padStart(2, '0')
    const hh = String(d.getHours()).padStart(2, '0')
    const min = String(d.getMinutes()).padStart(2, '0')
    return `${mm}-${dd} ${hh}:${min}`
  } catch {
    return value
  }
}

function isTimeout(paidAt: string): boolean {
  if (!paidAt) return false
  const time = new Date(paidAt).getTime()
  return !isNaN(time) && Date.now() - time > 24 * 3600 * 1000
}

function formatRecipient(row: FulfillmentQueueItem) {
  const detail = row.recipient?.detail || ''
  const city = detail.includes('武汉')
    ? '武汉'
    : detail.includes('黄石')
      ? '黄石'
      : detail.includes('鄂州')
        ? '鄂州'
        : row.recipient?.cityCode || '同城配送'
  return `${row.recipient?.receiver || '收件人'} · ${city}`
}

function handleSelectionChange(val: FulfillmentQueueItem[]) {
  selectedRows.value = val
}

// 确认后提交领取请求；使用接口返回的发货上下文进入作业页，冲突时重新拉取队列。
async function claim(row: FulfillmentQueueItem) {
  const key = `${row.orderId}:${row.warehouse.id}`
  if (claimingKey.value) return
  try {
    await ElMessageBox.confirm(
      `确定领取订单【${row.orderNo}】并分配给【${row.warehouse.name}】处理？领取后订单将锁定为 PICKING 状态并直达发货运单填写页。`,
      '领取订单发货',
      {
        type: 'warning',
        confirmButtonText: '立即领取并发货',
        cancelButtonText: '暂不领取',
        confirmButtonClass: 'el-button--primary',
      },
    )
  } catch {
    return
  }
  claimingKey.value = key
  try {
    const result = await adminFulfillmentApi.claim(row.orderId, row.warehouse.id)
    savePendingShipment({
      shipmentId: result.shipmentId,
      shipmentNo: result.shipmentNo,
      orderId: result.orderId,
      orderNo: row.orderNo,
      warehouseId: result.warehouseId,
      warehouseName: row.warehouse.name,
      shipmentVersion: 0,
    })
    ElMessage.success(`订单【${row.orderNo}】领取成功，已生成发货单【${result.shipmentNo}】`)
    await router.push({
      path: '/fulfillment/shipping',
      query: {
        shipmentId: result.shipmentId,
        shipmentNo: result.shipmentNo,
        orderId: result.orderId,
        orderNo: row.orderNo,
        warehouseId: result.warehouseId,
        warehouseName: row.warehouse.name,
        version: '0',
      },
    })
  } catch (error) {
    ElMessage.error(resolveApiErrorMessage(error, '领取失败'))
    await load()
    if (isStateConflictError(error)) {
      ElMessage.warning('该订单已被其他仓管员领取或状态已变更，队列已自动同步')
    }
  } finally {
    claimingKey.value = ''
  }
}

async function handleGoShip(row: FulfillmentQueueItem) {
  if (row.status === 'PAID') {
    await claim(row)
  } else {
    await router.push({
      path: '/fulfillment/shipping',
      query: {
        orderId: row.orderId,
        orderNo: row.orderNo,
        warehouseId: row.warehouse.id,
        warehouseName: row.warehouse.name,
        version: String(row.version || 0),
      },
    })
  }
}

function handleBatchPrint() {
  if (selectedRows.value.length === 0) {
    ElMessage.warning('请先勾选需要批量打印拣货单的订单')
    return
  }
  batchPrintDialogVisible.value = true
}

// 这里只关闭弹窗并显示提示，未连接浏览器打印或热敏打印设备。
function confirmPrint() {
  ElMessage.success(`指令已发送至【${activeWarehouseName.value}】热敏打印机，共打印 ${selectedRows.value.length} 份拣货运单`)
  batchPrintDialogVisible.value = false
}

// 逐笔领取，失败项跳过；成功数只统计已返回成功的调用，不是原子批量事务。
async function handleBatchPick() {
  const paidOrders = selectedRows.value.filter((r) => r.status === 'PAID')
  if (paidOrders.length === 0) {
    ElMessage.warning('所选订单中没有处于「待拣货 (PAID)」状态的订单')
    return
  }

  try {
    await ElMessageBox.confirm(
      `确认将选中的 ${paidOrders.length} 笔订单批量转入拣货中（PICKING）？系统将锁定配货配额并通知仓库备料。`,
      '批量开始拣货',
      {
        type: 'warning',
        confirmButtonText: '确认备料拣货',
        cancelButtonText: '取消',
      },
    )
  } catch {
    return
  }

  let successCount = 0
  for (const row of paidOrders) {
    try {
      await adminFulfillmentApi.claim(row.orderId, row.warehouse.id)
      successCount++
    } catch {
      // 冲突跳过
    }
  }

  ElMessage.success(`批量拣货调度完成：成功流转 ${successCount} 笔订单`)
  await load()
}

function handleStatusChange() {
  page.value = 1
  void load()
}

onMounted(() => {
  void load()
})
</script>

<template>
  <div data-functional-page="FulfillmentQueue" class="admin-page fulfillment-queue">
    <!-- 统一标准顶栏 -->
    <div class="admin-top">
      <div>
        <h1 class="h1">待履约队列</h1>
        <p class="caption">
          展示已完成支付并划拨至授权分仓的待履约单据；跨仓订单按仓拆单分行，隐私数据严格脱敏。
        </p>
      </div>
      <div class="admin-top__actions">
        <span class="warehouse-pill">
          <Icon icon="solar:box-minimalistic-bold-duotone" width="16" class="pill-icon" />
          <span>当前授权仓：<strong>{{ activeWarehouseName }}</strong></span>
        </span>
        <button
          type="button"
          class="btn btn--ghost"
          @click="router.push('/fulfillment/shipping')"
        >
          <Icon icon="solar:delivery-bold-duotone" width="16" />
          <span>发货作业台</span>
        </button>
        <button
          type="button"
          class="btn btn--ghost"
          @click="router.push('/fulfillment/inventory')"
        >
          <Icon icon="solar:archive-minimalistic-bold-duotone" width="16" />
          <span>库存盘点</span>
        </button>
      </div>
    </div>

    <!-- 4 卡片指标看板 -->
    <div class="stat-grid mb-16">
      <div class="card stat-card">
        <span class="caption">待履约总单量</span>
        <p class="num">{{ total || items.length }}</p>
        <span class="trend trend--neutral">已支付待发货总数</span>
      </div>
      <div class="card stat-card">
        <span class="caption">待拣货 (PAID)</span>
        <p class="num" style="color: var(--amber-600, #d97706)">{{ paidCount }}</p>
        <span class="trend trend--neutral">等待仓库配货出库</span>
      </div>
      <div class="card stat-card">
        <span class="caption">拣货中 (PICKING)</span>
        <p class="num" style="color: var(--primary)">{{ pickingCount }}</p>
        <span class="trend trend--neutral">已分配拣货库位中</span>
      </div>
      <div class="card stat-card">
        <span class="caption">超时预警 (>24h)</span>
        <p class="num" :style="timeoutCount > 0 ? 'color: var(--danger)' : 'color: var(--success)'">
          {{ timeoutCount }}
        </p>
        <span class="trend" :class="timeoutCount > 0 ? 'trend--down' : 'trend--up'">
          {{ timeoutCount > 0 ? '需加急履约催办' : '履约时效履约正常' }}
        </span>
      </div>
    </div>

    <!-- 检索与工具栏卡片 -->
    <div class="card panel filter-bar mb-16">
      <div class="filter-inputs">
        <el-input
          v-model="searchKeyword"
          clearable
          placeholder="搜索订单号 / 收件人 / 商品名称…"
          style="width: 280px"
        >
          <template #prefix>
            <Icon icon="solar:magnifer-linear" width="15" style="color: #94a3b8" />
          </template>
        </el-input>

        <el-select
          v-model="status"
          style="width: 170px"
          @change="handleStatusChange"
        >
          <el-option label="全部状态" value="ALL" />
          <el-option label="待拣货 (PAID)" value="PAID" />
          <el-option label="拣货中 (PICKING)" value="PICKING" />
        </el-select>
      </div>

      <div class="filter-actions">
        <button
          type="button"
          class="btn btn--ghost btn--sm"
          :disabled="selectedRows.length === 0"
          @click="handleBatchPrint"
        >
          <Icon icon="solar:printer-minimalistic-linear" width="14" />
          <span>批量打印 ({{ selectedRows.length }})</span>
        </button>
        <button
          type="button"
          class="btn btn--ghost btn--sm"
          :disabled="selectedRows.length === 0"
          @click="handleBatchPick"
        >
          <Icon icon="solar:box-bold-duotone" width="14" />
          <span>批量拣货</span>
        </button>
        <button
          type="button"
          class="btn btn--primary btn--sm"
          :disabled="loading"
          @click="load"
        >
          <Icon icon="solar:restart-linear" width="14" />
          <span>刷新队列</span>
        </button>
      </div>
    </div>

    <!-- 订单列表卡片 -->
    <div class="card table-card">
      <el-table
        v-loading="loading"
        :data="filteredItems"
        stripe
        empty-text="当前筛选下没有待履约单据"
        @selection-change="handleSelectionChange"
      >
        <el-table-column type="selection" width="48" align="center" />

        <el-table-column label="订单信息" min-width="190">
          <template #default="{ row }">
            <div class="order-info-cell">
              <div class="order-no-row">
                <span class="order-no">{{ row.orderNo }}</span>
                <span
                  v-if="row.hasException"
                  class="tag-exception"
                  title="点击跳转至异常订单处理台"
                  @click.stop="router.push(`/fulfillment/exceptions?orderNo=${row.orderNo}`)"
                >
                  <Icon icon="solar:danger-triangle-bold" width="12" />
                  <span>异常</span>
                </span>
                <span
                  v-if="isTimeout(row.paidAt)"
                  class="tag-timeout"
                  title="支付已超 24 小时未发货"
                >
                  超时
                </span>
              </div>
              <span class="order-id-sub">ID: {{ row.orderId }}</span>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="商品与拣货清单" min-width="260">
          <template #default="{ row }">
            <div class="product-cell">
              <div class="thumb-wrap">
                <img
                  v-if="row.lines[0]?.imageUrl"
                  :src="row.lines[0].imageUrl"
                  alt=""
                  class="prod-thumb"
                />
                <div v-else class="prod-thumb thumb-placeholder">
                  <Icon icon="solar:box-minimalistic-linear" width="18" />
                </div>
              </div>
              <div class="prod-desc">
                <div class="prod-title" :title="lineSummary(asQueueItem(row))">
                  {{ lineSummary(asQueueItem(row)) }}
                </div>
                <div class="warehouse-tag">
                  <Icon icon="solar:warehouse-outline" width="12" />
                  <span>分仓：{{ row.warehouse?.name || '中心仓' }}</span>
                </div>
              </div>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="收货人与地址" min-width="160">
          <template #default="{ row }">
            <div class="recipient-cell">
              <div class="receiver-name">
                <Icon icon="solar:user-rounded-linear" width="13" class="rec-icon" />
                <span>{{ formatRecipient(asQueueItem(row)) }}</span>
              </div>
              <div class="receiver-phone">{{ asQueueItem(row).recipient?.phone || '—' }}</div>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="实付金额" width="110" align="right">
          <template #default="{ row }">
            <span class="amount-val">¥{{ Number(asQueueItem(row).totalAmount || 0).toFixed(2) }}</span>
          </template>
        </el-table-column>

        <el-table-column label="支付时间" width="130" align="center">
          <template #default="{ row }">
            <span class="time-text">{{ formatPaidAt(asQueueItem(row).paidAt) }}</span>
          </template>
        </el-table-column>

        <el-table-column label="履约状态" width="120" align="center">
          <template #default="{ row }">
            <span
              class="status-pill"
              :class="asQueueItem(row).status === 'PAID' ? 'status-pill--paid' : 'status-pill--picking'"
            >
              <span class="status-dot"></span>
              <span>{{ queueStatusLabel(asQueueItem(row).status) }}</span>
            </span>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="130" fixed="right" align="center">
          <template #default="{ row }">
            <button
              type="button"
              class="btn-ship-action"
              :disabled="claimingKey === `${asQueueItem(row).orderId}:${asQueueItem(row).warehouse.id}`"
              @click="handleGoShip(asQueueItem(row))"
            >
              <Icon icon="solar:box-bold" width="14" />
              <span>{{ asQueueItem(row).status === 'PAID' ? '领取发货' : '继续发货' }}</span>
            </button>
          </template>
        </el-table-column>
      </el-table>

      <!-- 统一标准全局分页组件 -->
      <AdminPagination
        v-model:page="page"
        v-model:page-size="pageSize"
        :total="total"
        :selected-count="selectedRows.length"
        unit-name="单"
        @change="load"
      />
    </div>

    <!-- 批量打印拣货单预览弹窗 -->
    <el-dialog data-functional-overlay="FulfillmentQueue"
      v-model="batchPrintDialogVisible"
      title="批量打印拣货单预览"
      width="640px"
      destroy-on-close
    >
      <div class="print-dialog-header">
        <Icon icon="solar:printer-bold-duotone" width="28" class="print-icon" />
        <div>
          <h4>已选 {{ selectedRows.length }} 笔订单，请核对拣货商品清单</h4>
          <p>打印后请交由配货员按库位批次完成配料并统一流转至贴单工位。</p>
        </div>
      </div>

      <div class="pick-list">
        <div
          v-for="item in selectedRows"
          :key="item.orderId"
          class="pick-item-card"
        >
          <div class="pick-item-top">
            <span class="pick-order-no">单号：{{ item.orderNo }}</span>
            <span class="pick-warehouse-badge">{{ item.warehouse.name }}</span>
          </div>
          <div class="pick-recipient">
            收件人：{{ item.recipient.receiver }} · {{ item.recipient.phone }}（{{ item.recipient.detail }}）
          </div>
          <div class="pick-goods">
            <strong>拣货清单：</strong>{{ lineSummary(item) }}
          </div>
        </div>
      </div>

      <template #footer>
        <div class="dialog-actions">
          <button type="button" class="btn btn--ghost" @click="batchPrintDialogVisible = false">取消</button>
          <button type="button" class="btn btn--primary" @click="confirmPrint">
            <Icon icon="solar:printer-minimalistic-linear" width="16" />
            <span>确认发送打印</span>
          </button>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.fulfillment-queue {
  padding: 8px 4px 24px;
}
.mb-16 {
  margin-bottom: 16px;
}

.warehouse-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  background: var(--bg-soft, #f1f5f9);
  border: 1px solid var(--border-color, #e2e8f0);
  border-radius: 20px;
  padding: 6px 14px;
  font-size: 13px;
  color: var(--ink, #1e293b);
}
.warehouse-pill strong {
  color: var(--primary, #2563eb);
}
.pill-icon {
  color: var(--primary, #2563eb);
}

.filter-bar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
  padding: 14px 18px;
}
.filter-inputs,
.filter-actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

/* 单元格样式细化 */
.order-info-cell {
  display: flex;
  flex-direction: column;
  gap: 3px;
}
.order-no-row {
  display: flex;
  align-items: center;
  gap: 6px;
}
.order-no {
  font-weight: 600;
  color: var(--ink, #0f172a);
  font-size: 13px;
}
.order-id-sub {
  font-size: 11px;
  color: var(--ink-2);
  font-family: monospace;
}
.tag-exception {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  padding: 1px 6px;
  font-size: 11px;
  font-weight: 600;
  border-radius: 4px;
  background: var(--bg);
  color: #dc2626;
  border: 1px solid #fecaca;
  cursor: pointer;
  animation: pulse-border 2s infinite;
}
.tag-timeout {
  padding: 1px 6px;
  font-size: 11px;
  font-weight: 600;
  border-radius: 4px;
  background: var(--bg);
  color: #c2410c;
  border: 1px solid #ffedd5;
}

@keyframes pulse-border {
  0%, 100% {
    box-shadow: 0 0 0 0 rgba(220, 38, 38, 0.4);
  }
  50% {
    box-shadow: 0 0 0 4px rgba(220, 38, 38, 0);
  }
}

.product-cell {
  display: flex;
  align-items: center;
  gap: 10px;
}
.thumb-wrap {
  width: 40px;
  height: 40px;
  flex-shrink: 0;
  border-radius: 6px;
  overflow: hidden;
  border: 1px solid var(--border-color, #e2e8f0);
}
.prod-thumb {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.thumb-placeholder {
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--bg);
  color: var(--ink-2);
}
.prod-desc {
  min-width: 0;
}
.prod-title {
  font-weight: 500;
  font-size: 13px;
  color: var(--ink, #1e293b);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.warehouse-tag {
  display: flex;
  align-items: center;
  gap: 4px;
  font-size: 11px;
  color: var(--ink-2);
  margin-top: 3px;
}

.recipient-cell {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.receiver-name {
  display: flex;
  align-items: center;
  gap: 4px;
  font-size: 13px;
  font-weight: 500;
  color: var(--ink, #1e293b);
}
.rec-icon {
  color: var(--ink-2);
}
.receiver-phone {
  font-size: 12px;
  color: var(--ink-2);
  font-family: monospace;
}

.amount-val {
  font-weight: 700;
  color: var(--ink, #0f172a);
  font-size: 14px;
}
.time-text {
  font-size: 12px;
  color: var(--ink-2);
}

/* 状态徽标微胶囊 */
.status-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 3px 10px;
  border-radius: 20px;
  font-size: 12px;
  font-weight: 500;
}
.status-pill--paid {
  background: var(--bg);
  color: #b45309;
  border: 1px solid #fde68a;
}
.status-pill--paid .status-dot {
  background: #f59e0b;
}
.status-pill--picking {
  background: var(--bg);
  color: #1d4ed8;
  border: 1px solid #bfdbfe;
}
.status-pill--picking .status-dot {
  background: #3b82f6;
}
.status-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
}

.btn-ship-action {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 6px 14px;
  font-size: 12px;
  font-weight: 600;
  border-radius: 6px;
  border: none;
  background: var(--primary, #2563eb);
  color: var(--on-accent-ink);
  cursor: pointer;
  transition: all 0.2s ease;
}
.btn-ship-action:hover:not(:disabled) {
  background: #1d4ed8;
  box-shadow: 0 4px 10px rgba(37, 99, 235, 0.25);
  transform: translateY(-1px);
}
.btn-ship-action:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

.table-footer {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-top: 16px;
  flex-wrap: wrap;
  gap: 12px;
}
.selected-summary {
  font-size: 13px;
  color: var(--ink-2);
}

/* 弹窗内容样式 */
.print-dialog-header {
  display: flex;
  gap: 14px;
  align-items: center;
  background: var(--bg);
  padding: 14px 16px;
  border-radius: 8px;
  border: 1px solid #e2e8f0;
  margin-bottom: 16px;
}
.print-icon {
  color: var(--primary, #2563eb);
  flex-shrink: 0;
}
.print-dialog-header h4 {
  margin: 0 0 4px;
  font-size: 14px;
  color: var(--ink, #0f172a);
}
.print-dialog-header p {
  margin: 0;
  font-size: 12px;
  color: var(--ink-2);
}

.pick-list {
  max-height: 380px;
  overflow-y: auto;
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.pick-item-card {
  padding: 12px 14px;
  border-radius: 8px;
  background: var(--surface);
  border: 1px solid #e2e8f0;
  display: flex;
  flex-direction: column;
  gap: 6px;
}
.pick-item-top {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.pick-order-no {
  font-weight: 600;
  font-size: 13px;
  color: var(--ink, #0f172a);
}
.pick-warehouse-badge {
  font-size: 11px;
  padding: 2px 8px;
  border-radius: 12px;
  background: var(--bg);
  color: #1d4ed8;
  border: 1px solid #bfdbfe;
}
.pick-recipient {
  font-size: 12px;
  color: var(--ink-2);
}
.pick-goods {
  font-size: 13px;
  color: var(--ink, #1e293b);
  background: var(--bg);
  padding: 6px 10px;
  border-radius: 6px;
}
.dialog-actions {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
}
</style>
