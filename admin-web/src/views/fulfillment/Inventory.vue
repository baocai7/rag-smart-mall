<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  adminInventoryApi,
  type InventoryBalanceItem,
  type InventoryLedgerItem,
  type WarehouseItem,
} from '@/api/admin-inventory'
import { isStateConflictError, resolveApiErrorMessage } from '@/api/error-messages'

/**
 * 库存盘点调整 B11（计划 Day58：409 / version 恢复）。
 * 对接 Day28：GET /admin/warehouses、/admin/inventory、.../logs、POST .../adjustments。
 * 需 inventory:manage；调整带 Idempotency-Key 与 version 乐观锁。
 */

const PAGE_SIZE = 20

const loading = ref(false)
const adjusting = ref(false)
const logsLoading = ref(false)
const warehouses = ref<WarehouseItem[]>([])
const items = ref<InventoryBalanceItem[]>([])
const total = ref(0)
const page = ref(1)
const warehouseId = ref('')
const keyword = ref('')

const logsOpen = ref(false)
const logsTitle = ref('')
const logs = ref<InventoryLedgerItem[]>([])
const logsTotal = ref(0)
const logsPage = ref(1)
const logsInventoryId = ref('')

const adjustOpen = ref(false)
const adjustForm = reactive({
  inventoryId: '',
  productTitle: '',
  skuCode: '',
  onHand: 0,
  reserved: 0,
  available: 0,
  version: 0,
  deltaOnHand: 0,
  reason: '',
})

function asBalance(row: unknown): InventoryBalanceItem {
  return row as InventoryBalanceItem
}

function asLedger(row: unknown): InventoryLedgerItem {
  return row as InventoryLedgerItem
}

function formatTime(value: string) {
  if (!value) return '—'
  try {
    return new Date(value).toLocaleString('zh-CN', { hour12: false })
  } catch {
    return value
  }
}

async function loadWarehouses() {
  try {
    warehouses.value = await adminInventoryApi.listWarehouses()
  } catch (error) {
    warehouses.value = []
    ElMessage.error(resolveApiErrorMessage(error, '加载仓库列表失败'))
  }
}

async function load() {
  loading.value = true
  try {
    const data = await adminInventoryApi.listInventory({
      warehouseId: warehouseId.value || undefined,
      q: keyword.value.trim() || undefined,
      page: page.value,
      size: PAGE_SIZE,
    })
    items.value = data.items || []
    total.value = data.total || 0
  } catch (error) {
    items.value = []
    total.value = 0
    ElMessage.error(resolveApiErrorMessage(error, '加载库存失败'))
  } finally {
    loading.value = false
  }
}

async function openLogs(row: InventoryBalanceItem) {
  logsInventoryId.value = row.id
  logsTitle.value = `${row.sku.productTitle} · ${row.sku.code} @ ${row.warehouse.name}`
  logsPage.value = 1
  logsOpen.value = true
  await loadLogs()
}

async function loadLogs() {
  if (!logsInventoryId.value) return
  logsLoading.value = true
  try {
    const data = await adminInventoryApi.listLogs(logsInventoryId.value, logsPage.value, PAGE_SIZE)
    logs.value = data.items || []
    logsTotal.value = data.total || 0
  } catch (error) {
    logs.value = []
    logsTotal.value = 0
    ElMessage.error(resolveApiErrorMessage(error, '加载库存流水失败'))
  } finally {
    logsLoading.value = false
  }
}

function openAdjust(row: InventoryBalanceItem) {
  adjustForm.inventoryId = row.id
  adjustForm.productTitle = row.sku.productTitle
  adjustForm.skuCode = row.sku.code
  adjustForm.onHand = row.onHandQuantity
  adjustForm.reserved = row.reservedQuantity
  adjustForm.available = row.availableQuantity
  adjustForm.version = row.version
  adjustForm.deltaOnHand = 0
  adjustForm.reason = ''
  adjustOpen.value = true
}

