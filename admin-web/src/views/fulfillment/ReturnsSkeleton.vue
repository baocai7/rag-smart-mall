<script setup lang="ts">
import '@/styles/functional-pages.scss'
/**
 * 退货质检入库交互演示：INITIAL_RETURNS 的拷贝作为本地单据列表。
 * 页面会检查审核状态并记录质检、库位与入库展示状态，但不会写库存或创建服务端流水。
 */
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Icon } from '@iconify/vue'
import AdminPagination from '@/components/common/AdminPagination.vue'
import {
  INITIAL_RETURNS,
  type ReturnReceiptItem,
  type InspectionResult,
  type ReturnInboundStatus,
} from '@/api/admin-fulfillment'

const route = useRoute()
const router = useRouter()
const asReturn = (row: unknown): ReturnReceiptItem => row as ReturnReceiptItem

const returnsList = ref<ReturnReceiptItem[]>(JSON.parse(JSON.stringify(INITIAL_RETURNS)))
const filterStatus = ref<'ALL' | ReturnInboundStatus>('ALL')
const highlightedKeyword = ref<string>('')

const pendingStorageCount = computed(
  () => returnsList.value.filter((r) => r.inboundStatus === 'PENDING_STORAGE').length,
)
const storedCount = computed(
  () => returnsList.value.filter((r) => r.inboundStatus === 'STORED').length,
)
const notAllowedCount = computed(
  () => returnsList.value.filter((r) => r.inboundStatus === 'NOT_ALLOWED').length,
)

const filteredList = computed(() => {
  if (filterStatus.value === 'ALL') return returnsList.value
  return returnsList.value.filter((r) => r.inboundStatus === filterStatus.value)
})

const page = ref(1)
const pageSize = ref(20)

const pagedList = computed(() => {
  const start = (page.value - 1) * pageSize.value
  return filteredList.value.slice(start, start + pageSize.value)
})

function hydrateFromQuery() {
  const qAfterSale = typeof route.query.afterSaleNo === 'string' ? route.query.afterSaleNo.trim() : ''
  const qOrder = typeof route.query.orderNo === 'string' ? route.query.orderNo.trim() : ''
  const kw = qAfterSale || qOrder
  if (kw) {
    highlightedKeyword.value = kw
    const match = returnsList.value.find(
      (r) => r.afterSaleNo.includes(kw) || r.orderNo.includes(kw),
    )
    if (match) {
      if (match.inboundStatus === 'PENDING_STORAGE' && match.auditStatus === 'AUDIT_APPROVED') {
        openInboundForm(match)
      }
    }
  }
}

onMounted(() => {
  hydrateFromQuery()
})

watch(
  () => route.query,
  () => hydrateFromQuery(),
)

// 入库登记面板状态
const inboundDialogVisible = ref(false)
const activeInboundItem = ref<ReturnReceiptItem | null>(null)
const inboundForm = reactive<{
  inspectionResult: InspectionResult
  quantity: number
  storageLocation: string
}>({
  inspectionResult: 'INTACT_RESALE',
  quantity: 1,
  storageLocation: 'A-03-12',
})

// 查看记录弹窗
const recordDialogVisible = ref(false)
const selectedRecord = ref<ReturnReceiptItem | null>(null)

// 只有当前行标记为审核通过才打开登记表；这只是本地演示前置检查。
function openInboundForm(row: ReturnReceiptItem) {
  if (row.auditStatus !== 'AUDIT_APPROVED') {
    ElMessage.warning('该售后单尚未审核通过，不可提前办理退货入库登记')
    return
  }
  activeInboundItem.value = row
  inboundForm.inspectionResult = 'INTACT_RESALE'
  inboundForm.quantity = row.quantity || 1
  inboundForm.storageLocation = 'A-03-12'
  inboundDialogVisible.value = true
}

function cancelInbound() {
  inboundDialogVisible.value = false
  activeInboundItem.value = null
}

