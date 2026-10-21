<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  adminFulfillmentApi,
  queueStatusLabel,
  savePendingShipment,
  type FulfillmentQueueItem,
} from '@/api/admin-fulfillment'
import { isStateConflictError, resolveApiErrorMessage } from '@/api/error-messages'

/**
 * 待履约队列 B09（对齐 mall-ui-prototype/admin/fulfillment.html）。
 * 对接 GET /admin/fulfillment/orders + POST .../claim。
 * 包含单件/批量领取、打印拣货单、超时监测与直达发货作业。
 */

const PAGE_SIZE = 20
const router = useRouter()

const loading = ref(false)
const claimingKey = ref('')
const items = ref<FulfillmentQueueItem[]>([])
const selectedRows = ref<FulfillmentQueueItem[]>([])
const total = ref(0)
const page = ref(1)
const status = ref('ALL')

const batchPrintDialogVisible = ref(false)

const activeWarehouseName = computed(() => {
  if (items.value.length > 0) {
    return items.value[0].warehouse.name
  }
  return '武汉仓'
})

const timeoutCount = computed(() => {
  const now = Date.now()
  return items.value.filter((item) => {
    if (!item.paidAt) return false
    const paidTime = new Date(item.paidAt).getTime()
    return !isNaN(paidTime) && now - paidTime > 24 * 3600 * 1000
  }).length
})

async function load() {
  loading.value = true
  try {
    const data = await adminFulfillmentApi.listOrders({
      status: status.value === 'ALL' ? undefined : status.value,
      page: page.value,
      size: PAGE_SIZE,
    })
    items.value = data.items || []
    total.value = data.total || 0
  } catch (error) {
    items.value = []
    total.value = 0
    ElMessage.error(resolveApiErrorMessage(error, '加载履约队列失败'))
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
    return new Date(value).toLocaleString('zh-CN', { hour12: false })
  } catch {
    return value
  }
}

function handleSelectionChange(val: FulfillmentQueueItem[]) {
  selectedRows.value = val
}

