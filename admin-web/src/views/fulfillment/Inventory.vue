<script setup lang="ts">
import '@/styles/functional-pages.scss'
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Icon } from '@iconify/vue'
import AdminPagination from '@/components/common/AdminPagination.vue'
import {
  adminInventoryApi,
  type InventoryBalanceItem,
  type InventoryLedgerItem,
  type WarehouseItem,
} from '@/api/admin-inventory'
import { isStateConflictError, resolveApiErrorMessage } from '@/api/error-messages'

/**
 * 库存盘点调整 B11（对齐 mall-ui-prototype/admin/inventory.html）。
 * 对接 Day28：GET /admin/warehouses、/admin/inventory、.../logs、POST .../adjustments。
 * 需 inventory:manage；调整带 Idempotency-Key 与 version 乐观锁。
 */

const pageSize = ref(20)
const LOGS_PAGE_SIZE = 20
const router = useRouter()

const loading = ref(false)
const adjusting = ref(false)
const logsLoading = ref(false)
const warehousesLoading = ref(false)
const warehousesError = ref('')
const inventoryError = ref('')
const inventoryLoaded = ref(false)
const logsError = ref('')
// 列表与流水各用请求序号丢弃过期结果；这不是取消网络请求或取消服务端操作。
let inventoryRequest = 0
let logsRequest = 0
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

const ADJUST_TYPES = [
  { value: 'COUNT_INCREASE', label: '盘点增加 (+)', sign: 1, defaultReason: '月度定期盘点差异（盘盈入库）' },
  { value: 'COUNT_DECREASE', label: '盘点减少 (-)', sign: -1, defaultReason: '月度定期盘点差异（盘亏核减）' },
  { value: 'DAMAGE', label: '损耗登记 (-)', sign: -1, defaultReason: '仓库搬运破损 / 质检不合格报废' },
  { value: 'RETURN_INBOUND', label: '退货入库 (+)', sign: 1, defaultReason: '售后退货质检合格二次上架' },
  { value: 'CUSTOM', label: '自定义增减', sign: 0, defaultReason: '' },
] as const

type AdjustType = typeof ADJUST_TYPES[number]['value']

const adjustType = ref<AdjustType>('COUNT_INCREASE')
const adjustAmount = ref<number>(1)
const adjustCustomDelta = ref<number>(0)

const adjustForm = reactive({
  inventoryId: '',
  productTitle: '',
  skuCode: '',
  onHand: 0,
  reserved: 0,
  available: 0,
  version: 0,
  reason: '',
})

const QUICK_REASONS = [
  '月度例行盘盈',
  '月度例行盘亏',
  '仓储破损报废',
  '退货质检二次入库',
  '样品展厅领用核销',
  '跨库调拨差额调平',
]

// 只累计本组件存活期间得到成功响应的调整次数，不是今日全库流水总数。
const confirmedAdjustCount = ref(0)

const currentWarehouseName = computed(() => {
  if (!warehouseId.value) {
    return '全部授权仓库'
  }
  const found = warehouses.value.find((w) => w.id === warehouseId.value)
  return found ? found.name : '所选仓库'
})

// 预警数量只统计当前已加载页中可用数量不超过 5 的行，不是跨页仓库汇总。
const warningCount = computed(() => {
  return items.value.filter((i) => i.availableQuantity <= 5).length
})

// 只有库存列表成功加载后才展示服务端 total；未读取或读取失败显示未知占位。
const skuTotalCount = computed(() => inventoryLoaded.value ? total.value : '—')

const computedDelta = computed<number>(() => {
  if (adjustType.value === 'CUSTOM') {
    return adjustCustomDelta.value
  }
  const typeConfig = ADJUST_TYPES.find((t) => t.value === adjustType.value)
  const sign = typeConfig ? typeConfig.sign : 1
  return sign * Math.abs(adjustAmount.value || 0)
})

// 基于打开调整时的数量做本地预估；提交仍携带版本，实际变更以服务端响应为准。
const estimatedOnHand = computed(() => adjustForm.onHand + computedDelta.value)
const estimatedAvailable = computed(() => estimatedOnHand.value - adjustForm.reserved)

