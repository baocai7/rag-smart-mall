<script setup lang="ts">
/** 履约演示队列，当前 fulfillment API 使用本地订单库并可能补充示例订单；不访问真实仓库或承运商。 */
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import AdminPageHeader from '@/components/admin/AdminPageHeader.vue'
import PageLoading from '@/components/common/PageLoading.vue'
import EmptyState from '@/components/common/EmptyState.vue'
import { listFulfillmentQueue, shipOrder, startPicking } from '@/api/fulfillment'
import type { Order } from '@/types/commerce'
import { ORDER_STATUS_LABEL } from '@/types/commerce'
import { CARRIERS, PRIORITY_LABEL } from '@/types/fulfillment'

const loading = ref(true)
const busyId = ref('')
const items = ref<Order[]>([])
const filters = reactive({
  q: '',
  warehouse: '',
  priority: '',
})

const shipOpen = ref(false)
const shipBusy = ref(false)
const shipTarget = ref<Order | null>(null)
const shipForm = reactive({
  company: CARRIERS[0] as string,
  trackingNo: '',
  picked: false,
})

async function load() {
  loading.value = true
  try {
    items.value = await listFulfillmentQueue({
      q: filters.q,
      warehouse: filters.warehouse || undefined,
      priority: filters.priority || undefined,
    })
  } finally {
    loading.value = false
  }
}

function maskPhone(phone: string) {
  if (phone.includes('*')) return phone
  return phone.replace(/(\d{3})\d{4}(\d{4})/, '$1****$2')
}

function priorityTone(p?: string) {
  if (p === 'HIGH') return 'status-tag--danger'
  if (p === 'LOW') return 'status-tag--muted'
  return 'status-tag--warning'
}

async function onPick(row: Order | Record<string, unknown>) {
  const order = row as Order
  busyId.value = order.id
  try {
    await startPicking(order.id)
    ElMessage.success('已进入拣货')
    await load()
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '操作失败')
  } finally {
    busyId.value = ''
  }
}

/** 打开弹窗并生成时间戳形式的演示运单号；这不是承运商分配的真实运单。 */
function openShip(row: Order | Record<string, unknown>) {
  const order = row as Order
  shipTarget.value = order
  shipForm.company = CARRIERS[0]
  shipForm.trackingNo = `YT${Date.now().toString().slice(-10)}`
  shipForm.picked = order.status === 'PICKING'
  shipOpen.value = true
}

