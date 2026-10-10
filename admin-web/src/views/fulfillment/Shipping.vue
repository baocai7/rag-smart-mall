<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  adminFulfillmentApi,
  CARRIERS,
  clearPendingShipment,
  readPendingShipment,
  savePendingShipment,
  type FulfillmentShipResult,
  type PendingShipmentContext,
} from '@/api/admin-fulfillment'
import { resolveApiErrorMessage } from '@/api/error-messages'

/**
 * 发货 / 物流 B10。
 * 对接 POST /admin/fulfillment/shipments/{id}/ship 与可选 mock-events。
 * 无发货单列表接口：优先使用队列领取跳转 / session 上下文，也可手动填写 shipmentId。
 */

const route = useRoute()
const router = useRouter()

const shipping = ref(false)
const appending = ref(false)
const lastShip = ref<FulfillmentShipResult | null>(null)

const form = reactive({
  shipmentId: '',
  shipmentNo: '',
  orderId: '',
  orderNo: '',
  warehouseId: '',
  shipmentVersion: 0,
  carrierCode: 'SF',
  trackingNo: '',
})

const carrierName = computed(
  () => CARRIERS.find((item) => item.code === form.carrierCode)?.name || form.carrierCode,
)

const canShip = computed(
  () =>
    Boolean(form.shipmentId.trim()) &&
    Boolean(form.trackingNo.trim()) &&
    form.shipmentVersion >= 0 &&
    !shipping.value,
)

function applyContext(ctx: PendingShipmentContext) {
  form.shipmentId = ctx.shipmentId
  form.shipmentNo = ctx.shipmentNo
  form.orderId = ctx.orderId
  form.orderNo = ctx.orderNo
  form.warehouseId = ctx.warehouseId
  form.shipmentVersion = ctx.shipmentVersion
}

function hydrateFromRoute() {
  const q = route.query
  const shipmentId = typeof q.shipmentId === 'string' ? q.shipmentId : ''
  if (shipmentId) {
    applyContext({
      shipmentId,
      shipmentNo: typeof q.shipmentNo === 'string' ? q.shipmentNo : '',
      orderId: typeof q.orderId === 'string' ? q.orderId : '',
      orderNo: typeof q.orderNo === 'string' ? q.orderNo : '',
      warehouseId: typeof q.warehouseId === 'string' ? q.warehouseId : '',
      shipmentVersion: Number(q.version ?? 0) || 0,
    })
    savePendingShipment({
      shipmentId: form.shipmentId,
      shipmentNo: form.shipmentNo,
      orderId: form.orderId,
      orderNo: form.orderNo,
      warehouseId: form.warehouseId,
      shipmentVersion: form.shipmentVersion,
    })
    return
  }
  const pending = readPendingShipment()
  if (pending) applyContext(pending)
}

async function ship() {
  if (!canShip.value) return
  shipping.value = true
  lastShip.value = null
  try {
    const result = await adminFulfillmentApi.ship(form.shipmentId.trim(), {
      carrierCode: form.carrierCode,
      carrierName: carrierName.value,
      trackingNo: form.trackingNo.trim(),
      version: form.shipmentVersion,
    })
    lastShip.value = result
    form.shipmentVersion = result.shipmentVersion
    clearPendingShipment()
    ElMessage.success(
      `已发货 ${result.trackingNo}；订单状态 ${result.orderStatus}（跨仓未完结时可能仍为 PICKING）`,
    )
  } catch (error) {
    ElMessage.error(resolveApiErrorMessage(error, '发货失败'))
  } finally {
    shipping.value = false
  }
}

async function appendTransitEvent() {
  if (!form.shipmentId.trim() || !lastShip.value) {
    ElMessage.warning('请先成功发货后再追加演示物流事件')
    return
  }
  appending.value = true
  try {
    await adminFulfillmentApi.appendMockEvent(form.shipmentId.trim(), {
      eventType: 'TRANSIT',
      eventTime: new Date().toISOString(),
      location: '转运中心',
      description: '运输中（演示 Mock 物流）',
      visibleToUser: true,
    })
    ElMessage.success('已写入可见 TRANSIT 事件；C 端订单详情刷新后可见')
  } catch (error) {
    ElMessage.error(
      resolveApiErrorMessage(error, '追加事件失败（需 PLATFORM_ADMIN + fulfillment:manage）'),
    )
  } finally {
    appending.value = false
  }
}