const isDeltaInvalid = computed(() => {
  return computedDelta.value === 0 || estimatedOnHand.value < 0 || estimatedAvailable.value < 0
})

function onAdjustTypeChange(type: AdjustType) {
  const conf = ADJUST_TYPES.find((t) => t.value === type)
  if (conf && conf.defaultReason) {
    adjustForm.reason = conf.defaultReason
  }
}

function fillQuickReason(reason: string) {
  adjustForm.reason = reason
}

function asBalance(row: unknown): InventoryBalanceItem {
  return row as InventoryBalanceItem
}

function asLedger(row: unknown): InventoryLedgerItem {
  return row as InventoryLedgerItem
}

function formatTime(value: string | null | undefined) {
  if (!value) return '—'
  try {
    return new Date(value).toLocaleString('zh-CN', { hour12: false })
  } catch {
    return value
  }
}

// 加载前清空旧仓库与错误；失败保留错误状态，不填入示例仓库。
async function loadWarehouses() {
  warehousesLoading.value = true
  warehousesError.value = ''
  warehouses.value = []
  try {
    const list = await adminInventoryApi.listWarehouses()
    if (!Array.isArray(list)) throw new Error('仓库列表响应格式异常')
    warehouses.value = list
  } catch (error) {
    warehousesError.value = resolveApiErrorMessage(error, '暂时无法读取仓库列表')
  } finally {
    warehousesLoading.value = false
  }
}

// 每次查询清空旧行和总数；校验响应形状并只接受最新请求，空列表也按真实结果保留。
async function load() {
  const request = ++inventoryRequest
  loading.value = true
  inventoryError.value = ''
  inventoryLoaded.value = false
  items.value = []
  total.value = 0
  try {
    const data = await adminInventoryApi.listInventory({
      warehouseId: warehouseId.value || undefined,
      q: keyword.value.trim() || undefined,
      page: page.value,
      size: pageSize.value,
    })
    if (request !== inventoryRequest) return false
    if (!data || !Array.isArray(data.items) || !Number.isSafeInteger(data.total) || data.total < 0) {
      throw new Error('库存列表响应格式异常')
    }
    items.value = data.items
    total.value = data.total
    inventoryLoaded.value = true
    return true
  } catch (error) {
    if (request !== inventoryRequest) return false
    inventoryError.value = resolveApiErrorMessage(error, '暂时无法读取库存列表')
    return false
  } finally {
    if (request === inventoryRequest) loading.value = false
  }
}

async function openLogs(row: InventoryBalanceItem) {
  logsInventoryId.value = row.id
  logsTitle.value = `库存变动流水 · ${row.sku.code}（${row.warehouse.name}）`
  logsPage.value = 1
  logsOpen.value = true
  await loadLogs()
}

// 流水与库存列表独立分页、独立序号；失败不合成固定流水。
async function loadLogs() {
  if (!logsInventoryId.value) return
  const request = ++logsRequest
  logsLoading.value = true
  logsError.value = ''
  logs.value = []
  logsTotal.value = 0
  try {
    const data = await adminInventoryApi.listLogs(logsInventoryId.value, logsPage.value, LOGS_PAGE_SIZE)
    if (request !== logsRequest) return
    if (!data || !Array.isArray(data.items) || !Number.isSafeInteger(data.total) || data.total < 0) {
      throw new Error('库存流水响应格式异常')
    }
    logs.value = data.items
    logsTotal.value = data.total
  } catch (error) {
    if (request !== logsRequest) return
    logsError.value = resolveApiErrorMessage(error, '暂时无法读取库存流水')
  } finally {
    if (request === logsRequest) logsLoading.value = false
  }
}

