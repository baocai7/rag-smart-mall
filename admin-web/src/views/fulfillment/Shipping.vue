<script setup lang="ts">
import '@/styles/functional-pages.scss'
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Icon } from '@iconify/vue'
import AdminPagination from '@/components/common/AdminPagination.vue'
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
 * 页面同时保留演示发货单与接口发货分支；本地成功提示不代表库存实际已扣减。
 * 近期事件含静态示例，真实发货与节点追加结果仍须由接口确认。
 */

const EVENT_TYPES: { value: AppendShipmentEventPayload['eventType']; label: string; desc: string }[] = [
  { value: 'PICKED', label: '已揽收 (PICKED)', desc: '仓库打包完成，快递员已揽件扫描' },
  { value: 'SHIPPED', label: '已出库 (SHIPPED)', desc: '包裹离开分拨中心，发往干线中转' },
  { value: 'TRANSIT', label: '运输中 (TRANSIT)', desc: '快件到达转运中心或下一站点分拣中' },
  { value: 'DELIVERED', label: '已签收 (DELIVERED)', desc: '快件已送达收件人或由驿站代签收' },
  { value: 'EXCEPTION', label: '派送异常 (EXCEPTION)', desc: '地址不详、收件人电话关机或改期派送' },
]

const route = useRoute()
const router = useRouter()

const shipping = ref(false)
const appending = ref(false)
const appendingMock = ref(false)
const lastShip = ref<FulfillmentShipResult | null>(null)
const lastEvent = ref<ShipmentEventResult | null>(null)

// 近期运单事件列表
const waybillEvents = ref<WaybillEventItem[]>([...PROTOTYPE_WAYBILL_EVENTS])
const waybillPage = ref(1)
const waybillPageSize = ref(10)
const pagedWaybillEvents = computed(() => {
  const start = (waybillPage.value - 1) * waybillPageSize.value
  return waybillEvents.value.slice(start, start + waybillPageSize.value)
})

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
  if (status === 'EXCEPTION') return '派件异常'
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

// 仅生成本地仿真号码，不能据此认定承运商已揽收或分配运单。
function generateRandomTrackingNo() {
  const prefix = form.carrierCode === 'SF' ? 'SF' : form.carrierCode === 'JD' ? 'JD' : form.carrierCode === 'YT' ? 'YT' : 'ZT'
  form.trackingNo = `${prefix}${Date.now().toString().slice(-8)}${Math.floor(Math.random() * 90 + 10)}`
  ElMessage.info(`已自动生成 ${carrierName.value} 仿真运单号：${form.trackingNo}`)
}

// 发货上下文优先取路由，其次取本地待发货记录，均缺失时使用演示发货单。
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

  // 原型保底数据填充
  applyContext(PROTOTYPE_DEMO_SHIPMENT)
}

// 演示发货单走本地构造响应；其他单据调用接口并携带版本，成功后更新页面上下文。
async function ship() {
  if (!canShip.value) return
  const curOrderNo = form.orderNo || PROTOTYPE_DEMO_SHIPMENT.orderNo

  try {
    await ElMessageBox.confirm(
      `确认对订单【${curOrderNo}】办理发货出库？\n\n• 承运物流：${carrierName.value}\n• 运单单号：${form.trackingNo.trim()}\n• 执行动作：订单流转为 SHIPPED，并同步扣减关联 SKU 实物库存`,
      '确认发货出库',
      {
        type: 'warning',
        confirmButtonText: '立即发货出库',
        cancelButtonText: '返回核对',
        confirmButtonClass: 'el-button--primary',
      },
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
        orderNo: curOrderNo,
        orderId: form.orderId,
        carrierCode: form.carrierCode,
        carrierName: carrierName.value.replace(/快递|速运|物流/, ''),
        latestEvent: '包裹已出库并交由快递承运商揽收扫描',
        eventTime: '刚刚',
        status: 'TRANSIT',
      })

      ElMessage.success(`订单【${curOrderNo}】已完成发货！运单号【${mockResult.trackingNo}】，实物库存已扣减`)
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

      ElMessage.success(`订单发货成功！运单号【${result.trackingNo}】，订单状态已流转为 SHIPPED`)
    }

    if (!eventForm.description.trim()) {
      eventForm.description = `已交运 ${carrierName.value} ${form.trackingNo.trim()}`
    }
  } catch (error) {
    ElMessage.error(resolveApiErrorMessage(error, '发货失败'))
    if (isStateConflictError(error)) {
      ElMessage.warning('该发货单已被其他员工发货处理或版本冲突，请核对队列状态')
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
    eventForm.description = `到达 ${row.carrierName} 分拨转运中心，快件正发往下一分拨网点`
  } else {
    targetTrackingNo.value = form.trackingNo || '当前运单'
  }
  eventDrawerVisible.value = true
}

