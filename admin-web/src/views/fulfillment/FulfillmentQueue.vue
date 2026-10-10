<script setup lang="ts">
import { onMounted, ref } from 'vue'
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
 * 待履约队列 B09（计划 Day58：重复领取 / 冲突后刷新）。
 * 对接 GET /admin/fulfillment/orders + POST .../claim。
 * 领取成功后跳转 B10，携带 shipmentId（新建发货单 version=0）。
 */

const PAGE_SIZE = 20
const router = useRouter()

const loading = ref(false)
const claimingKey = ref('')
const items = ref<FulfillmentQueueItem[]>([])
const total = ref(0)
const page = ref(1)
const status = ref('ALL')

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

onMounted(() => {
  void load()
})
</script>

<template>
  <div class="fulfillment-queue">
    <header class="page-head">
      <div>
        <p class="micro">订单履约 · B09</p>
        <h1>待履约队列</h1>
        <p class="caption">
          仅展示授权仓库内已支付且仍有预占的「订单 + 仓库」组；收件信息已脱敏。领取后进入发货页。
        </p>
      </div>
      <div class="page-head__actions">
        <el-select v-model="status" style="width: 140px" @change="page = 1; load()">
          <el-option label="全部状态" value="ALL" />
          <el-option label="待拣货 (PAID)" value="PAID" />
          <el-option label="拣货中 (PICKING)" value="PICKING" />
        </el-select>
        <el-button :loading="loading" @click="load">刷新</el-button>
      </div>
    </header>

    <el-alert
      type="info"
      :closable="false"
      show-icon
      title="跨仓订单按仓库分行；已领取的仓库组会离开本队列。批量打印等演示能力未接后端，不提供假按钮。"
      class="mb-16"
    />

    <el-table v-loading="loading" :data="items" stripe empty-text="当前筛选下没有待履约组">
      <el-table-column label="订单号" min-width="160">
        <template #default="{ row }">
          <strong>{{ row.orderNo }}</strong>
          <div class="sub">{{ row.orderId }}</div>
        </template>
      </el-table-column>
      <el-table-column label="仓库" min-width="140">
        <template #default="{ row }">
          {{ row.warehouse.name }}
          <div class="sub">{{ row.warehouse.code }}</div>
        </template>
      </el-table-column>
      <el-table-column label="商品（本仓预占）" min-width="220" show-overflow-tooltip>
        <template #default="{ row }">{{ lineSummary(asQueueItem(row)) }}</template>
      </el-table-column>
      <el-table-column label="收货人" min-width="160">
        <template #default="{ row }">
          {{ row.recipient.receiver }} · {{ row.recipient.phone }}
          <div class="sub">{{ row.recipient.detail }}</div>
        </template>
      </el-table-column>
      <el-table-column label="支付时间" min-width="160">
        <template #default="{ row }">{{ formatPaidAt(row.paidAt) }}</template>
      </el-table-column>
      <el-table-column label="状态" width="110">
        <template #default="{ row }">
          <el-tag :type="row.status === 'PAID' ? 'warning' : 'primary'" size="small">
            {{ queueStatusLabel(row.status) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="140" fixed="right">
        <template #default="{ row }">
          <el-button
            type="primary"
            size="small"
            :loading="claimingKey === `${asQueueItem(row).orderId}:${asQueueItem(row).warehouse.id}`"
            @click="claim(asQueueItem(row))"
          >
            领取并发货
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <div class="pager">
      <span class="caption">共 {{ total }} 组</span>
      <el-pagination
        v-model:current-page="page"
        :page-size="PAGE_SIZE"
        :total="total"
        layout="prev, pager, next"
        @current-change="load"
      />
    </div>
  </div>
</template>

<style scoped>
.fulfillment-queue {
  padding: 8px 4px 24px;
}
.page-head {
  display: flex;
  justify-content: space-between;
  gap: 16px;
  align-items: flex-start;
  margin-bottom: 16px;
}
.page-head h1 {
  margin: 4px 0 8px;
  font-size: 22px;
}
.page-head__actions {
  display: flex;
  gap: 10px;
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
.sub {
  color: #909399;
  font-size: 12px;
  margin-top: 2px;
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
