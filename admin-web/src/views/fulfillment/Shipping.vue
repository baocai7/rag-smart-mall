<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  adminFulfillmentApi,
  CARRIERS,
  clearPendingShipment,
  readPendingShipment,
  savePendingShipment,
  type AppendShipmentEventPayload,
  type FulfillmentShipResult,
  type PendingShipmentContext,
  type ShipmentEventResult,
} from '@/api/admin-fulfillment'
import { isStateConflictError, resolveApiErrorMessage } from '@/api/error-messages'

/**
 * 发货 / 物流 B10（计划 Day30）。
 * ship + 真实 POST .../events；mock-events 仅 PLATFORM_ADMIN 演示用。
 * 无发货单列表接口：优先队列领取跳转 / session，也可手填 shipmentId。
 */

const EVENT_TYPES: AppendShipmentEventPayload['eventType'][] = [
  'PICKED',
  'SHIPPED',
  'TRANSIT',
  'DELIVERED',
  'EXCEPTION',
]

const route = useRoute()
const router = useRouter()

const shipping = ref(false)
const appending = ref(false)
const appendingMock = ref(false)
const lastShip = ref<FulfillmentShipResult | null>(null)
const lastEvent = ref<ShipmentEventResult | null>(null)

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

const eventForm = reactive({
  eventType: 'TRANSIT' as AppendShipmentEventPayload['eventType'],
  location: '',
  description: '',
  visibleToUser: true,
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

const canAppendEvent = computed(
  () =>
    Boolean(form.shipmentId.trim()) &&
    Boolean(eventForm.description.trim()) &&
    !appending.value,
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
  try {
    await ElMessageBox.confirm(
      `确认以 ${carrierName.value} / ${form.trackingNo.trim()} 发货？（发货单 version ${form.shipmentVersion}，将扣减预占库存）`,
      '确认发货',
      { type: 'warning', confirmButtonText: '确认发货', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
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
    if (!eventForm.description.trim()) {
      eventForm.description = `已交运 ${result.carrierName} ${result.trackingNo}`
    }
    ElMessage.success(
      `已发货 ${result.trackingNo}；订单状态 ${result.orderStatus}（跨仓未完结时可能仍为 PICKING）`,
    )
  } catch (error) {
    ElMessage.error(resolveApiErrorMessage(error, '发货失败'))
    if (isStateConflictError(error)) {
      ElMessage.info('请从队列确认是否已被他人发货，或将 version +1 后谨慎重试')
    }
  } finally {
    shipping.value = false
  }
}

async function appendRealEvent() {
  if (!canAppendEvent.value) return
  appending.value = true
  lastEvent.value = null
  try {
    const result = await adminFulfillmentApi.appendEvent(form.shipmentId.trim(), {
      eventType: eventForm.eventType,
      eventTime: new Date().toISOString(),
      location: eventForm.location.trim() || undefined,
      description: eventForm.description.trim(),
      visibleToUser: eventForm.visibleToUser,
    })
    lastEvent.value = result
    ElMessage.success(
      result.replayed
        ? `事件已幂等回放（${result.eventType}）`
        : `已写入 ${result.eventType} 事件；C 端可见=${result.visibleToUser}`,
    )
  } catch (error) {
    ElMessage.error(resolveApiErrorMessage(error, '追加物流事件失败'))
  } finally {
    appending.value = false
  }
}

async function appendMockTransit() {
  if (!form.shipmentId.trim()) {
    ElMessage.warning('请先填写发货单 ID')
    return
  }
  appendingMock.value = true
  try {
    const result = await adminFulfillmentApi.appendMockEvent(form.shipmentId.trim(), {
      eventType: 'TRANSIT',
      eventTime: new Date().toISOString(),
      location: '转运中心',
      description: '运输中（演示 Mock 物流）',
      visibleToUser: true,
    })
    lastEvent.value = result
    ElMessage.success('已写入可见 TRANSIT（mock-events）；需 PLATFORM_ADMIN')
  } catch (error) {
    ElMessage.error(
      resolveApiErrorMessage(error, '追加 Mock 事件失败（需 PLATFORM_ADMIN + fulfillment:manage）'),
    )
  } finally {
    appendingMock.value = false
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
          确认发货后可追加真实物流事件（`POST .../events`，需 fulfillment:manage）。mock-events
          仅平台管理员演示。无发货单列表时请从队列领取进入。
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

      <div class="stack">
        <el-card v-if="lastShip" shadow="never">
          <template #header><strong>发货结果</strong></template>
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
        </el-card>

        <el-card shadow="never">
          <template #header><strong>追加物流事件</strong></template>
          <el-alert
            type="info"
            :closable="false"
            class="mb-16"
            title="真实旁路：POST /admin/fulfillment/shipments/{id}/events"
            description="发货员可写 TRANSIT / DELIVERED 等；需已有发货单 ID。异常订单 / 承运商回调仍未开放。"
          />
          <el-form label-position="top" @submit.prevent>
            <el-form-item label="事件类型">
              <el-select v-model="eventForm.eventType" style="width: 100%">
                <el-option v-for="item in EVENT_TYPES" :key="item" :label="item" :value="item" />
              </el-select>
            </el-form-item>
            <el-form-item label="地点（可选）">
              <el-input v-model="eventForm.location" maxlength="255" placeholder="如 上海转运中心" />
            </el-form-item>
            <el-form-item label="描述" required>
              <el-input
                v-model="eventForm.description"
                type="textarea"
                :rows="2"
                maxlength="500"
                show-word-limit
                placeholder="对消费者可见的节点说明"
              />
            </el-form-item>
            <el-form-item>
              <el-switch v-model="eventForm.visibleToUser" active-text="对用户可见" inactive-text="仅内部" />
            </el-form-item>
            <el-button
              type="primary"
              style="width: 100%"
              :loading="appending"
              :disabled="!canAppendEvent"
              @click="appendRealEvent"
            >
              写入真实事件
            </el-button>
            <el-button
              class="mt-8"
              style="width: 100%"
              :loading="appendingMock"
              :disabled="!form.shipmentId.trim()"
              @click="appendMockTransit"
            >
              追加演示 TRANSIT（mock-events）
            </el-button>
            <p class="hint">mock-events 仅 PLATFORM_ADMIN；日常联调请用上方真实 events。</p>
          </el-form>

          <el-descriptions
            v-if="lastEvent"
            class="mt-16"
            :column="1"
            border
            size="small"
            title="最近写入"
          >
            <el-descriptions-item label="事件 ID">{{ lastEvent.eventId }}</el-descriptions-item>
            <el-descriptions-item label="类型">{{ lastEvent.eventType }}</el-descriptions-item>
            <el-descriptions-item label="可见">{{ lastEvent.visibleToUser ? '是' : '否' }}</el-descriptions-item>
            <el-descriptions-item label="幂等回放">{{ lastEvent.replayed ? '是' : '否' }}</el-descriptions-item>
            <el-descriptions-item label="说明">{{ lastEvent.description }}</el-descriptions-item>
          </el-descriptions>
        </el-card>
      </div>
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
.stack {
  display: flex;
  flex-direction: column;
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
.mt-8 {
  margin-top: 8px;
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