// 检查库位与备注后确认，仅把结果写回本地单据，不代表实际办理入库。
async function submitInbound() {
  if (!activeInboundItem.value) return
  const item = activeInboundItem.value

  if (!inboundForm.storageLocation.trim()) {
    ElMessage.warning('请输入存放库位编号（如 A-03-12）')
    return
  }

  const resultLabel =
    inboundForm.inspectionResult === 'INTACT_RESALE'
      ? '完好可二次销售（增补实物可售库存 +1）'
      : inboundForm.inspectionResult === 'PACKAGE_DAMAGED'
        ? '外包装破损（转折损待翻新处理）'
        : '商品严重损毁（转报损核销流水，不增补可售）'

  try {
    await ElMessageBox.confirm(
      `确认针对售后退货单【${item.afterSaleNo}】提交质检入库？\n\n• 质检结论：${resultLabel}\n• 存入库位：${inboundForm.storageLocation.trim()}\n• 关联商品：${item.productTitle}`,
      '确认办理退货质检入库',
      {
        type: 'warning',
        confirmButtonText: '立即入库记账',
        cancelButtonText: '取消',
        confirmButtonClass: 'el-button--primary',
      },
    )
  } catch {
    return
  }

  item.inboundStatus = 'STORED'
  item.inspectionResult = inboundForm.inspectionResult
  item.storageLocation = inboundForm.storageLocation.trim()
  item.storedAt = new Date().toISOString()

  ElMessage.success(`售后退货单【${item.afterSaleNo}】成功完成入库登记！质检结果：${resultLabel}`)
  inboundDialogVisible.value = false
  activeInboundItem.value = null
}

function viewRecord(row: ReturnReceiptItem) {
  selectedRecord.value = row
  recordDialogVisible.value = true
}

function formatInspection(res?: InspectionResult) {
  if (res === 'INTACT_RESALE') return '完好可二次销售'
  if (res === 'PACKAGE_DAMAGED') return '包装破损待翻新'
  if (res === 'ITEM_DAMAGED_LOSS') return '商品损坏（转报损）'
  return res || '—'
}

function formatTime(iso?: string) {
  if (!iso) return '—'
  try {
    return new Date(iso).toLocaleString('zh-CN', { hour12: false })
  } catch {
    return iso
  }
}
</script>