watch(
  () => route.fullPath,
  () => hydrateFromRoute(),
  { immediate: true },
)

onMounted(() => {
  hydrateFromRoute()
})
</script>

<template>
  <div class="shipping-page">
    <header class="page-head">
      <div>
        <p class="micro">订单履约 · B10</p>
        <h1>发货 / 物流</h1>
        <p class="caption">
          基于已领取的拣货发货单填写承运商与运单号；服务端扣减库存并写 SHIPPED 事件。无发货单列表接口时请从队列领取进入。
        </p>
      </div>
      <el-button @click="router.push('/fulfillment/queue')">返回队列</el-button>
    </header>

    <div class="layout">
      <el-card shadow="never">
        <template #header>
          <div class="card-head">
            <strong>确认发货</strong>
            <el-tag v-if="form.shipmentId" type="primary" size="small">拣货单</el-tag>
          </div>
        </template>

        <el-alert
          v-if="form.orderNo || form.shipmentNo"
          type="info"
          :closable="false"
          class="mb-16"
          :title="`订单 ${form.orderNo || form.orderId || '—'} · 发货单 ${form.shipmentNo || form.shipmentId} · version ${form.shipmentVersion}`"
        />

        <el-form label-position="top" @submit.prevent>
          <el-form-item label="发货单 ID">
            <el-input v-model="form.shipmentId" placeholder="从队列领取后自动填入" />
          </el-form-item>
          <el-form-item label="承运商">
            <el-select v-model="form.carrierCode" style="width: 100%">
              <el-option
                v-for="item in CARRIERS"
                :key="item.code"
                :label="item.name"
                :value="item.code"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="运单号">
            <el-input
              v-model="form.trackingNo"
              placeholder="字母数字下划线连字符，如 SF1024888666"
              maxlength="64"
            />
          </el-form-item>
          <el-form-item label="发货单版本（乐观锁）">
            <el-input-number v-model="form.shipmentVersion" :min="0" :max="2147483646" />
            <p class="hint">领取后首次发货为 0；冲突时请核对后端返回后重试。</p>
          </el-form-item>
          <el-button type="primary" style="width: 100%" :loading="shipping" :disabled="!canShip" @click="ship">
            确认发货
          </el-button>
        </el-form>
      </el-card>

      <el-card shadow="never">
        <template #header><strong>发货结果 / 演示物流</strong></template>
        <template v-if="lastShip">
          <el-descriptions :column="1" border size="small">
            <el-descriptions-item label="运单号">{{ lastShip.trackingNo }}</el-descriptions-item>
            <el-descriptions-item label="承运商">
              {{ lastShip.carrierName }}（{{ lastShip.carrierCode }}）
            </el-descriptions-item>
            <el-descriptions-item label="发货单状态">{{ lastShip.shipmentStatus }}</el-descriptions-item>
            <el-descriptions-item label="订单状态">{{ lastShip.orderStatus }}</el-descriptions-item>
            <el-descriptions-item label="发货时间">{{ lastShip.shippedAt }}</el-descriptions-item>
            <el-descriptions-item label="库存变更">
              {{ lastShip.inventoryChanges.length }} 条 SKU 扣减
            </el-descriptions-item>
          </el-descriptions>
          <el-button
            class="mt-16"
            :loading="appending"
            @click="appendTransitEvent"
          >
            追加演示 TRANSIT 事件（mock-events）
          </el-button>
          <p class="hint">
            mock-events 仅 PLATFORM_ADMIN 可用；成功后 C 端订单详情（真实订单旁路）刷新可见物流时间线。
          </p>
        </template>
        <el-empty v-else description="发货成功后在此展示结果；异常订单 / 真实物流回调仍为后续切片" />
      </el-card>
    </div>
  </div>
</template>

<style scoped>
.shipping-page {
  padding: 8px 4px 24px;
}
.page-head {
  display: flex;
  justify-content: space-between;
  gap: 16px;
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
.layout {
  display: grid;
  grid-template-columns: minmax(320px, 420px) 1fr;
  gap: 16px;
}
.card-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.mb-16 {
  margin-bottom: 16px;
}
.mt-16 {
  margin-top: 16px;
}
.hint {
  margin: 6px 0 0;
  font-size: 12px;
  color: #909399;
  line-height: 1.5;
}
@media (max-width: 960px) {
  .layout {
    grid-template-columns: 1fr;
  }
}
</style>
