<script setup lang="ts">
/**
 * B13 退货入库 —— Day61 设计骨架。
 * 对照原型 returns.html。规则：售后单「审核通过」后才允许入库登记。
 */
import { ref } from 'vue'

const showInBox = ref(false)
const inspectionResult = ref('完好可二次销售')
const returnQuantity = ref(1)
const storageLocation = ref('')
</script>

<template>
  <div class="fulfillment-page">
    <header class="page-head">
      <div>
        <p class="micro">订单履约 · B13</p>
        <h1>退货入库</h1>
        <p class="caption">
          设计骨架对照原型 returns.html。规则：售后单「审核通过」后才允许入库登记。
        </p>
      </div>
    </header>

    <el-alert
      type="warning"
      :closable="false"
      show-icon
      class="mb-16"
      title="接口未开放"
      description="无 /admin/fulfillment/returns 接口。退货入库登记将联动库存余额、损耗流水及退款事实，当前暂无后端 API 支持。"
    />

    <el-card shadow="never">
      <el-table :data="[]" empty-text="当前无待入库售后单" stripe>
        <el-table-column label="售后单" width="160" />
        <el-table-column label="商品" min-width="200" />
        <el-table-column label="退货原因" width="140" />
        <el-table-column label="售后状态" width="120" />
        <el-table-column label="退回物流" width="180" />
        <el-table-column label="入库状态" width="120" />
        <el-table-column label="操作" width="120">
          <template #default>
            <el-tooltip content="入库登记 API 未开放" placement="top">
              <span><el-button link type="primary" disabled>登记入库</el-button></span>
            </el-tooltip>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <!-- 入库登记面板（设计骨架） -->
    <el-card v-if="showInBox" shadow="never" class="in-box-card mt-16">
      <template #header>
        <div class="card-head">
          <strong>入库登记（设计约定）</strong>
        </div>
      </template>
      <div class="grid-3">
        <div class="field-item">
          <label>验收结果</label>
          <el-select v-model="inspectionResult" disabled style="width: 100%">
            <el-option label="完好可二次销售" value="完好可二次销售" />
            <el-option label="包装破损" value="包装破损" />
            <el-option label="商品损坏（转损耗）" value="商品损坏（转损耗）" />
          </el-select>
        </div>
        <div class="field-item">
          <label>入库数量</label>
          <el-input-number v-model="returnQuantity" :min="1" disabled style="width: 100%" />
        </div>
        <div class="field-item">
          <label>存放库位</label>
          <el-input v-model="storageLocation" placeholder="如 A-03-12" disabled />
        </div>
      </div>
      <div class="retention-notice mt-12 mb-12">
        <el-alert
          type="info"
          :closable="false"
          show-icon
          title="库存联动规则"
          description="入库后库存自动 +1（版本校验），并触发退款流程；验收为「损坏」时转入损耗流水而非可售库存。"
        />
      </div>
      <div class="actions">
        <el-tooltip content="入库 API 未开放" placement="top">
          <span><el-button type="primary" size="small" disabled>确认入库</el-button></span>
        </el-tooltip>
        <el-button size="small" @click="showInBox = false">取消</el-button>
      </div>
    </el-card>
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
  color: #909399;
  font-size: 13px;
}
.mb-16 {
  margin-bottom: 16px;
}
.mb-12 {
  margin-bottom: 12px;
}
.mt-12 {
  margin-top: 12px;
}
.mt-16 {
  margin-top: 16px;
}
.grid-3 {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 16px;
}
.field-item label {
  display: block;
  font-size: 13px;
  color: #606266;
  margin-bottom: 6px;
}
.actions {
  display: flex;
  gap: 10px;
}
@media (max-width: 900px) {
  .grid-3 {
    grid-template-columns: 1fr;
  }
}
</style>