<template>
  <div data-functional-page="ReturnsSkeleton" class="admin-page fulfillment-returns">
    <!-- 统一标准顶栏 -->
    <div class="admin-top">
      <div>
        <h1 class="h1">退货质检入库</h1>
        <p class="caption">
          对已通过客服审核的逆向退货执行仓库实物核验，支持质检分级、指定入库库位并自动校准实物库存。
        </p>
      </div>
      <div class="admin-top__actions">
        <button
          type="button"
          class="btn btn--ghost"
          @click="router.push('/fulfillment/queue')"
        >
          <Icon icon="solar:arrow-left-linear" width="16" />
          <span>待履约队列</span>
        </button>
        <button
          type="button"
          class="btn btn--ghost"
          @click="router.push('/fulfillment/inventory')"
        >
          <Icon icon="solar:archive-minimalistic-bold-duotone" width="16" />
          <span>库存盘点平衡</span>
        </button>
      </div>
    </div>

    <!-- 4 卡片指标看板 -->
    <div class="stat-grid mb-16">
      <div class="card stat-card">
        <span class="caption">待入库退货单</span>
        <p class="num" :style="pendingStorageCount > 0 ? 'color: var(--amber-600, #d97706)' : 'color: var(--success)'">
          {{ pendingStorageCount }}
        </p>
        <span class="trend trend--neutral">已通过审核待拆箱验货</span>
      </div>
      <div class="card stat-card">
        <span class="caption">已完成入库</span>
        <p class="num" style="color: var(--primary)">{{ storedCount }}</p>
        <span class="trend trend--up">质检合格已上架/报损</span>
      </div>
      <div class="card stat-card">
        <span class="caption">不可入库拦截</span>
        <p class="num" style="color: var(--danger)">{{ notAllowedCount }}</p>
        <span class="trend trend--neutral">审核未通过或状态不符</span>
      </div>
      <div class="card stat-card">
        <span class="caption">累计售后单量</span>
        <p class="num">{{ returnsList.length }}</p>
        <span class="trend trend--neutral">逆向履约总单量</span>
      </div>
    </div>

    <!-- 联动高亮定位提示条 -->
    <div v-if="highlightedKeyword" class="locate-banner mb-16">
      <div class="locate-banner-left">
        <Icon icon="solar:magnifer-linear" width="18" class="locate-icon" />
        <span>正在联动定位售后单/订单【<strong>{{ highlightedKeyword }}</strong>】相关条目，已自动展开质检入库面板</span>
      </div>
      <button type="button" class="btn-clear-locate" @click="highlightedKeyword = ''">
        清除筛选
      </button>
    </div>

    <!-- Tab 状态选项卡切换 -->
    <div class="tabs-toolbar mb-16">
      <div class="tab-pills">
        <div
          class="tab-pill"
          :class="{ active: filterStatus === 'ALL' }"
          @click="filterStatus = 'ALL'"
        >
          <span>全部 ({{ returnsList.length }})</span>
        </div>
        <div
          class="tab-pill"
          :class="{ active: filterStatus === 'PENDING_STORAGE' }"
          @click="filterStatus = 'PENDING_STORAGE'"
        >
          <span>待入库 ({{ pendingStorageCount }})</span>
        </div>
        <div
          class="tab-pill"
          :class="{ active: filterStatus === 'STORED' }"
          @click="filterStatus = 'STORED'"
        >
          <span>已入库 ({{ storedCount }})</span>
        </div>
        <div
          class="tab-pill"
          :class="{ active: filterStatus === 'NOT_ALLOWED' }"
          @click="filterStatus = 'NOT_ALLOWED'"
        >
          <span>不可入库 ({{ notAllowedCount }})</span>
        </div>
      </div>
    </div>

    <!-- 退货列表表格 -->
    <div class="card table-card mb-16">
      <el-table
        :data="pagedList"
        stripe
        style="width: 100%"
        empty-text="当前筛选下无退货单据"
      >
        <el-table-column label="售后单号" min-width="160">
          <template #default="{ row }">
            <span class="mono-code">{{ row.afterSaleNo }}</span>
          </template>
        </el-table-column>

        <el-table-column label="退回商品" min-width="250">
          <template #default="{ row }">
            <div class="product-cell">
              <div class="thumb-wrap">
                <img
                  v-if="row.productImage"
                  :src="row.productImage"
                  alt=""
                  class="prod-thumb"
                />
                <div v-else class="prod-thumb thumb-placeholder">
                  <Icon icon="solar:box-minimalistic-linear" width="18" />
                </div>
              </div>
              <div class="prod-desc">
                <span class="prod-title">{{ row.productTitle }}</span>
                <span class="order-ref">原订单：{{ row.orderNo }}</span>
              </div>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="退货原因" width="130">
          <template #default="{ row }">
            <span class="reason-tag">{{ row.reason }}</span>
          </template>
        </el-table-column>

        <el-table-column label="售后审核" width="120" align="center">
          <template #default="{ row }">
            <span
              class="audit-pill"
              :class="row.auditStatus === 'AUDIT_APPROVED' ? 'audit-pill--green' : row.auditStatus === 'PENDING_AUDIT' ? 'audit-pill--amber' : 'audit-pill--red'"
            >
              {{ row.auditStatus === 'AUDIT_APPROVED' ? '审核通过' : row.auditStatus === 'PENDING_AUDIT' ? '待审核' : '审核拒绝' }}
            </span>
          </template>
        </el-table-column>

        <el-table-column label="退回物流单" min-width="170">
          <template #default="{ row }">
            <span class="logistics-code">{{ row.trackingNo || '—' }}</span>
          </template>
        </el-table-column>

        <el-table-column label="入库状态" width="120" align="center">
          <template #default="{ row }">
            <span
              class="inbound-pill"
              :class="row.inboundStatus === 'STORED' ? 'inbound-pill--green' : row.inboundStatus === 'PENDING_STORAGE' ? 'inbound-pill--blue' : 'inbound-pill--gray'"
            >
              {{ row.inboundStatus === 'STORED' ? '已入库' : row.inboundStatus === 'PENDING_STORAGE' ? '待入库' : '不可入库' }}
            </span>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="130" fixed="right" align="center">
          <template #default="{ row }">
            <button
              v-if="row.inboundStatus === 'PENDING_STORAGE' && row.auditStatus === 'AUDIT_APPROVED'"
              type="button"
              class="btn-inbound"
              @click="openInboundForm(asReturn(row))"
            >
              <Icon icon="solar:box-bold" width="13" />
              <span>办理入库</span>
            </button>
            <button
              v-else-if="row.inboundStatus === 'STORED'"
              type="button"
              class="btn-view-rec"
              @click="viewRecord(asReturn(row))"
            >
              查看凭据
            </button>
            <span v-else class="text-disabled">暂不可操作</span>
          </template>
        </el-table-column>
      </el-table>

      <!-- 统一标准全局分页组件 -->
      <AdminPagination
        v-model:page="page"
        v-model:page-size="pageSize"
        :total="filteredList.length"
        unit-name="条退货单"
      />
    </div>

    <!-- 弹出的办理入库抽屉/弹窗 -->
    <el-dialog data-functional-overlay="ReturnsSkeleton"
      v-model="inboundDialogVisible"
      :title="`办理退货质检入库 · ${activeInboundItem?.afterSaleNo}`"
      width="560px"
      destroy-on-close
    >
      <div v-if="activeInboundItem" class="inbound-dialog-body">
        <div class="product-inbound-preview mb-16">
          <img :src="activeInboundItem.productImage" alt="" class="preview-thumb" />
          <div>
            <strong>{{ activeInboundItem.productTitle }}</strong>
            <p>原订单号：{{ activeInboundItem.orderNo }} · 退回物流：{{ activeInboundItem.trackingNo }}</p>
          </div>
        </div>

        <el-form label-position="top" @submit.prevent>
          <el-form-item label="质检验收结果 *" required>
            <el-radio-group v-model="inboundForm.inspectionResult" class="inspection-radios">
              <el-radio value="INTACT_RESALE" border>
                <div class="radio-label-box">
                  <strong>完好可二次销售</strong>
                  <span>商品完好无磨损，增加实物可售库存 +1</span>
                </div>
              </el-radio>
              <el-radio value="PACKAGE_DAMAGED" border>
                <div class="radio-label-box">
                  <strong>外包装破损</strong>
                  <span>商品主体正常，转暂存折损待翻新库区</span>
                </div>
              </el-radio>
              <el-radio value="ITEM_DAMAGED_LOSS" border>
                <div class="radio-label-box">
                  <strong>商品损坏（报损）</strong>
                  <span>严重破损无法销售，计入报损损耗，不加可售</span>
                </div>
              </el-radio>
            </el-radio-group>
          </el-form-item>

          <div class="grid-2">
            <el-form-item label="验收入库数量" required>
              <el-input-number v-model="inboundForm.quantity" :min="1" :max="10" style="width: 100%" />
            </el-form-item>
            <el-form-item label="指定入库存放库位 *" required>
              <el-input v-model="inboundForm.storageLocation" placeholder="例如：A-03-12" />
            </el-form-item>
          </div>
        </el-form>
      </div>

      <template #footer>
        <div class="dialog-actions">
          <button type="button" class="btn btn--ghost" @click="cancelInbound">取消</button>
          <button type="button" class="btn btn--primary" @click="submitInbound">
            <Icon icon="solar:check-circle-bold" width="16" />
            <span>确认验收入库</span>
          </button>
        </div>
      </template>
    </el-dialog>

    <!-- 查看凭据弹窗 -->
    <el-dialog data-functional-overlay="ReturnsSkeleton"
      v-model="recordDialogVisible"
      title="退货质检入库凭据"
      width="500px"
      destroy-on-close
    >
      <div v-if="selectedRecord" class="record-dialog-body">
        <div class="record-header mb-16">
          <Icon icon="solar:check-circle-bold" width="28" style="color: #16a34a" />
          <div>
            <h4>{{ selectedRecord.afterSaleNo }} 已完成验收入库</h4>
            <p>入库记账时间：{{ formatTime(selectedRecord.storedAt) }}</p>
          </div>
        </div>

        <div class="record-details">
          <div class="rec-row">
            <span class="rec-lbl">退回商品：</span>
            <span class="rec-val">{{ selectedRecord.productTitle }}</span>
          </div>
          <div class="rec-row">
            <span class="rec-lbl">质检结论：</span>
            <span class="rec-val font-semibold text-green">{{ formatInspection(selectedRecord.inspectionResult) }}</span>
          </div>
          <div class="rec-row">
            <span class="rec-lbl">存放库位：</span>
            <span class="rec-val font-mono">{{ selectedRecord.storageLocation || 'A-03-12' }}</span>
          </div>
          <div class="rec-row">
            <span class="rec-lbl">关联原订单：</span>
            <span class="rec-val font-mono">{{ selectedRecord.orderNo }}</span>
          </div>
          <div class="rec-row">
            <span class="rec-lbl">退回运单：</span>
            <span class="rec-val font-mono">{{ selectedRecord.trackingNo || '—' }}</span>
          </div>
        </div>
      </div>
      <template #footer>
        <div class="dialog-actions">
          <button type="button" class="btn btn--primary" @click="recordDialogVisible = false">关闭</button>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.fulfillment-returns {
  padding: 8px 4px 24px;
}
.mb-16 {
  margin-bottom: 16px;
}