/** 先校验拣货确认与物流字段；PAID 订单先转拣货再发货，两步调用并非页面级原子事务。 */
async function submitShip() {
  if (!shipTarget.value) return
  if (!shipForm.picked) {
    ElMessage.warning('请先确认拣货完成')
    return
  }
  if (!shipForm.company.trim() || !shipForm.trackingNo.trim()) {
    ElMessage.warning('请填写物流公司与单号')
    return
  }
  shipBusy.value = true
  try {
    if (shipTarget.value.status === 'PAID') {
      await startPicking(shipTarget.value.id)
    }
    await shipOrder(shipTarget.value.id, {
      company: shipForm.company,
      trackingNo: shipForm.trackingNo,
    })
    ElMessage.success('发货成功，订单已变为 SHIPPED')
    shipOpen.value = false
    await load()
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '发货失败')
  } finally {
    shipBusy.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="page">
    <AdminPageHeader
      page-id="B09 / B10"
      title="待履约队列"
      description="展示已支付/拣货中订单。收货信息已脱敏。发货录入承运商与单号后进入 SHIPPED。"
    >
      <template #actions>
        <el-button @click="load">刷新</el-button>
      </template>
    </AdminPageHeader>

    <div class="filters">
      <el-input
        v-model="filters.q"
        clearable
        placeholder="订单号 / 收件人"
        style="width: 200px"
        @keyup.enter="load"
      />
      <el-select v-model="filters.warehouse" clearable placeholder="仓库" style="width: 140px">
        <el-option label="华东一仓" value="华东一仓" />
        <el-option label="华南二仓" value="华南二仓" />
      </el-select>
      <el-select v-model="filters.priority" clearable placeholder="优先级" style="width: 120px">
        <el-option label="高" value="HIGH" />
        <el-option label="普通" value="NORMAL" />
        <el-option label="低" value="LOW" />
      </el-select>
      <el-button class="btn-brand" @click="load">查询</el-button>
    </div>

    <PageLoading v-if="loading" text="加载履约队列…" />
    <EmptyState
      v-else-if="!items.length"
      title="当前无待履约订单"
      description="前台完成支付后会出现在此；也可刷新以加载演示种子单。"
      action-text="刷新"
      @action="load"
    />
    <div v-else class="panel">
      <el-table :data="items">
        <el-table-column label="订单" min-width="160">
          <template #default="{ row }">
            <strong>{{ row.orderNo }}</strong>
            <p class="mono">{{ row.id }}</p>
          </template>
        </el-table-column>
        <el-table-column label="支付时间" width="160">
          <template #default="{ row }">
            <span class="mono">
              {{ new Date(row.paidAt || row.createdAt).toLocaleString('zh-CN') }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="仓库" width="100">
          <template #default="{ row }">{{ row.warehouse || '华东一仓' }}</template>
        </el-table-column>
        <el-table-column label="优先级" width="90">
          <template #default="{ row }">
            <span class="status-tag" :class="priorityTone(row.priority)">
              {{ PRIORITY_LABEL[(row.priority || 'NORMAL') as keyof typeof PRIORITY_LABEL] }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="收货（脱敏）" min-width="180">
          <template #default="{ row }">
            <div>
              {{ row.addressSnapshot.receiver }} · {{ maskPhone(row.addressSnapshot.phone) }}
            </div>
            <p class="typo-caption">
              {{ row.addressSnapshot.province }}{{ row.addressSnapshot.city
              }}{{ row.addressSnapshot.district }}
            </p>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <span class="status-tag status-tag--info">
              {{ ORDER_STATUS_LABEL[row.status as keyof typeof ORDER_STATUS_LABEL] }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="金额" width="100">
          <template #default="{ row }">
            <span class="mono">¥{{ row.payAmount }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="180" fixed="right">
          <template #default="{ row }">
            <el-button
              v-if="row.status === 'PAID'"
              text
              type="primary"
              :loading="busyId === row.id"
              @click="onPick(row)"
            >
              进入拣货
            </el-button>
            <el-button text type="primary" @click="openShip(row)">发货</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-drawer v-model="shipOpen" title="B10 发货录入" size="420px">
      <template v-if="shipTarget">
        <p class="typo-caption">订单 {{ shipTarget.orderNo }}</p>
        <ul class="items">
          <li v-for="it in shipTarget.items" :key="it.skuId">
            {{ it.title }} × {{ it.quantity }}
            <span class="typo-caption">{{ it.specsText }}</span>
          </li>
        </ul>
        <el-form label-position="top" @submit.prevent>
          <el-form-item>
            <el-checkbox v-model="shipForm.picked">已完成拣货确认</el-checkbox>
          </el-form-item>
          <el-form-item label="物流公司" required>
            <el-select v-model="shipForm.company" style="width: 100%">
              <el-option v-for="c in CARRIERS" :key="c" :label="c" :value="c" />
            </el-select>
          </el-form-item>
          <el-form-item label="物流单号" required>
            <el-input v-model="shipForm.trackingNo" />
          </el-form-item>
          <el-button class="btn-action" style="width: 100%" :loading="shipBusy" @click="submitShip">
            提交发货
          </el-button>
        </el-form>
      </template>
    </el-drawer>
  </div>
</template>

<style scoped>
.filters {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-bottom: 14px;
  padding: 14px;
  background: var(--bg-surface);
  border: 1px solid var(--border);
  border-radius: 10px;
}

.panel {
  background: var(--bg-surface);
  border: 1px solid var(--border);
  border-radius: 10px;
  padding: 8px;
}

.mono {
  font-family: var(--font-mono);
  font-size: 11px;
  color: var(--ink-secondary);
}

p {
  margin: 2px 0 0;
}

.items {
  margin: 12px 0 18px;
  padding-left: 18px;
  color: var(--ink-secondary);
  font-size: 13px;
}

.items li {
  margin-bottom: 6px;
}
</style>