async function refreshAdjustFormFromList() {
  const row = items.value.find((item) => item.id === adjustForm.inventoryId)
  if (!row) return
  adjustForm.onHand = row.onHandQuantity
  adjustForm.reserved = row.reservedQuantity
  adjustForm.available = row.availableQuantity
  adjustForm.version = row.version
}

async function submitAdjust() {
  if (!adjustForm.inventoryId) return
  if (!Number.isInteger(adjustForm.deltaOnHand) || adjustForm.deltaOnHand === 0) {
    ElMessage.warning('请填写非零整数增减量')
    return
  }
  const reason = adjustForm.reason.trim()
  if (!reason || reason.length > 500) {
    ElMessage.warning('调整原因必填，最多 500 字')
    return
  }
  const nextOnHand = adjustForm.onHand + adjustForm.deltaOnHand
  try {
    await ElMessageBox.confirm(
      `将 ${adjustForm.skuCode} 现存 ${adjustForm.onHand} 调整 ${adjustForm.deltaOnHand >= 0 ? '+' : ''}${adjustForm.deltaOnHand} → ${nextOnHand}（version ${adjustForm.version}）。确认提交？`,
      '确认库存调整',
      { type: 'warning', confirmButtonText: '确认调整', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  adjusting.value = true
  try {
    const result = await adminInventoryApi.adjust(adjustForm.inventoryId, {
      deltaOnHand: adjustForm.deltaOnHand,
      version: adjustForm.version,
      reason,
    })
    ElMessage.success(
      `调整成功：现存 ${result.beforeOnHand} → ${result.afterOnHand}（version ${result.version}）`,
    )
    adjustOpen.value = false
    await load()
  } catch (error) {
    ElMessage.error(resolveApiErrorMessage(error, '库存调整失败（可能 version 冲突或库存不足）'))
    await load()
    if (isStateConflictError(error) && adjustOpen.value) {
      await refreshAdjustFormFromList()
      ElMessage.info('已刷新该行现存与 version，请核对增减量后再次提交')
    }
  } finally {
    adjusting.value = false
  }
}

function search() {
  page.value = 1
  void load()
}

onMounted(async () => {
  await loadWarehouses()
  await load()
})
</script>

<template>
  <div class="inventory-page">
    <header class="page-head">
      <div>
        <p class="micro">订单履约 · B11</p>
        <h1>库存盘点调整</h1>
        <p class="caption">
          按授权仓库查看现存 / 预占 / 可售与 version；调整写 ADJUST 流水，须带原因与乐观锁。新建 SKU
          不会自动建库存行，仍需种子或本页调整。
        </p>
      </div>
      <div class="page-head__actions">
        <el-select
          v-model="warehouseId"
          clearable
          placeholder="全部仓库"
          style="width: 180px"
          @change="search"
        >
          <el-option
            v-for="wh in warehouses"
            :key="wh.id"
            :label="`${wh.name}（${wh.code}）`"
            :value="wh.id"
          />
        </el-select>
        <el-input
          v-model="keyword"
          clearable
          placeholder="SKU / 商品编号 / 标题"
          style="width: 220px"
          @keyup.enter="search"
        />
        <el-button type="primary" :loading="loading" @click="search">查询</el-button>
        <el-button :loading="loading" @click="load">刷新</el-button>
      </div>
    </header>

    <el-alert
      type="info"
      :closable="false"
      show-icon
      class="mb-16"
      title="可售量 = 现存 − 预占（服务端生成列）。调整仅改现存；负现存会被拦截。version 冲突请刷新后重试。"
    />

    <el-table v-loading="loading" :data="items" stripe empty-text="当前筛选下没有库存余额">
      <el-table-column label="商品 / SKU" min-width="220">
        <template #default="{ row }">
          <strong>{{ asBalance(row).sku.productTitle }}</strong>
          <div class="sub">{{ asBalance(row).sku.productNo }} · {{ asBalance(row).sku.code }}</div>
        </template>
      </el-table-column>
      <el-table-column label="仓库" min-width="140">
        <template #default="{ row }">
          {{ asBalance(row).warehouse.name }}
          <div class="sub">{{ asBalance(row).warehouse.code }}</div>
        </template>
      </el-table-column>
      <el-table-column label="现存" width="90" align="right">
        <template #default="{ row }">{{ asBalance(row).onHandQuantity }}</template>
      </el-table-column>
      <el-table-column label="预占" width="90" align="right">
        <template #default="{ row }">{{ asBalance(row).reservedQuantity }}</template>
      </el-table-column>
      <el-table-column label="可售" width="90" align="right">
        <template #default="{ row }">
          <strong>{{ asBalance(row).availableQuantity }}</strong>
        </template>
      </el-table-column>
      <el-table-column label="version" width="90" align="right">
        <template #default="{ row }">{{ asBalance(row).version }}</template>
      </el-table-column>
      <el-table-column label="更新时间" min-width="160">
        <template #default="{ row }">{{ formatTime(asBalance(row).updatedAt) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="180" fixed="right">
        <template #default="{ row }">
          <el-button size="small" @click="openLogs(asBalance(row))">流水</el-button>
          <el-button type="primary" size="small" @click="openAdjust(asBalance(row))">调整</el-button>
        </template>
      </el-table-column>
    </el-table>

    <div class="pager">
      <span class="caption">共 {{ total }} 条</span>
      <el-pagination
        v-model:current-page="page"
        :page-size="PAGE_SIZE"
        :total="total"
        layout="prev, pager, next"
        @current-change="load"
      />
    </div>

    <el-drawer v-model="logsOpen" :title="logsTitle" size="560px" destroy-on-close>
      <el-table v-loading="logsLoading" :data="logs" size="small" empty-text="暂无流水">
        <el-table-column label="类型" width="100">
          <template #default="{ row }">{{ asLedger(row).businessType }}</template>
        </el-table-column>
        <el-table-column label="Δ现存" width="80" align="right">
          <template #default="{ row }">{{ asLedger(row).deltaOnHand }}</template>
        </el-table-column>
        <el-table-column label="Δ预占" width="80" align="right">
          <template #default="{ row }">{{ asLedger(row).deltaReserved }}</template>
        </el-table-column>
        <el-table-column label="现存后" width="80" align="right">
          <template #default="{ row }">{{ asLedger(row).afterOnHand }}</template>
        </el-table-column>
        <el-table-column label="原因" min-width="120" show-overflow-tooltip>
          <template #default="{ row }">{{ asLedger(row).reason || '—' }}</template>
        </el-table-column>
        <el-table-column label="时间" min-width="150">
          <template #default="{ row }">{{ formatTime(asLedger(row).createdAt) }}</template>
        </el-table-column>
      </el-table>
      <div class="pager">
        <span class="caption">共 {{ logsTotal }} 条</span>
        <el-pagination
          v-model:current-page="logsPage"
          :page-size="PAGE_SIZE"
          :total="logsTotal"
          layout="prev, pager, next"
          small
          @current-change="loadLogs"
        />
      </div>
    </el-drawer>

    <el-dialog v-model="adjustOpen" title="调整现存库存" width="480px" destroy-on-close>
      <el-alert
        type="warning"
        :closable="false"
        class="mb-16"
        :title="`${adjustForm.productTitle} · ${adjustForm.skuCode}`"
        :description="`当前现存 ${adjustForm.onHand} / 预占 ${adjustForm.reserved} / 可售 ${adjustForm.available} · version ${adjustForm.version}`"
      />
      <el-form label-position="top" @submit.prevent>
        <el-form-item label="现存增减量（可正可负）" required>
          <el-input-number v-model="adjustForm.deltaOnHand" :step="1" />
        </el-form-item>
        <el-form-item label="调整原因" required>
          <el-input
            v-model="adjustForm.reason"
            type="textarea"
            :rows="3"
            maxlength="500"
            show-word-limit
            placeholder="例如：盘点盈余 / 破损报废"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="adjustOpen = false">取消</el-button>
        <el-button type="primary" :loading="adjusting" @click="submitAdjust">确认调整</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.inventory-page {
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
  gap: 10px;
  align-items: center;
  justify-content: flex-end;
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