// 仅允许从当前成功查询到的行建立调整快照，防止对失败前残留数据继续操作。
function openAdjust(row: InventoryBalanceItem) {
  if (!inventoryLoaded.value || !items.value.includes(row)) return
  adjustForm.inventoryId = row.id
  adjustForm.productTitle = row.sku.productTitle
  adjustForm.skuCode = row.sku.code
  adjustForm.onHand = row.onHandQuantity
  adjustForm.reserved = row.reservedQuantity
  adjustForm.available = row.availableQuantity
  adjustForm.version = row.version
  adjustType.value = 'COUNT_INCREASE'
  adjustAmount.value = 1
  adjustCustomDelta.value = 0
  adjustForm.reason = '月度定期盘点差异（盘盈入库）'
  adjustOpen.value = true
}

async function refreshAdjustFormFromList() {
  const row = items.value.find((item) => item.id === adjustForm.inventoryId)
  if (!row) return false
  adjustForm.onHand = row.onHandQuantity
  adjustForm.reserved = row.reservedQuantity
  adjustForm.available = row.availableQuantity
  adjustForm.version = row.version
  return true
}

// 本地检查整数增减量、非负预估和原因；确认后提交版本，冲突时回读最新行再决定是否保留弹窗。
async function submitAdjust() {
  if (!adjustForm.inventoryId) return
  if (!inventoryLoaded.value || !items.value.some(item => item.id === adjustForm.inventoryId)) {
    ElMessage.warning('请先重新查询并确认当前库存，再提交调整')
    return
  }
  const delta = computedDelta.value
  if (!Number.isInteger(delta) || delta === 0) {
    ElMessage.warning('请填写有效的非零整数增减量')
    return
  }
  if (estimatedOnHand.value < 0 || estimatedAvailable.value < 0) {
    ElMessage.error('调整后现存数量与可用可售数量不允许低于 0')
    return
  }
  const reason = adjustForm.reason.trim()
  if (!reason || reason.length > 500) {
    ElMessage.warning('请填写具体的调整原因（最长 500 字）')
    return
  }
  const nextOnHand = estimatedOnHand.value

  try {
    await ElMessageBox.confirm(
      `确定对 SKU【${adjustForm.skuCode}】提交库存盘点调整？\n\n• 当前现存：${adjustForm.onHand} 件\n• 调整变动：${delta >= 0 ? '+' : ''}${delta} 件\n• 调整后现存：${nextOnHand} 件\n• 调整原因：${reason}\n• 校验版本：v${adjustForm.version}（乐观锁保障）`,
      '确认提交库存调整',
      {
        type: 'warning',
        confirmButtonText: '确认调整入账',
        cancelButtonText: '取消',
        confirmButtonClass: 'el-button--primary',
      },
    )
  } catch {
    return
  }

  adjusting.value = true
  try {
    const result = await adminInventoryApi.adjust(adjustForm.inventoryId, {
      deltaOnHand: delta,
      version: adjustForm.version,
      reason,
    })
    ElMessage.success(
      `库存调整入账成功！实物现存 ${result.beforeOnHand} → ${result.afterOnHand}（新版本 v${result.version}）`,
    )
    confirmedAdjustCount.value += 1
    adjustOpen.value = false
    await load()
  } catch (error) {
    ElMessage.error(resolveApiErrorMessage(error, '库存调整失败（可能版本冲突或库存不足）'))
    const refreshed = await load()
    if (isStateConflictError(error) && adjustOpen.value) {
      if (refreshed && await refreshAdjustFormFromList()) {
        ElMessage.warning('检测到其他操作员已变更该库存，已为您自动刷新最新库存与版本号')
      } else {
        adjustOpen.value = false
        ElMessage.warning('无法确认最新库存与版本，请重新查询后再打开调整')
      }
    }
  } finally {
    adjusting.value = false
  }
}

