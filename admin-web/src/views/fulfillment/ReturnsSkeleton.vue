<script setup lang="ts">
/**
 * B13 退货入库 —— 完整全功能高拟真入库流转工作台。
 * 对照原型 returns.html。
 * 业务规则：售后单必须「审核通过」后才允许入库登记；验收损坏转损耗，完好增补可售库存。
 */
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  INITIAL_RETURNS,
  type ReturnReceiptItem,
  type InspectionResult,
  type ReturnInboundStatus,
} from '@/api/admin-fulfillment'

const route = useRoute()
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

function openInboundForm(row: ReturnReceiptItem) {
  if (row.auditStatus !== 'AUDIT_APPROVED') {
    ElMessage.warning('售后单尚未审核通过，不可提前进行入库登记')
    return
  }
  activeInboundItem.value = row
  inboundForm.inspectionResult = 'INTACT_RESALE'
  inboundForm.quantity = row.quantity || 1
  inboundForm.storageLocation = 'A-03-12'
}

function cancelInbound() {
  activeInboundItem.value = null
}

function submitInbound() {
  if (!activeInboundItem.value) return
  const item = activeInboundItem.value

  if (!inboundForm.storageLocation.trim()) {
    ElMessage.warning('请输入存放库位编号')
    return
  }

  const resultLabel =
    inboundForm.inspectionResult === 'INTACT_RESALE'
      ? '完好可二次销售（可售库存 +1）'
      : inboundForm.inspectionResult === 'PACKAGE_DAMAGED'
        ? '包装破损（待折损翻新）'
        : '商品损坏（转报损流水，不加可售库存）'

  item.inboundStatus = 'STORED'
  item.inspectionResult = inboundForm.inspectionResult
  item.storageLocation = inboundForm.storageLocation.trim()
  item.storedAt = new Date().toISOString()

  ElMessage.success({
    message: `售后单 ${item.afterSaleNo} 成功完成入库登记！验收结果：${resultLabel}`,
    duration: 3500,
  })

  activeInboundItem.value = null
}

function viewRecord(row: ReturnReceiptItem) {
  selectedRecord.value = row
  recordDialogVisible.value = true
}

