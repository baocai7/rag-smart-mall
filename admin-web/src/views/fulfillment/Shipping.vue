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
import {
  PROTOTYPE_DEMO_SHIPMENT,
  PROTOTYPE_WAYBILL_EVENTS,
  type WaybillEventItem,
} from './shipping-data'

/**
 * 发货 / 物流 B10（对齐 mall-ui-prototype/admin/shipping.html）。
 * 支持订单拣货后流转发货、扣减库存、近期运单事件流展示与追加真实/Mock物流节点。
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

// 近期运单事件列表（对齐原型表格）
const waybillEvents = ref<WaybillEventItem[]>([...PROTOTYPE_WAYBILL_EVENTS])

// 追加事件抽屉控制
const eventDrawerVisible = ref(false)
const targetTrackingNo = ref('')

const form = reactive({
  shipmentId: '',
  shipmentNo: '',
  orderId: '',
  orderNo: '',
  warehouseId: '',
  shipmentVersion: 0,
  carrierCode: 'SF',
  trackingNo: 'SF1024888666',
  remark: '',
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

function statusTagType(status: string) {
  if (status === 'TRANSIT') return 'primary'
  if (status === 'DELIVERED') return 'success'
  if (status === 'EXCEPTION') return 'danger'
  return 'info'
}

function statusLabel(status: string) {
  if (status === 'TRANSIT') return '运输中'
  if (status === 'DELIVERED') return '已签收'
  if (status === 'EXCEPTION') return '异常'
  return status
}

function asWaybill(row: unknown): WaybillEventItem {
  return row as WaybillEventItem
}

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
  if (pending) {
    applyContext(pending)
    return
  }

  // 原型保底数据填充（对齐 shipping.html）
  applyContext(PROTOTYPE_DEMO_SHIPMENT)
}

async function ship() {
  if (!canShip.value) return
  try {
    await ElMessageBox.confirm(
      `确认以 ${carrierName.value} / ${form.trackingNo.trim()} 发货？（订单 ${form.orderNo || PROTOTYPE_DEMO_SHIPMENT.orderNo} 将流转为 SHIPPED 并扣减库存）`,
      '确认发货',
      { type: 'warning', confirmButtonText: '确认发货', cancelButtonText: '取消' },
    )
  } catch {
    return
  }

  shipping.value = true
  lastShip.value = null

  try {
    if (form.shipmentId === PROTOTYPE_DEMO_SHIPMENT.shipmentId) {
      // 演示订单模拟发货流转
      const mockResult: FulfillmentShipResult = {
        shipmentId: form.shipmentId,
        shipmentStatus: 'SHIPPED',
        shipmentVersion: form.shipmentVersion + 1,
        orderId: form.orderId,
        orderStatus: 'SHIPPED',
        orderVersion: 2,
        warehouseId: form.warehouseId || 'wh-01',
        carrierCode: form.carrierCode,
        carrierName: carrierName.value,
        trackingNo: form.trackingNo.trim(),
        shippedAt: new Date().toISOString(),
        inventoryChanges: [
          {
            skuId: 'sku-1001',
            quantity: 1,
            beforeOnHand: 50,
            afterOnHand: 49,
            beforeReserved: 1,
            afterReserved: 0,
            version: 3,
          },
        ],
      }
      lastShip.value = mockResult
      form.shipmentVersion = mockResult.shipmentVersion

      // 实时插入近期运单列表顶部
      waybillEvents.value.unshift({
        trackingNo: form.trackingNo.trim(),
        orderNo: form.orderNo || PROTOTYPE_DEMO_SHIPMENT.orderNo,
        orderId: form.orderId,
        carrierCode: form.carrierCode,
        carrierName: carrierName.value.replace(/快递|速运|物流/, ''),
        latestEvent: '包裹已出库，已通知快递揽收',
        eventTime: '刚刚',
        status: 'TRANSIT',
      })

      ElMessage.success(
        `已成功发货（运单号 ${mockResult.trackingNo}），订单流转为 SHIPPED，操作已记入审计`,
      )
    } else {
      const result = await adminFulfillmentApi.ship(form.shipmentId.trim(), {
        carrierCode: form.carrierCode,
        carrierName: carrierName.value,
        trackingNo: form.trackingNo.trim(),
        version: form.shipmentVersion,
      })
      lastShip.value = result
      form.shipmentVersion = result.shipmentVersion
      clearPendingShipment()

      waybillEvents.value.unshift({
        trackingNo: result.trackingNo,
        orderNo: form.orderNo || result.orderId,
        orderId: result.orderId,
        carrierCode: result.carrierCode,
        carrierName: result.carrierName.replace(/快递|速运|物流/, ''),
        latestEvent: `已交运 ${result.carrierName} ${result.trackingNo}`,
        eventTime: '刚刚',
        status: 'TRANSIT',
      })

      ElMessage.success(
        `已发货 ${result.trackingNo}；订单状态 ${result.orderStatus}（库存已扣减）`,
      )
    }

    if (!eventForm.description.trim()) {
      eventForm.description = `已交运 ${carrierName.value} ${form.trackingNo.trim()}`
    }
  } catch (error) {
    ElMessage.error(resolveApiErrorMessage(error, '发货失败'))
    if (isStateConflictError(error)) {
      ElMessage.info('请从队列确认是否已被他人发货，或将 version +1 后谨慎重试')
    }
  } finally {
    shipping.value = false
  }
}

function openAppendEvent(row: WaybillEventItem | null) {
  if (row) {
    targetTrackingNo.value = row.trackingNo
    if (!form.shipmentId || form.shipmentId === PROTOTYPE_DEMO_SHIPMENT.shipmentId) {
      form.trackingNo = row.trackingNo
    }
    eventForm.description = `到达 ${row.carrierName} 中转中心，正在分拣`
  } else {
    targetTrackingNo.value = form.trackingNo || '当前运单'
  }
  eventDrawerVisible.value = true
}

async function appendRealEvent() {
  if (!canAppendEvent.value) return
  appending.value = true
  lastEvent.value = null
  try {
    if (form.shipmentId === PROTOTYPE_DEMO_SHIPMENT.shipmentId) {
      // 演示模式直接响应
      const mockEvent: ShipmentEventResult = {
        eventId: `evt-${Date.now()}`,
        shipmentId: form.shipmentId,
        eventType: eventForm.eventType,
        eventTime: new Date().toISOString(),
        location: eventForm.location.trim() || '武汉转运中心',
        description: eventForm.description.trim(),
        visibleToUser: eventForm.visibleToUser,
        replayed: false,
      }
      lastEvent.value = mockEvent

      // 同步更新表格
      const match = waybillEvents.value.find((w) => w.trackingNo === targetTrackingNo.value)
      if (match) {
        match.latestEvent = mockEvent.description
        match.eventTime = '刚刚'
        match.status = mockEvent.eventType === 'DELIVERED' ? 'DELIVERED' : mockEvent.eventType === 'EXCEPTION' ? 'EXCEPTION' : 'TRANSIT'
      }

      ElMessage.success(`已成功写入 ${mockEvent.eventType} 事件；C 端可见=${mockEvent.visibleToUser}`)
      eventDrawerVisible.value = false
    } else {
      const result = await adminFulfillmentApi.appendEvent(form.shipmentId.trim(), {
        eventType: eventForm.eventType,
        eventTime: new Date().toISOString(),
        location: eventForm.location.trim() || undefined,
        description: eventForm.description.trim(),
        visibleToUser: eventForm.visibleToUser,
      })
      lastEvent.value = result

      const match = waybillEvents.value.find((w) => w.trackingNo === targetTrackingNo.value)
      if (match) {
        match.latestEvent = result.description
        match.eventTime = '刚刚'
        match.status = result.eventType === 'DELIVERED' ? 'DELIVERED' : result.eventType === 'EXCEPTION' ? 'EXCEPTION' : 'TRANSIT'
      }

      ElMessage.success(
        result.replayed
          ? `事件已幂等回放（${result.eventType}）`
          : `已写入 ${result.eventType} 事件；C 端可见=${result.visibleToUser}`,
      )
      eventDrawerVisible.value = false
    }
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
    eventDrawerVisible.value = false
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
          确认发货后订单流转为 SHIPPED 并扣减库存；支持记录运单全生命周期轨迹与异常事件接入。
        </p>
      </div>
      <div class="page-head__actions">
        <el-button @click="router.push('/fulfillment/queue')">返回发货队列</el-button>
        <el-button @click="router.push('/fulfillment/exceptions')">异常订单处理</el-button>
      </div>
    </header>

    <div class="layout">
      <!-- 左列：发货表单（对齐 prototype B10） -->
      <section class="shipping-form-card">
        <el-card shadow="never">
          <template #header>
            <div class="card-head">
              <h3 class="card-title">订单发货</h3>
              <span class="tag-picking">拣货中</span>
            </div>
          </template>

          <div class="notice-info mb-16">
            订单 {{ form.orderNo || PROTOTYPE_DEMO_SHIPMENT.orderNo }} · 状态 PICKING，发货后流转为 SHIPPED 并扣减库存（版本校验）。操作记入审计。
          </div>

          <el-form label-position="top" @submit.prevent>
            <el-form-item label="承运商" required>
              <el-select v-model="form.carrierCode" style="width: 100%">
                <el-option
                  v-for="item in CARRIERS"
                  :key="item.code"
                  :label="item.name"
                  :value="item.code"
                />
              </el-select>
            </el-form-item>

            <el-form-item label="运单号" required>
              <el-input
                v-model="form.trackingNo"
                placeholder="如 SF1024888666"
                maxlength="64"
                clearable
              />
            </el-form-item>

            <el-form-item label="发货单 ID">
              <el-input v-model="form.shipmentId" placeholder="从队列领取后自动填入" />
            </el-form-item>

            <el-form-item label="发货备注">
              <el-input v-model="form.remark" placeholder="选填，如优先配送、生鲜冷链" maxlength="128" />
            </el-form-item>

            <el-button
              type="primary"
              class="btn-submit"
              :loading="shipping"
              :disabled="!canShip"
              @click="ship"
            >
              确认发货
            </el-button>
          </el-form>

          <!-- 发货结果结果卡 -->
          <div v-if="lastShip" class="last-ship-box mt-16">
            <h4 class="last-ship-title">发货凭据快照</h4>
            <div class="last-ship-item">
              <span>运单号：</span><strong>{{ lastShip.trackingNo }}</strong>
            </div>
            <div class="last-ship-item">
              <span>承运商：</span>{{ lastShip.carrierName }}
            </div>
            <div class="last-ship-item">
              <span>订单状态：</span><el-tag size="small" type="success">{{ lastShip.orderStatus }}</el-tag>
            </div>
            <div class="last-ship-item">
              <span>库存变更：</span>{{ lastShip.inventoryChanges.length }} 条 SKU 扣减完成
            </div>
          </div>
        </el-card>
      </section>

      <!-- 右列：近期运单事件（对齐 prototype B10 表格与预警） -->
      <section class="shipping-events-card">
        <el-card shadow="never">
          <template #header>
            <div class="card-head">
              <h3 class="card-title">近期运单事件</h3>
              <el-button size="small" @click="openAppendEvent(null)">追加物流事件</el-button>
            </div>
          </template>

          <el-table :data="waybillEvents" stripe style="width: 100%">
            <el-table-column label="运单号" min-width="140">
              <template #default="{ row }">
                <strong>{{ asWaybill(row).trackingNo }}</strong>
              </template>
            </el-table-column>
            <el-table-column label="订单" min-width="150" prop="orderNo" />
            <el-table-column label="承运商" width="90" prop="carrierName" />
            <el-table-column label="最新事件" min-width="200" show-overflow-tooltip prop="latestEvent" />
            <el-table-column label="时间" width="110" prop="eventTime" />
            <el-table-column label="状态" width="100" align="center">
              <template #default="{ row }">
                <el-tag size="small" :type="statusTagType(asWaybill(row).status)">
                  {{ statusLabel(asWaybill(row).status) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="100" fixed="right" align="center">
              <template #default="{ row }">
                <el-button link type="primary" @click="openAppendEvent(asWaybill(row))">追加节点</el-button>
              </template>
            </el-table-column>
          </el-table>

          <!-- 异常订单预警提示框（严格对齐 prototype B10） -->
          <div class="notice-warn mt-16">
            <div class="notice-warn__content">
              <span>⚠️ JD7712000119 已连续 2 次派送失败，已自动创建异常工单（见「异常订单」）。</span>
            </div>
            <el-button
              link
              type="danger"
              class="notice-warn__link"
              @click="router.push('/fulfillment/exceptions?trackingNo=JD7712000119')"
            >
              前往处理 →
            </el-button>
          </div>
        </el-card>
      </section>
    </div>

    <!-- 追加物流事件抽屉 -->
    <el-drawer
      v-model="eventDrawerVisible"
      :title="`追加物流事件 · ${targetTrackingNo || form.trackingNo || '运单'}`"
      size="480px"
      destroy-on-close
    >
      <div class="drawer-content">
        <el-alert
          type="info"
          :closable="false"
          show-icon
          class="mb-16"
          title="发货员追加物流事件将即时写入运单轨迹，并同步对 C 端消费者可见。"
        />

        <el-form label-position="top" @submit.prevent>
          <el-form-item label="发货单 ID" required>
            <el-input v-model="form.shipmentId" placeholder="发货单 ID" />
          </el-form-item>

          <el-form-item label="事件类型" required>
            <el-select v-model="eventForm.eventType" style="width: 100%">
              <el-option v-for="item in EVENT_TYPES" :key="item" :label="item" :value="item" />
            </el-select>
          </el-form-item>

          <el-form-item label="当前地点（可选）">
            <el-input v-model="eventForm.location" maxlength="255" placeholder="如：武汉江夏转运中心" />
          </el-form-item>

          <el-form-item label="轨迹节点描述" required>
            <el-input
              v-model="eventForm.description"
              type="textarea"
              :rows="3"
              maxlength="500"
              show-word-limit
              placeholder="对消费者可见的节点说明，如：快件已到达【武汉转运中心】，准备发往下一站"
            />
          </el-form-item>

          <el-form-item>
            <el-switch v-model="eventForm.visibleToUser" active-text="对消费者公开可见" inactive-text="仅内部可见" />
          </el-form-item>

          <el-button
            type="primary"
            style="width: 100%"
            :loading="appending"
            :disabled="!canAppendEvent"
            @click="appendRealEvent"
          >
            写入物流事件
          </el-button>

          <el-button
            class="mt-8"
            style="width: 100%"
            :loading="appendingMock"
            :disabled="!form.shipmentId.trim()"
            @click="appendMockTransit"
          >
            追加演示 TRANSIT（Mock）
          </el-button>
        </el-form>
      </div>
    </el-drawer>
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
  align-items: flex-start;
  margin-bottom: 16px;
}
.page-head h1 {
  margin: 4px 0 8px;
  font-size: 22px;
}
.page-head__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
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
.card-title {
  margin: 0;
  font-size: 16px;
  font-weight: 600;
  color: #303133;
}
.tag-picking {
  display: inline-block;
  padding: 2px 8px;
  font-size: 12px;
  font-weight: 500;
  border-radius: 4px;
  background: #e8f4ff;
  color: #409eff;
  border: 1px solid #d9ecff;
}
.notice-info {
  background: #f4f4f5;
  border-left: 3px solid #909399;
  padding: 10px 12px;
  border-radius: 0 4px 4px 0;
  font-size: 13px;
  line-height: 1.5;
  color: #606266;
}
.notice-warn {
  margin-top: 14px;
  background: #fdf6ec;
  border: 1px solid #faecd8;
  border-radius: 6px;
  padding: 10px 14px;
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  font-size: 13px;
  color: #e6a23c;
}
.notice-warn__link {
  font-weight: 600;
}
.btn-submit {
  width: 100%;
  margin-top: 6px;
}
.last-ship-box {
  background: #f0f9eb;
  border: 1px solid #e1f3d8;
  border-radius: 6px;
  padding: 12px 14px;
  font-size: 13px;
}
.last-ship-title {
  margin: 0 0 8px;
  font-size: 14px;
  color: #67c23a;
}
.last-ship-item {
  margin: 4px 0;
  color: #606266;
}
.drawer-content {
  padding: 0 4px;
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

@media (max-width: 960px) {
  .layout {
    grid-template-columns: 1fr;
  }
}
</style>