// 仅导出当前加载的库存列表页；函数名含 Ledger，但内容不是逐笔库存流水，也不是全量导出。
function exportLedgerCsv() {
  if (items.value.length === 0) {
    ElMessage.info('当前列表暂无数据可导出')
    return
  }
  const headers = ['SKU编码', '商品编号', '商品标题', '仓库', '现存数量', '预占锁定', '可用库存', '版本号', '更新时间']
  const rows = items.value.map((item) => [
    `"${item.sku.code}"`,
    `"${item.sku.productNo}"`,
    `"${item.sku.productTitle.replace(/"/g, '""')}"`,
    `"${item.warehouse.name}"`,
    item.onHandQuantity,
    item.reservedQuantity,
    item.availableQuantity,
    `"v${item.version}"`,
    `"${formatTime(item.updatedAt)}"`,
  ])

  const csvContent = '\uFEFF' + [headers.join(','), ...rows.map((r) => r.join(','))].join('\n')
  const blob = new Blob([csvContent], { type: 'text/csv;charset=utf-8;' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.setAttribute('href', url)
  link.setAttribute('download', `inventory-export-${new Date().toISOString().slice(0, 10)}.csv`)
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)
  URL.revokeObjectURL(url)

  ElMessage.success('已导出库存盘点平衡表（CSV）')
}

function resetFilters() {
  warehouseId.value = ''
  keyword.value = ''
  page.value = 1
  void load()
}

function search() {
  page.value = 1
  void load()
}

onMounted(() => {
  void loadWarehouses()
  void load()
})

// 卸载递增序号使在途列表响应失效，不在这里取消已经提交的库存调整。
onBeforeUnmount(() => {
  inventoryRequest += 1
  logsRequest += 1
})
</script>

<template>
  <div data-functional-page="Inventory" class="admin-page inventory-page">
    <!-- 统一标准顶栏 -->
    <div class="admin-top">
      <div>
        <h1 class="h1">库存盘点与调整</h1>
        <p class="caption">
          按分仓监控商品实物现存、待履约锁定量与可售可用数，支持盘点损溢调整与精确到单据的台账追溯。
        </p>
      </div>
      <div class="admin-top__actions">
        <span class="wh-badge">
          <Icon icon="solar:warehouse-outline" width="16" class="wh-icon" />
          <span>{{ currentWarehouseName }}</span>
        </span>
        <button type="button" class="btn btn--ghost" :disabled="!inventoryLoaded || loading || items.length === 0" @click="exportLedgerCsv">
          <Icon icon="solar:file-download-linear" width="16" />
          <span>导出平衡表</span>
        </button>
        <button type="button" class="btn btn--ghost" @click="router.push('/fulfillment/shipping')">
          <Icon icon="solar:delivery-bold-duotone" width="16" />
          <span>发货作业</span>
        </button>
      </div>
    </div>

    <!-- 3 卡片指标看板 -->
    <div class="stat-grid mb-16">
      <div class="card stat-card">
        <span class="caption">当前查询 SKU 数</span>
        <p class="num">{{ skuTotalCount }}</p>
        <span class="trend trend--neutral">{{ currentWarehouseName }} 实物在库</span>
      </div>
      <div class="card stat-card">
        <span class="caption">本页低库存数量</span>
        <p class="num" :style="warningCount > 0 ? 'color: var(--warning)' : 'color: var(--success)'">
          {{ inventoryLoaded ? warningCount : '—' }}
        </p>
        <span class="trend" :class="warningCount > 0 ? 'trend--down' : 'trend--up'">
          {{ !inventoryLoaded ? '等待库存查询结果' : '仅统计本页可用库存 ≤ 5 件的 SKU' }}
        </span>
      </div>
      <div class="card stat-card">
        <span class="caption">本页已确认调整</span>
        <p class="num" style="color: var(--primary)">{{ confirmedAdjustCount }}</p>
        <span class="trend trend--neutral">仅统计打开本页后收到成功回执的操作</span>
      </div>
    </div>

    <!-- 检索工具栏卡片 -->
    <div class="card panel filter-bar mb-16">
      <div class="filter-inputs">
        <el-select
          v-model="warehouseId"
          :loading="warehousesLoading"
          :disabled="warehousesLoading || !!warehousesError"
          clearable
          placeholder="全部授权仓库"
          style="width: 220px"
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
          placeholder="搜索 SKU 编码 / 商品编号 / 标题…"
          style="width: 280px"
          @keyup.enter="search"
        >
          <template #prefix>
            <Icon icon="solar:magnifer-linear" width="15" style="color: #94a3b8" />
          </template>
        </el-input>
      </div>

      <div class="filter-actions">
        <button type="button" class="btn btn--primary btn--sm" :disabled="loading" @click="search">
          <Icon icon="solar:magnifer-linear" width="14" />
          <span>查询</span>
        </button>
        <button type="button" class="btn btn--ghost btn--sm" :disabled="loading" @click="resetFilters">
          <Icon icon="solar:restart-linear" width="14" />
          <span>重置</span>
        </button>
        <button type="button" class="btn btn--ghost btn--sm" :disabled="loading" @click="load">
          <Icon icon="solar:refresh-linear" width="14" />
          <span>刷新</span>
        </button>
      </div>
    </div>

    <!-- 库存列表卡片 -->
    <div v-if="warehousesError" role="alert" class="card panel mb-16">
      <p>仓库列表加载失败：{{ warehousesError }}</p>
      <button type="button" class="btn btn--ghost btn--sm" :disabled="warehousesLoading" @click="loadWarehouses">重试仓库查询</button>
    </div>
    <div v-if="inventoryError" role="alert" class="card panel mb-16">
      <p>库存列表加载失败：{{ inventoryError }}</p>
      <button type="button" class="btn btn--ghost btn--sm" :disabled="loading" @click="load">重试库存查询</button>
    </div>
    <div class="card table-card">
      <el-table v-loading="loading" :data="items" stripe :empty-text="inventoryError ? '库存数据未能加载，请重试查询' : loading ? '正在查询库存…' : '当前筛选下没有库存余额数据'">
        <el-table-column label="SKU 编码" min-width="140">
          <template #default="{ row }">
            <span class="sku-code-tag">{{ asBalance(row).sku.code }}</span>
          </template>
        </el-table-column>

        <el-table-column label="商品信息" min-width="260">
          <template #default="{ row }">
            <div class="product-cell">
              <div class="thumb-wrap">
                <img
                  v-if="asBalance(row).sku.imageUrl"
                  :src="asBalance(row).sku.imageUrl"
                  alt=""
                  class="prod-thumb"
                />
                <div v-else class="prod-thumb thumb-placeholder">
                  <Icon icon="solar:box-minimalistic-linear" width="18" />
                </div>
              </div>
              <div class="prod-desc">
                <span class="prod-title">{{ asBalance(row).sku.productTitle }}</span>
                <span class="prod-no">编号：{{ asBalance(row).sku.productNo }}</span>
              </div>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="所属仓库" min-width="150">
          <template #default="{ row }">
            <div class="wh-cell">
              <span class="wh-name">{{ asBalance(row).warehouse.name }}</span>
              <span class="wh-code">{{ asBalance(row).warehouse.code }}</span>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="实物现存" width="110" align="right">
          <template #default="{ row }">
            <span
              class="stock-num"
              :class="{ 'stock-num--warn': asBalance(row).onHandQuantity <= 5 }"
            >
              {{ asBalance(row).onHandQuantity }}
            </span>
          </template>
        </el-table-column>

        <el-table-column label="待履约锁定" width="120" align="right">
          <template #default="{ row }">
            <span class="stock-reserved">{{ asBalance(row).reservedQuantity }}</span>
          </template>
        </el-table-column>

        <el-table-column label="可用可售" width="110" align="right">
          <template #default="{ row }">
            <span
              class="stock-num stock-num--avail"
              :class="{ 'stock-num--warn': asBalance(row).availableQuantity <= 5 }"
            >
              {{ asBalance(row).availableQuantity }}
            </span>
          </template>
        </el-table-column>

        <el-table-column label="乐观锁版本" width="110" align="center">
          <template #default="{ row }">
            <span class="version-tag">v{{ asBalance(row).version }}</span>
          </template>
        </el-table-column>

        <el-table-column label="更新时间" min-width="155">
          <template #default="{ row }">
            <span class="time-text">{{ formatTime(asBalance(row).updatedAt) }}</span>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="140" fixed="right" align="center">
          <template #default="{ row }">
            <div class="action-btns">
              <button
                type="button"
                class="btn-tbl btn-tbl--adjust"
                @click="openAdjust(asBalance(row))"
              >
                <Icon icon="solar:pen-new-square-linear" width="13" />
                <span>调整</span>
              </button>
              <button
                type="button"
                class="btn-tbl btn-tbl--log"
                @click="openLogs(asBalance(row))"
              >
                <Icon icon="solar:history-linear" width="13" />
                <span>流水</span>
              </button>
            </div>
          </template>
        </el-table-column>
      </el-table>

      <!-- 统一标准全局分页组件 -->
      <AdminPagination
        v-model:page="page"
        v-model:page-size="pageSize"
        :total="total"
        unit-name="个 SKU"
        @change="load"
      />
    </div>

    <!-- 流水抽屉 -->
    <el-drawer data-functional-overlay="Inventory"
      v-model="logsOpen"
      :title="logsTitle"
      size="660px"
      destroy-on-close
    >
      <div class="drawer-inner">
        <div v-if="logsError" role="alert" class="card panel mb-16">
          <p>库存流水加载失败：{{ logsError }}</p>
          <button type="button" class="btn btn--ghost btn--sm" :disabled="logsLoading" @click="loadLogs">重试流水查询</button>
        </div>
        <el-table v-loading="logsLoading" :data="logs" size="small" :empty-text="logsError ? '流水数据未能加载，请重试查询' : logsLoading ? '正在查询流水…' : '该商品暂无变动流水'">
          <el-table-column label="业务类型" width="110">
            <template #default="{ row }">
              <el-tag size="small" :type="asLedger(row).businessType === 'ADJUST' ? 'warning' : 'primary'">
                {{ asLedger(row).businessType }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="Δ现存变动" width="100" align="right">
            <template #default="{ row }">
              <span
                class="delta-text"
                :class="asLedger(row).deltaOnHand > 0 ? 'delta-plus' : asLedger(row).deltaOnHand < 0 ? 'delta-minus' : ''"
              >
                {{ asLedger(row).deltaOnHand > 0 ? `+${asLedger(row).deltaOnHand}` : asLedger(row).deltaOnHand }}
              </span>
            </template>
          </el-table-column>
          <el-table-column label="Δ锁定" width="75" align="right">
            <template #default="{ row }">{{ asLedger(row).deltaReserved }}</template>
          </el-table-column>
          <el-table-column label="变动后现存" width="90" align="right">
            <template #default="{ row }">
              <strong>{{ asLedger(row).afterOnHand }}</strong>
            </template>
          </el-table-column>
          <el-table-column label="调整原因" min-width="150" show-overflow-tooltip>
            <template #default="{ row }">{{ asLedger(row).reason || '—' }}</template>
          </el-table-column>
          <el-table-column label="记账时间" min-width="150">
            <template #default="{ row }">{{ formatTime(asLedger(row).createdAt) }}</template>
          </el-table-column>
        </el-table>

        <AdminPagination
          v-model:current-page="logsPage"
          :total="logsTotal"
          :small="true"
          :page-sizes="[10, 20, 50]"
          @change="loadLogs"
        />
      </div>
    </el-drawer>

    <!-- 库存调整弹层 -->
    <el-dialog data-functional-overlay="Inventory" v-model="adjustOpen" title="办理库存盘点损溢调整" width="580px" destroy-on-close>
      <div class="adjust-header">
        <Icon icon="solar:box-minimalistic-bold-duotone" width="24" class="adjust-icon" />
        <div>
          <h4>{{ adjustForm.skuCode }} · {{ adjustForm.productTitle }}</h4>
          <p>当前实物现存 {{ adjustForm.onHand }} 件 · 履约锁定 {{ adjustForm.reserved }} 件 · 实际可售 {{ adjustForm.available }} 件（版本 v{{ adjustForm.version }}）</p>
        </div>
      </div>

      <el-form label-position="top" @submit.prevent class="adjust-form">
        <div class="grid-2">
          <el-form-item label="调整业务类型" required>
            <el-select v-model="adjustType" style="width: 100%" @change="onAdjustTypeChange">
              <el-option
                v-for="item in ADJUST_TYPES"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </el-select>
          </el-form-item>

          <el-form-item v-if="adjustType !== 'CUSTOM'" label="调整数量 *" required>
            <el-input-number v-model="adjustAmount" :min="1" :step="1" style="width: 100%" />
          </el-form-item>
          <el-form-item v-else label="自定义增减量（可正可负）*" required>
            <el-input-number v-model="adjustCustomDelta" :step="1" style="width: 100%" />
          </el-form-item>
        </div>

        <!-- 实时预估计算卡片 -->
        <div class="diff-card mb-16">
          <div class="diff-title">
            <Icon icon="solar:calculator-minimalistic-linear" width="16" />
            <span>实时预估变化对比</span>
          </div>
          <div class="diff-grid">
            <div class="diff-box">
              <span class="diff-lbl">现存数量变动</span>
              <div class="diff-vals">
                <span>{{ adjustForm.onHand }}</span>
                <span class="arrow">→</span>
                <strong :class="{ 'text-danger': estimatedOnHand < 0, 'text-primary': estimatedOnHand >= 0 }">
                  {{ estimatedOnHand }}
                </strong>
                <span class="diff-tag" :class="computedDelta >= 0 ? 'diff-tag-plus' : 'diff-tag-minus'">
                  {{ computedDelta >= 0 ? `+${computedDelta}` : computedDelta }}
                </span>
              </div>
            </div>

            <div class="diff-box">
              <span class="diff-lbl">可用可售预估</span>
              <div class="diff-vals">
                <span>{{ adjustForm.available }}</span>
                <span class="arrow">→</span>
                <strong :class="{ 'text-danger': estimatedAvailable < 0, 'text-primary': estimatedAvailable >= 0 }">
                  {{ estimatedAvailable }}
                </strong>
              </div>
            </div>
          </div>
          <p v-if="isDeltaInvalid" class="invalid-hint">
            ⚠️ 调整增减量不能为 0，且调整后实物现存与可用数量不允许为负数。
          </p>
        </div>

        <el-form-item label="调整原因说明 *" required>
          <el-input
            v-model="adjustForm.reason"
            type="textarea"
            :rows="2"
            maxlength="500"
            show-word-limit
            placeholder="例如：月度定期盘盈入库 / 质检破损核销"
          />
          <div class="quick-reasons">
            <span
              v-for="r in QUICK_REASONS"
              :key="r"
              class="quick-chip"
              @click="fillQuickReason(r)"
            >
              {{ r }}
            </span>
          </div>
        </el-form-item>
      </el-form>

      <div class="lock-notice">
        <Icon icon="solar:lock-keyhole-minimalistic-linear" width="16" />
        <span>提交时通过乐观锁（version v{{ adjustForm.version }}）保证一致性，若被其他操作员并发修改将自动拦截并刷新。</span>
      </div>

      <template #footer>
        <div class="dialog-actions">
          <button type="button" class="btn btn--ghost" @click="adjustOpen = false">取消</button>
          <button
            type="button"
            class="btn btn--primary"
            :disabled="adjusting || isDeltaInvalid"
            @click="submitAdjust"
          >
            {{ adjusting ? '入账处理中...' : '确认提交调整' }}
          </button>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.inventory-page {
  padding: 8px 4px 24px;
}
.mb-16 {
  margin-bottom: 16px;
}

.wh-badge {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  background: var(--bg-soft, #f1f5f9);
  border: 1px solid var(--border-color, #e2e8f0);
  border-radius: 20px;
  padding: 6px 14px;
  font-size: 13px;
  color: var(--ink, #1e293b);
  font-weight: 500;
}
.wh-icon {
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

/* 单元格细化 */
.sku-code-tag {
  font-family: monospace;
  font-weight: 600;
  color: var(--ink, #0f172a);
  font-size: 13px;
}

.product-cell {
  display: flex;
  align-items: center;
  gap: 10px;
}
.thumb-wrap {
  width: 38px;
  height: 38px;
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
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.prod-title {
  font-weight: 500;
  font-size: 13px;
  color: var(--ink, #1e293b);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.prod-no {
  font-size: 11px;
  color: var(--ink-2);
}

.wh-cell {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.wh-name {
  font-size: 13px;
  font-weight: 500;
  color: var(--ink, #1e293b);
}
.wh-code {
  font-size: 11px;
  color: var(--ink-2);
}

.stock-num {
  font-weight: 700;
  font-size: 14px;
  color: var(--ink, #0f172a);
}
.stock-num--avail {
  color: #2563eb;
}
.stock-num--warn {
  color: #ea580c !important;
}
.stock-reserved {
  color: var(--ink-2);
  font-size: 13px;
}
.version-tag {
  font-size: 11px;
  font-family: monospace;
  padding: 2px 6px;
  border-radius: 4px;
  background: var(--bg);
  color: var(--ink);
}
.time-text {
  font-size: 12px;
  color: var(--ink-2);
}

/* 操作按钮 */
.action-btns {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
}
.btn-tbl {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  padding: 4px 8px;
  border-radius: 4px;
  border: none;
  font-size: 12px;
  cursor: pointer;
  transition: all 0.2s;
}
.btn-tbl--adjust {
  background: var(--bg);
  color: #1d4ed8;
}
.btn-tbl--adjust:hover {
  background: var(--bg);
}
.btn-tbl--log {
  background: var(--bg);
  color: var(--ink);
  border: 1px solid #e2e8f0;
}
.btn-tbl--log:hover {
  background: var(--bg);
}

.table-footer {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-top: 16px;
  flex-wrap: wrap;
  gap: 12px;
}
.summary-text {
  font-size: 13px;
  color: var(--ink-2);
}

/* 调整弹层 */
.adjust-header {
  display: flex;
  gap: 12px;
  align-items: center;
  padding: 12px 14px;
  background: var(--bg);
  border-radius: 8px;
  border: 1px solid #e2e8f0;
  margin-bottom: 16px;
}
.adjust-icon {
  color: var(--primary, #2563eb);
  flex-shrink: 0;
}
.adjust-header h4 {
  margin: 0 0 3px;
  font-size: 14px;
  color: var(--ink, #0f172a);
}
.adjust-header p {
  margin: 0;
  font-size: 12px;
  color: var(--ink-2);
}

.grid-2 {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}

.diff-card {
  background: var(--bg);
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  padding: 12px 14px;
}
.diff-title {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  font-weight: 600;
  color: var(--ink);
  margin-bottom: 10px;
}
.diff-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}
.diff-box {
  background: var(--surface);
  border: 1px solid #e2e8f0;
  border-radius: 6px;
  padding: 8px 12px;
}
.diff-lbl {
  font-size: 11px;
  color: var(--ink-2);
  display: block;
  margin-bottom: 4px;
}
.diff-vals {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 14px;
}
.arrow {
  color: var(--ink-2);
}
.diff-tag {
  font-size: 11px;
  padding: 1px 6px;
  border-radius: 4px;
  font-weight: 600;
}
.diff-tag-plus {
  background: var(--bg);
  color: #15803d;
}
.diff-tag-minus {
  background: var(--bg);
  color: #b91c1c;
}
.text-danger {
  color: #dc2626 !important;
}
.text-primary {
  color: #2563eb !important;
}
.invalid-hint {
  font-size: 12px;
  color: #dc2626;
  margin: 8px 0 0;
}

.quick-reasons {
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
  margin-top: 8px;
}
.quick-chip {
  cursor: pointer;
  font-size: 11px;
  padding: 3px 8px;
  border-radius: 12px;
  background: var(--bg);
  border: 1px solid #e2e8f0;
  color: var(--ink);
  transition: all 0.2s;
}
.quick-chip:hover {
  background: var(--bg);
  color: var(--ink);
}

.lock-notice {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 8px 12px;
  border-radius: 6px;
  background: var(--bg);
  border: 1px solid #fef08a;
  font-size: 12px;
  color: #854d0e;
  margin-bottom: 16px;
}
.dialog-actions {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
}

/* 抽屉流水 */
.delta-text {
  font-weight: 700;
  font-family: monospace;
}
.delta-plus {
  color: #16a34a;
}
.delta-minus {
  color: #dc2626;
}
</style>