function formatInspection(res?: InspectionResult) {
  if (res === 'INTACT_RESALE') return '完好可二次销售'
  if (res === 'PACKAGE_DAMAGED') return '包装破损'
  if (res === 'ITEM_DAMAGED_LOSS') return '商品损坏（转损耗）'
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

function tableRowClassName({ row }: { row: ReturnReceiptItem }) {
  if (
    highlightedKeyword.value &&
    (row.afterSaleNo.includes(highlightedKeyword.value) ||
      row.orderNo.includes(highlightedKeyword.value))
  ) {
    return 'highlight-row'
  }
  return ''
}
</script>

<template>
  <div class="fulfillment-page">
    <header class="page-head">
      <div>
        <p class="micro">订单履约 · B13</p>
        <h1>退货入库</h1>
        <p class="caption">
          业务规范严格对照原型 returns.html。规则：售后单「审核通过」后才允许入库登记，完成库存校准并联动退款。
        </p>
      </div>
    </header>

    <el-alert
      v-if="highlightedKeyword"
      type="info"
      show-icon
      closable
      class="mb-16"
      :title="`正在联动定位售后单/订单【${highlightedKeyword}】相关退货条目`"
      description="已为您高亮对应退货条目，审核通过的售后单已自动展开入库登记面板。"
      @close="highlightedKeyword = ''"
    />

    <div class="tabs-bar">
      <el-radio-group v-model="filterStatus" size="default">
        <el-radio-button value="ALL">
          全部 ({{ returnsList.length }})
        </el-radio-button>
        <el-radio-button value="PENDING_STORAGE">
          待入库 ({{ pendingStorageCount }})
        </el-radio-button>
        <el-radio-button value="STORED">
          已入库 ({{ storedCount }})
        </el-radio-button>
        <el-radio-button value="NOT_ALLOWED">
          不可入库 ({{ notAllowedCount }})
        </el-radio-button>
      </el-radio-group>
    </div>

    <el-card shadow="never" class="table-card">
      <el-table
        :data="filteredList"
        stripe
        :row-class-name="tableRowClassName"
        style="width: 100%"
      >
        <el-table-column prop="afterSaleNo" label="售后单" width="160">
          <template #default="{ row }">
            <span class="mono-code">{{ row.afterSaleNo }}</span>
          </template>
        </el-table-column>

        <el-table-column label="商品" min-width="230">
          <template #default="{ row }">
            <div class="t-product product-cell" style="display: flex; align-items: center; gap: 8px">
              <img :src="row.productImage" alt="商品图" class="thumb-img" style="width: 38px; height: 38px; object-fit: cover; border-radius: 4px; border: 1px solid var(--border-color, #e5e5ea); flex-shrink: 0" />
              <div class="product-info">
                <span class="product-title" style="font-weight: 600">{{ row.productTitle }}</span>
                <p class="caption" style="margin: 2px 0 0">原订单：{{ row.orderNo }}</p>
              </div>
            </div>
          </template>
        </el-table-column>

        <el-table-column prop="reason" label="退货原因" width="130">
          <template #default="{ row }">
            <span class="tag tag--gray">{{ row.reason }}</span>
          </template>
        </el-table-column>

        <el-table-column label="售后状态" width="120" align="center">
          <template #default="{ row }">
            <span v-if="row.auditStatus === 'AUDIT_APPROVED'" class="tag tag--green">
              审核通过
            </span>
            <span v-else-if="row.auditStatus === 'PENDING_AUDIT'" class="tag tag--amber">
              审核中
            </span>
            <span v-else class="tag tag--red">
              审核拒绝
            </span>
          </template>
        </el-table-column>

        <el-table-column prop="trackingNo" label="退回物流" min-width="160" />

        <el-table-column label="入库" width="120" align="center">
          <template #default="{ row }">
            <span v-if="row.inboundStatus === 'STORED'" class="tag tag--green">
              已入库
            </span>
            <span v-else-if="row.inboundStatus === 'PENDING_STORAGE'" class="tag tag--blue">
              待入库
            </span>
            <span v-else class="tag tag--gray">
              不可入库
            </span>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="140" fixed="right" align="center">
          <template #default="{ row }">
            <!-- 待入库状态：审核通过 -->
            <button
              v-if="row.inboundStatus === 'PENDING_STORAGE'"
              type="button"
              class="btn btn--primary btn--sm"
              @click="openInboundForm(asReturn(row))"
            >
              登记入库
            </button>

            <!-- 已入库状态 -->
            <button
              v-else-if="row.inboundStatus === 'STORED'"
              type="button"
              class="btn btn--text btn--sm"
              @click="viewRecord(asReturn(row))"
            >
              记录
            </button>

            <!-- 不可入库状态（未审核） -->
            <span v-else class="caption" title="审核通过后才能登记入库">等待审核</span>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <!-- 入库登记面板（卡片形式展开展开） -->
    <transition name="el-fade-in-linear">
      <el-card v-if="activeInboundItem" shadow="never" class="inbound-panel mt-16">
        <template #header>
          <div class="panel-header">
            <strong>入库登记 · {{ activeInboundItem.afterSaleNo }} ({{ activeInboundItem.productTitle }})</strong>
            <el-tag type="success" size="small">审核通过 · 待入库</el-tag>
          </div>
        </template>

        <el-form label-position="top">
          <el-row :gutter="16">
            <el-col :span="8">
              <el-form-item label="验收结果（质量检查）" required>
                <el-select v-model="inboundForm.inspectionResult" style="width: 100%">
                  <el-option label="完好可二次销售" value="INTACT_RESALE" />
                  <el-option label="包装破损（需折损处理）" value="PACKAGE_DAMAGED" />
                  <el-option label="商品损坏（转报损流水）" value="ITEM_DAMAGED_LOSS" />
                </el-select>
              </el-form-item>
            </el-col>
            <el-col :span="8">
              <el-form-item label="实收入库数量" required>
                <el-input-number
                  v-model="inboundForm.quantity"
                  :min="1"
                  :max="activeInboundItem.quantity"
                  style="width: 100%"
                />
              </el-form-item>
            </el-col>
            <el-col :span="8">
              <el-form-item label="存放库位" required>
                <el-input
                  v-model="inboundForm.storageLocation"
                  placeholder="如 A-03-12"
                  maxlength="20"
                />
              </el-form-item>
            </el-col>
          </el-row>

          <el-alert
            type="info"
            :closable="false"
            show-icon
            class="mb-16 mt-8"
            title="库存与履约联动规则"
            description="验收为「完好」时对应商品可售库存自动 +1；验收为「损坏」时自动登记损耗台账并不增加可售库存；确认入库后立即触发原路退款审批链路。"
          />

          <div class="panel-actions">
            <el-button type="primary" @click="submitInbound">确认入库</el-button>
            <el-button @click="cancelInbound">取消</el-button>
          </div>
        </el-form>
      </el-card>
    </transition>

    <!-- 查看入库记录弹窗 -->
    <el-dialog v-model="recordDialogVisible" title="入库与验收记录" width="520px">
      <div v-if="selectedRecord" class="record-body">
        <el-descriptions :column="1" border size="small">
          <el-descriptions-item label="售后单号">
            {{ selectedRecord.afterSaleNo }}
          </el-descriptions-item>
          <el-descriptions-item label="原订单号">
            {{ selectedRecord.orderNo }}
          </el-descriptions-item>
          <el-descriptions-item label="商品名称">
            {{ selectedRecord.productTitle }}
          </el-descriptions-item>
          <el-descriptions-item label="验收结果">
            <el-tag
              :type="selectedRecord.inspectionResult === 'INTACT_RESALE' ? 'success' : 'warning'"
              size="small"
            >
              {{ formatInspection(selectedRecord.inspectionResult) }}
            </el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="存放库位">
            {{ selectedRecord.storageLocation || 'A-03-12' }}
          </el-descriptions-item>
          <el-descriptions-item label="入库时间">
            {{ formatTime(selectedRecord.storedAt) }}
          </el-descriptions-item>
          <el-descriptions-item label="退回运单">
            {{ selectedRecord.trackingNo }}
          </el-descriptions-item>
        </el-descriptions>
      </div>
      <template #footer>
        <el-button @click="recordDialogVisible = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.fulfillment-page {
  padding: 8px 4px 24px;
}
.page-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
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
  color: #606266;
  font-size: 13px;
  line-height: 1.5;
}
.table-card {
  margin-bottom: 16px;
}
.mono-code {
  font-family: monospace;
  font-size: 13px;
}
.product-cell {
  display: flex;
  align-items: center;
  gap: 12px;
}
.thumb-img {
  width: 44px;
  height: 44px;
  border-radius: 4px;
  object-fit: cover;
  border: 1px solid #ebeef5;
}
.product-info {
  display: flex;
  flex-direction: column;
}
.product-title {
  font-size: 13px;
  color: #303133;
}
.product-order {
  font-size: 12px;
  color: #909399;
}
.mt-8 {
  margin-top: 8px;
}
.mt-16 {
  margin-top: 16px;
}
.mb-16 {
  margin-bottom: 16px;
}
.inbound-panel {
  border-left: 4px solid #409eff;
  background: #fdfdfd;
}
.panel-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.panel-actions {
  display: flex;
  gap: 12px;
  justify-content: flex-end;
}
.tabs-bar {
  margin-bottom: 16px;
}
:deep(.el-table .highlight-row) {
  background-color: #f0f7ff !important;
}
:deep(.el-table .highlight-row td) {
  background-color: #f0f7ff !important;
}
</style>