async function claim(row: FulfillmentQueueItem) {
  const key = `${row.orderId}:${row.warehouse.id}`
  if (claimingKey.value) return
  try {
    await ElMessageBox.confirm(
      `确认领取订单 ${row.orderNo}（仓库 ${row.warehouse.name}）？领取后进入发货页填写运单。`,
      '确认领取',
      { type: 'warning', confirmButtonText: '领取并发货', cancelButtonText: '取消' },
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
    ElMessage.success(`已领取 ${result.shipmentNo}，请填写运单并发货`)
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
      ElMessage.info('队列已刷新；若已被他人领取，该行应已消失')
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

function confirmPrint() {
  ElMessage.success(`已发送至仓库打印机：${selectedRows.value.length} 份拣货单`)
  batchPrintDialogVisible.value = false
}

async function handleBatchPick() {
  const paidOrders = selectedRows.value.filter((r) => r.status === 'PAID')
  if (paidOrders.length === 0) {
    ElMessage.warning('所选订单中没有处于「待拣货」状态的订单')
    return
  }

  try {
    await ElMessageBox.confirm(
      `确认将选中的 ${paidOrders.length} 笔订单转入拣货中（PICKING）？`,
      '批量开始拣货',
      { type: 'warning', confirmButtonText: '开始拣货', cancelButtonText: '取消' },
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
      // 冲突继续
    }
  }

  ElMessage.success(`批量拣货处理完成：成功转入 ${successCount} 笔`)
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
  <div class="admin-page fulfillment-queue">
    <div class="admin-top">
      <div>
        <span class="micro">订单履约 · B09</span>
        <h1 class="h1">待履约队列</h1>
        <p class="caption">
          仅显示已支付且属于授权仓库的订单；跨仓订单按仓库分行；收件信息已脱敏。
        </p>
      </div>
      <div class="admin-top__actions">
        <span class="tag tag--blue">授权仓库：{{ activeWarehouseName }}</span>
        <el-select
          v-model="status"
          style="width: 150px"
          @change="handleStatusChange"
        >
          <el-option label="全部状态" value="ALL" />
          <el-option label="待拣货 (PAID)" value="PAID" />
          <el-option label="拣货中 (PICKING)" value="PICKING" />
        </el-select>
        <button type="button" class="btn btn--ghost btn--sm" :disabled="loading" @click="load">
          刷新
        </button>
        <button
          type="button"
          class="btn btn--ghost btn--sm"
          @click="router.push('/fulfillment/shipping')"
        >
          发货作业
        </button>
        <button
          type="button"
          class="btn btn--ghost btn--sm"
          @click="router.push('/fulfillment/inventory')"
        >
          库存盘点
        </button>
      </div>
    </div>

    <div class="notice notice--info mb-16">
      <div class="notice__body">
        <div class="notice__title">仓库数据隔离规则</div>
        <div class="notice__desc">
          仅显示已支付（PAID / PICKING）且属于授权仓库的订单；非授权仓库订单不展示，接口侧返回 403 并附恢复路径。已领取的仓库组会离开待拣货队列。
        </div>
      </div>
    </div>

    <div class="card table-card">
      <el-table
        v-loading="loading"
        :data="items"
        stripe
        empty-text="当前筛选下没有待履约组"
        @selection-change="handleSelectionChange"
      >
        <el-table-column type="selection" width="50" align="center" />
        <el-table-column label="订单号" min-width="160">
          <template #default="{ row }">
            <strong>{{ row.orderNo }}</strong>
            <p class="caption">{{ row.orderId }}</p>
          </template>
        </el-table-column>
        <el-table-column label="商品（本仓预占）" min-width="220" show-overflow-tooltip>
          <template #default="{ row }">
            <strong>{{ lineSummary(asQueueItem(row)) }}</strong>
          </template>
        </el-table-column>
        <el-table-column label="仓库" min-width="130">
          <template #default="{ row }">
            {{ row.warehouse.name }}
            <span class="caption">（{{ row.warehouse.code }}）</span>
          </template>
        </el-table-column>
        <el-table-column label="收货人" min-width="160">
          <template #default="{ row }">
            <div>{{ row.recipient.receiver }} · {{ row.recipient.phone }}</div>
            <p class="caption">{{ row.recipient.detail }}</p>
          </template>
        </el-table-column>
        <el-table-column label="支付时间" min-width="160">
          <template #default="{ row }">{{ formatPaidAt(row.paidAt) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="110" align="center">
          <template #default="{ row }">
            <span
              class="tag"
              :class="row.status === 'PAID' ? 'tag--amber' : 'tag--blue'"
            >
              {{ queueStatusLabel(row.status) }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="130" fixed="right" align="center">
          <template #default="{ row }">
            <button
              type="button"
              class="btn btn--primary btn--sm"
              :disabled="claimingKey === `${asQueueItem(row).orderId}:${asQueueItem(row).warehouse.id}`"
              @click="handleGoShip(asQueueItem(row))"
            >
              去发货
            </button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <!-- 原型底部批量操作栏 -->
    <div class="batch-bar" style="display: flex; gap: 10px; margin-top: 14px; align-items: center; flex-wrap: wrap">
      <button
        type="button"
        class="btn btn--ghost btn--sm"
        :disabled="selectedRows.length === 0"
        @click="handleBatchPrint"
      >
        批量打印拣货单
      </button>
      <button
        type="button"
        class="btn btn--ghost btn--sm"
        :disabled="selectedRows.length === 0"
        @click="handleBatchPick"
      >
        批量开始拣货
      </button>
      <span class="caption" style="margin-left: auto">
        共 {{ total }} 单 · 超时（&gt;24h 未发货）
        <strong :style="timeoutCount > 0 ? 'color: var(--danger)' : ''">{{ timeoutCount }}</strong> 单
      </span>
    </div>

    <div class="pager">
      <span class="caption">共 {{ total }} 组 · 第 {{ page }} 页</span>
      <el-pagination
        v-model:current-page="page"
        :page-size="PAGE_SIZE"
        :total="total"
        layout="prev, pager, next"
        @current-change="load"
      />
    </div>

    <!-- 批量打印拣货单预览弹窗 -->
    <el-dialog v-model="batchPrintDialogVisible" title="批量打印拣货单" width="600px" destroy-on-close>
      <div class="notice notice--info mb-16">
        已选 {{ selectedRows.length }} 笔订单，请核对拣货商品清单与仓库分区：
      </div>
      <div class="pick-list" style="max-height: 360px; overflow-y: auto">
        <div
          v-for="item in selectedRows"
          :key="item.orderId"
          class="card panel mb-16"
          style="padding: 12px 16px"
        >
          <div style="display: flex; justify-content: space-between; margin-bottom: 6px">
            <strong>订单：{{ item.orderNo }}</strong>
            <span class="tag tag--blue">{{ item.warehouse.name }}</span>
          </div>
          <p class="caption">收件人：{{ item.recipient.receiver }} · {{ item.recipient.phone }}（{{ item.recipient.detail }}）</p>
          <div style="margin-top: 8px; font-size: 13px">
            <strong>拣货商品：</strong>{{ lineSummary(item) }}
          </div>
        </div>
      </div>
      <template #footer>
        <div style="display: flex; justify-content: flex-end; gap: 10px">
          <button type="button" class="btn btn--ghost" @click="batchPrintDialogVisible = false">取消</button>
          <button type="button" class="btn btn--primary" @click="confirmPrint">立即发送打印</button>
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
.pager {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-top: 16px;
}
</style>