.locate-banner {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 10px 16px;
  background: var(--bg);
  border: 1px solid #bfdbfe;
  border-radius: 8px;
  font-size: 13px;
  color: #1e40af;
}
.locate-banner-left {
  display: flex;
  align-items: center;
  gap: 8px;
}
.locate-icon {
  color: #2563eb;
}
.btn-clear-locate {
  background: transparent;
  border: 1px solid #93c5fd;
  color: #1d4ed8;
  padding: 3px 10px;
  border-radius: 4px;
  cursor: pointer;
  font-size: 12px;
}

.tabs-toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.tab-pills {
  display: flex;
  gap: 8px;
  background: var(--bg);
  padding: 4px;
  border-radius: 8px;
}
.tab-pill {
  padding: 6px 14px;
  border-radius: 6px;
  font-size: 13px;
  font-weight: 500;
  color: var(--ink-2);
  cursor: pointer;
  transition: all 0.2s ease;
}
.tab-pill:hover {
  color: var(--ink);
}
.tab-pill.active {
  background: var(--surface);
  color: var(--ink);
  font-weight: 600;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.08);
}

.mono-code {
  font-family: monospace;
  font-size: 13px;
  font-weight: 600;
  color: var(--ink, #0f172a);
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
.order-ref {
  font-size: 11px;
  color: var(--ink-2);
}

.reason-tag {
  display: inline-block;
  padding: 2px 8px;
  border-radius: 4px;
  background: var(--bg);
  color: var(--ink);
  font-size: 12px;
}

.audit-pill {
  display: inline-block;
  padding: 2px 8px;
  border-radius: 12px;
  font-size: 11px;
  font-weight: 600;
}
.audit-pill--green {
  background: var(--bg);
  color: #15803d;
}
.audit-pill--amber {
  background: #fef3c7;
  color: #b45309;
}
.audit-pill--red {
  background: var(--bg);
  color: #b91c1c;
}

.logistics-code {
  font-family: monospace;
  font-size: 12px;
  color: var(--ink);
}

.inbound-pill {
  display: inline-block;
  padding: 2px 8px;
  border-radius: 12px;
  font-size: 11px;
  font-weight: 600;
}
.inbound-pill--green {
  background: var(--bg);
  color: #15803d;
}
.inbound-pill--blue {
  background: var(--bg);
  color: #1d4ed8;
}
.inbound-pill--gray {
  background: var(--bg);
  color: var(--ink-2);
}

.btn-inbound {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 5px 10px;
  background: var(--primary, #2563eb);
  color: var(--on-accent-ink);
  border: none;
  border-radius: 4px;
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.2s;
}
.btn-inbound:hover {
  background: #1d4ed8;
}
.btn-view-rec {
  background: transparent;
  border: 1px solid #cbd5e1;
  color: var(--ink);
  padding: 4px 8px;
  border-radius: 4px;
  font-size: 12px;
  cursor: pointer;
}
.btn-view-rec:hover {
  background: var(--bg);
}
.text-disabled {
  font-size: 12px;
  color: var(--ink-2);
}

/* 抽屉/弹窗内容 */
.product-inbound-preview {
  display: flex;
  gap: 12px;
  align-items: center;
  background: var(--bg);
  padding: 10px 14px;
  border-radius: 8px;
  border: 1px solid #e2e8f0;
}
.preview-thumb {
  width: 44px;
  height: 44px;
  object-fit: cover;
  border-radius: 4px;
  border: 1px solid #e2e8f0;
}
.product-inbound-preview strong {
  display: block;
  font-size: 13px;
  color: var(--ink, #0f172a);
}
.product-inbound-preview p {
  margin: 2px 0 0;
  font-size: 12px;
  color: var(--ink-2);
}

.inspection-radios {
  display: flex;
  flex-direction: column;
  gap: 8px;
  width: 100%;
}
.inspection-radios :deep(.el-radio) {
  margin-right: 0;
  height: auto;
  padding: 10px 14px;
  border-radius: 8px;
}
.radio-label-box {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.radio-label-box strong {
  font-size: 13px;
  color: var(--ink, #0f172a);
}
.radio-label-box span {
  font-size: 11px;
  color: var(--ink-2);
}

.grid-2 {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}
.dialog-actions {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
}

.record-header {
  display: flex;
  gap: 12px;
  align-items: center;
}
.record-header h4 {
  margin: 0 0 2px;
  font-size: 15px;
  color: var(--ink, #0f172a);
}
.record-header p {
  margin: 0;
  font-size: 12px;
  color: var(--ink-2);
}
.record-details {
  background: var(--bg);
  padding: 14px 16px;
  border-radius: 8px;
  border: 1px solid #e2e8f0;
  display: flex;
  flex-direction: column;
  gap: 8px;
  font-size: 13px;
}
.rec-row {
  display: flex;
  justify-content: space-between;
}
.rec-lbl {
  color: var(--ink-2);
}
.rec-val {
  color: var(--ink);
}
.text-green {
  color: #16a34a;
}
.font-semibold {
  font-weight: 600;
}
.font-mono {
  font-family: monospace;
}
</style>