// 虽名为 Real，演示发货单仍只更新本地事件；真实分支才调用追加接口。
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
        location: eventForm.location.trim() || '武汉江夏转运中心',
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

      ElMessage.success(`物流节点【${mockEvent.eventType}】写入成功！C 端买家端已同步可见`)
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
          ? `该节点已存在（幂等回放成功）`
          : `物流节点已写入：${result.eventType}，买家端可见=${result.visibleToUser}`,
      )
      eventDrawerVisible.value = false
    }
  } catch (error) {
    ElMessage.error(resolveApiErrorMessage(error, '追加物流事件失败'))
  } finally {
    appending.value = false
  }
}

// 这里会调用服务端 Mock 节点接口，并非纯本地预览；权限和持久化结果以服务端为准。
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
      location: '武汉光谷转运枢纽',
      description: '快件正在分拣装车，发往目的地配送站',
      visibleToUser: true,
    })
    lastEvent.value = result
    ElMessage.success('已生成 Mock 运输中节点（需 PLATFORM_ADMIN 权限）')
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
  <div data-functional-page="Shipping" class="admin-page shipping-page">
    <!-- 统一标准顶栏 -->
    <div class="admin-top">
      <div>
        <h1 class="h1">发货与物流作业</h1>
        <p class="caption">
          支持订单配货拣选后的出库发货、关联运单流转扣库与全链路物流轨迹节点回放。
        </p>
      </div>
      <div class="admin-top__actions">
        <button
          type="button"
          class="btn btn--ghost"
          @click="router.push('/fulfillment/queue')"
        >
          <Icon icon="solar:arrow-left-linear" width="16" />
          <span>返回待履约队列</span>
        </button>
        <button
          type="button"
          class="btn btn--ghost"
          @click="router.push('/fulfillment/exceptions')"
        >
          <Icon icon="solar:danger-triangle-bold" width="16" style="color: #ef4444" />
          <span>异常订单处理</span>
        </button>
      </div>
    </div>

    <!-- 左右分栏布局 -->
    <div class="shipping-grid">
      <!-- 左列：发货作业表单卡片 -->
      <section class="card panel form-panel">
        <div class="panel-header">
          <div class="header-title-box">
            <Icon icon="solar:box-bold-duotone" width="22" class="header-icon" />
            <h3 class="panel-title">订单出库打单</h3>
          </div>
          <span class="picking-badge">
            <span class="pulse-dot"></span>
            <span>待出库 · PICKING</span>
          </span>
        </div>

        <div class="notice-card mb-16">
          <Icon icon="solar:shield-check-bold" width="18" class="notice-icon" />
          <div class="notice-content">
            <strong>订单编号：{{ form.orderNo || PROTOTYPE_DEMO_SHIPMENT.orderNo }}</strong>
            <p>确认发货后单据状态将变更至 SHIPPED，自动扣减仓库对应 SKU 实物库存，操作全量记入审计日志。</p>
          </div>
        </div>

        <el-form label-position="top" @submit.prevent class="shipping-form">
          <el-form-item label="承运物流商" required>
            <div class="carrier-chips">
              <div
                v-for="item in CARRIERS"
                :key="item.code"
                class="carrier-chip"
                :class="{ active: form.carrierCode === item.code }"
                @click="form.carrierCode = item.code"
              >
                <Icon
                  :icon="item.code === 'SF' ? 'solar:box-minimalistic-bold' : item.code === 'JD' ? 'solar:delivery-bold' : 'solar:tram-bold'"
                  width="16"
                />
                <span>{{ item.name }}</span>
              </div>
            </div>
          </el-form-item>

          <el-form-item label="物流运单号" required>
            <div class="tracking-input-wrap">
              <el-input
                v-model="form.trackingNo"
                placeholder="请输入快递运单号，如 SF1024888666"
                maxlength="64"
                clearable
              >
                <template #prefix>
                  <Icon icon="solar:hashtag-square-linear" width="16" style="color: #94a3b8" />
                </template>
              </el-input>
              <button
                type="button"
                class="btn-gen-no"
                title="随机生成仿真测试单号"
                @click="generateRandomTrackingNo"
              >
                <Icon icon="solar:magic-stick-3-bold-duotone" width="14" />
                <span>生成单号</span>
              </button>
            </div>
          </el-form-item>

          <div class="grid-2">
            <el-form-item label="发货单 ID">
              <el-input v-model="form.shipmentId" placeholder="从队列领取后自动填入" />
            </el-form-item>
            <el-form-item label="单据乐观锁版本">
              <el-input v-model.number="form.shipmentVersion" disabled>
                <template #prefix>
                  <span style="font-size: 11px; color: #94a3b8">v</span>
                </template>
              </el-input>
            </el-form-item>
          </div>

          <el-form-item label="发货作业备注">
            <el-input
              v-model="form.remark"
              placeholder="选填，如优先配送、生鲜保温、贵重物品保价"
              maxlength="128"
            />
          </el-form-item>

          <button
            type="button"
            class="btn-submit-ship"
            :disabled="!canShip || shipping"
            @click="ship"
          >
            <Icon icon="solar:delivery-bold" width="18" />
            <span>{{ shipping ? '发货出库中...' : '确认办理发货出库' }}</span>
          </button>
        </el-form>

        <!-- 最新发货凭据快照 -->
        <div v-if="lastShip" class="ship-credential-card mt-16">
          <div class="cred-header">
            <Icon icon="solar:check-circle-bold" width="18" class="cred-icon" />
            <strong>出库凭据已生成</strong>
          </div>
          <div class="cred-grid">
            <div class="cred-item">
              <span class="cred-label">承运快递：</span>
              <span class="cred-value">{{ lastShip.carrierName }}</span>
            </div>
            <div class="cred-item">
              <span class="cred-label">运单号：</span>
              <strong class="cred-value cred-highlight">{{ lastShip.trackingNo }}</strong>
            </div>
            <div class="cred-item">
              <span class="cred-label">单据状态：</span>
              <span class="tag-status-success">{{ lastShip.orderStatus }}</span>
            </div>
            <div class="cred-item">
              <span class="cred-label">库存扣减：</span>
              <span class="cred-value">{{ lastShip.inventoryChanges.length }} 条 SKU 扣减入账</span>
            </div>
          </div>
        </div>
      </section>

      <!-- 右列：近期运单流转轨迹 -->
      <section class="card panel events-panel">
        <div class="panel-header">
          <div class="header-title-box">
            <Icon icon="solar:map-point-wave-bold-duotone" width="22" class="header-icon" />
            <h3 class="panel-title">近期运单物流轨迹</h3>
          </div>
          <button
            type="button"
            class="btn btn--primary btn--sm"
            @click="openAppendEvent(null)"
          >
            <Icon icon="solar:add-circle-linear" width="15" />
            <span>追加物流事件</span>
          </button>
        </div>

        <el-table :data="pagedWaybillEvents" stripe style="width: 100%">
          <el-table-column label="运单号" min-width="150">
            <template #default="{ row }">
              <div class="tracking-cell">
                <strong class="tracking-text">{{ asWaybill(row).trackingNo }}</strong>
                <span class="carrier-badge">{{ asWaybill(row).carrierName }}</span>
              </div>
            </template>
          </el-table-column>

          <el-table-column label="关联订单" min-width="140" prop="orderNo" />

          <el-table-column label="最新物流动态" min-width="220" show-overflow-tooltip>
            <template #default="{ row }">
              <div class="event-text">
                <span class="event-desc">{{ asWaybill(row).latestEvent }}</span>
                <span class="event-time">{{ asWaybill(row).eventTime }}</span>
              </div>
            </template>
          </el-table-column>

          <el-table-column label="物流状态" width="105" align="center">
            <template #default="{ row }">
              <el-tag size="small" :type="statusTagType(asWaybill(row).status)">
                {{ statusLabel(asWaybill(row).status) }}
              </el-tag>
            </template>
          </el-table-column>

          <el-table-column label="操作" width="90" fixed="right" align="center">
            <template #default="{ row }">
              <button
                type="button"
                class="btn-table-action"
                @click="openAppendEvent(asWaybill(row))"
              >
                追加节点
              </button>
            </template>
          </el-table-column>
        </el-table>

        <div v-if="waybillEvents.length > 5" class="mt-8">
          <AdminPagination
            v-model:page="waybillPage"
            v-model:page-size="waybillPageSize"
            :page-sizes="[5, 10, 20]"
            :total="waybillEvents.length"
            unit-name="条运单"
            :small="true"
          />
        </div>

        <!-- 异常订单预警提示 -->
        <div class="warn-banner mt-16">
          <div class="warn-banner-body">
            <Icon icon="solar:danger-bold" width="20" class="warn-icon" />
            <div class="warn-text">
              <strong>派送异常预警：</strong>运单【JD7712000119】连续 2 次派送失败，已触发自动创建异常工单。
            </div>
          </div>
          <button
            type="button"
            class="btn-warn-action"
            @click="router.push('/fulfillment/exceptions?trackingNo=JD7712000119')"
          >
            <span>立即处理</span>
            <Icon icon="solar:arrow-right-linear" width="14" />
          </button>
        </div>
      </section>
    </div>

    <!-- 追加物流事件抽屉 -->
    <el-drawer data-functional-overlay="Shipping"
      v-model="eventDrawerVisible"
      :title="`追加物流事件节点 · ${targetTrackingNo || form.trackingNo || '运单'}`"
      size="500px"
      destroy-on-close
    >
      <div class="drawer-body">
        <div class="drawer-notice mb-16">
          <Icon icon="solar:info-circle-bold" width="18" class="info-icon" />
          <span>客服或发货员追加的物流事件将即时写入运单轨迹，并同步向 C 端买家公示。</span>
        </div>

        <el-form label-position="top" @submit.prevent>
          <el-form-item label="发货单 ID" required>
            <el-input v-model="form.shipmentId" placeholder="发货单 ID" />
          </el-form-item>

          <el-form-item label="事件类型" required>
            <el-select v-model="eventForm.eventType" style="width: 100%">
              <el-option
                v-for="item in EVENT_TYPES"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              >
                <div style="display: flex; justify-content: space-between; align-items: center">
                  <span>{{ item.label }}</span>
                  <span style="font-size: 11px; color: #94a3b8">{{ item.desc }}</span>
                </div>
              </el-option>
            </el-select>
          </el-form-item>

          <el-form-item label="当前地点（分拨枢纽/网点）">
            <el-input
              v-model="eventForm.location"
              maxlength="255"
              placeholder="例如：武汉江夏区金桥转运中心"
            />
          </el-form-item>

          <el-form-item label="轨迹节点描述" required>
            <el-input
              v-model="eventForm.description"
              type="textarea"
              :rows="3"
              maxlength="500"
              show-word-limit
              placeholder="对消费者可见的节点说明，例如：快件已到达【武汉转运中心】，正在分拣准备发往下一站"
            />
          </el-form-item>

          <el-form-item>
            <el-switch
              v-model="eventForm.visibleToUser"
              active-text="对消费者公开可见"
              inactive-text="仅内部操作流转可见"
            />
          </el-form-item>

          <div class="drawer-actions">
            <button
              type="button"
              class="btn-primary-block"
              :disabled="!canAppendEvent || appending"
              @click="appendRealEvent"
            >
              <Icon icon="solar:check-circle-bold" width="16" />
              <span>{{ appending ? '正在写入...' : '正式写入物流节点' }}</span>
            </button>

            <button
              type="button"
              class="btn-ghost-block"
              :disabled="!form.shipmentId.trim() || appendingMock"
              @click="appendMockTransit"
            >
              <Icon icon="solar:test-tube-minimalistic-bold-duotone" width="16" />
              <span>追加仿真 TRANSIT（Mock）</span>
            </button>
          </div>
        </el-form>
      </div>
    </el-drawer>
  </div>
</template>

<style scoped>
.shipping-page {
  padding: 8px 4px 24px;
}
.mb-16 {
  margin-bottom: 16px;
}
.mt-16 {
  margin-top: 16px;
}

.shipping-grid {
  display: grid;
  grid-template-columns: minmax(360px, 460px) 1fr;
  gap: 18px;
}

.panel-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 16px;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--border-color, #e2e8f0);
}
.header-title-box {
  display: flex;
  align-items: center;
  gap: 8px;
}
.header-icon {
  color: var(--primary, #2563eb);
}
.panel-title {
  margin: 0;
  font-size: 16px;
  font-weight: 600;
  color: var(--ink, #0f172a);
}

.picking-badge {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 3px 10px;
  border-radius: 20px;
  background: var(--bg);
  color: #1d4ed8;
  border: 1px solid #bfdbfe;
  font-size: 12px;
  font-weight: 500;
}
.pulse-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #3b82f6;
  animation: pulse-ring 1.8s infinite;
}
@keyframes pulse-ring {
  0% { transform: scale(0.95); box-shadow: 0 0 0 0 rgba(59, 130, 246, 0.7); }
  70% { transform: scale(1); box-shadow: 0 0 0 6px rgba(59, 130, 246, 0); }
  100% { transform: scale(0.95); box-shadow: 0 0 0 0 rgba(59, 130, 246, 0); }
}

.notice-card {
  display: flex;
  gap: 10px;
  align-items: flex-start;
  background: var(--bg);
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  padding: 12px 14px;
}
.notice-icon {
  color: var(--primary, #2563eb);
  flex-shrink: 0;
  margin-top: 2px;
}
.notice-content strong {
  display: block;
  font-size: 13px;
  color: var(--ink, #0f172a);
  margin-bottom: 2px;
}
.notice-content p {
  margin: 0;
  font-size: 12px;
  color: var(--ink-2);
  line-height: 1.4;
}

/* 快递商卡片单选 */
.carrier-chips {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 8px;
  width: 100%;
}
.carrier-chip {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 4px;
  padding: 10px 4px;
  border-radius: 8px;
  border: 1px solid var(--border-color, #e2e8f0);
  background: var(--surface);
  cursor: pointer;
  transition: all 0.2s ease;
  font-size: 12px;
  font-weight: 500;
  color: var(--ink);
}
.carrier-chip:hover {
  border-color: var(--primary, #2563eb);
  color: var(--primary, #2563eb);
}
.carrier-chip.active {
  border-color: var(--primary, #2563eb);
  background: var(--bg);
  color: var(--primary, #2563eb);
  font-weight: 600;
  box-shadow: 0 0 0 1px var(--primary, #2563eb);
}

.tracking-input-wrap {
  display: flex;
  gap: 8px;
  width: 100%;
}
.btn-gen-no {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  white-space: nowrap;
  padding: 0 12px;
  font-size: 12px;
  font-weight: 500;
  border-radius: 6px;
  border: 1px solid #e2e8f0;
  background: var(--bg);
  color: var(--ink);
  cursor: pointer;
  transition: all 0.2s ease;
}
.btn-gen-no:hover {
  background: var(--bg);
  border-color: var(--line);
}

.grid-2 {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}

.btn-submit-ship {
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  padding: 12px;
  font-size: 14px;
  font-weight: 600;
  border-radius: 8px;
  border: none;
  background: var(--primary, #2563eb);
  color: var(--on-accent-ink);
  cursor: pointer;
  box-shadow: 0 4px 12px rgba(37, 99, 235, 0.25);
  transition: all 0.2s ease;
}
.btn-submit-ship:hover:not(:disabled) {
  background: #1d4ed8;
  transform: translateY(-1px);
}
.btn-submit-ship:disabled {
  opacity: 0.5;
  cursor: not-allowed;
  box-shadow: none;
}

/* 发货凭据卡片 */
.ship-credential-card {
  background: var(--bg);
  border: 1px solid #bbf7d0;
  border-radius: 8px;
  padding: 14px 16px;
}
.cred-header {
  display: flex;
  align-items: center;
  gap: 6px;
  color: #15803d;
  font-size: 14px;
  margin-bottom: 10px;
}
.cred-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
  font-size: 12px;
}
.cred-item {
  display: flex;
  align-items: center;
}
.cred-label {
  color: var(--ink-2);
}
.cred-value {
  color: var(--ink);
}
.cred-highlight {
  color: #15803d;
  font-family: monospace;
}
.tag-status-success {
  display: inline-block;
  padding: 1px 6px;
  border-radius: 4px;
  background: var(--bg);
  color: #15803d;
  font-size: 11px;
  font-weight: 600;
}

/* 运单列表细化 */
.tracking-cell {
  display: flex;
  align-items: center;
  gap: 6px;
}
.tracking-text {
  font-family: monospace;
  font-size: 13px;
  color: var(--ink, #0f172a);
}
.carrier-badge {
  font-size: 11px;
  padding: 1px 6px;
  border-radius: 4px;
  background: var(--bg);
  color: var(--ink);
}
.event-text {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.event-desc {
  font-size: 13px;
  color: var(--ink, #1e293b);
}
.event-time {
  font-size: 11px;
  color: var(--ink-2);
}

.btn-table-action {
  background: transparent;
  border: none;
  color: var(--primary, #2563eb);
  font-size: 12px;
  cursor: pointer;
  padding: 4px 8px;
  border-radius: 4px;
  transition: background 0.2s;
}
.btn-table-action:hover {
  background: var(--bg);
}

/* 异常订单提醒条 */
.warn-banner {
  display: flex;
  justify-content: space-between;
  align-items: center;
  background: var(--bg);
  border: 1px solid #fecaca;
  border-radius: 8px;
  padding: 12px 16px;
  gap: 12px;
}
.warn-banner-body {
  display: flex;
  align-items: center;
  gap: 10px;
}
.warn-icon {
  color: #dc2626;
  flex-shrink: 0;
}
.warn-text {
  font-size: 13px;
  color: #991b1b;
}
.btn-warn-action {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  background: #dc2626;
  color: var(--on-accent-ink);
  border: none;
  padding: 6px 14px;
  border-radius: 6px;
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  white-space: nowrap;
  transition: background 0.2s;
}
.btn-warn-action:hover {
  background: #b91c1c;
}

/* 抽屉样式 */
.drawer-body {
  padding: 0 4px;
}
.drawer-notice {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  padding: 10px 12px;
  background: var(--bg);
  border: 1px solid #bfdbfe;
  border-radius: 6px;
  font-size: 12px;
  color: #1e40af;
}
.info-icon {
  flex-shrink: 0;
  margin-top: 1px;
}
.drawer-actions {
  display: flex;
  flex-direction: column;
  gap: 10px;
  margin-top: 20px;
}
.btn-primary-block {
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  padding: 11px;
  background: var(--primary, #2563eb);
  color: var(--on-accent-ink);
  border: none;
  border-radius: 6px;
  font-size: 14px;
  font-weight: 600;
  cursor: pointer;
  transition: background 0.2s;
}
.btn-primary-block:hover:not(:disabled) {
  background: #1d4ed8;
}
.btn-primary-block:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}
.btn-ghost-block {
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  padding: 10px;
  background: var(--bg);
  color: var(--ink);
  border: 1px solid #cbd5e1;
  border-radius: 6px;
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;
  transition: all 0.2s;
}
.btn-ghost-block:hover:not(:disabled) {
  background: var(--bg);
}
.btn-ghost-block:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

@media (max-width: 980px) {
  .shipping-grid {
    grid-template-columns: 1fr;
  }
}
</style>
