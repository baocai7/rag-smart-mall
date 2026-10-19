<script setup lang="ts">
/**
 * B25 审计日志 —— Day60 设计骨架。
 * 对照原型 audit.html。设计结构为只读追加日志，按 traceId / 资源 / 操作人筛选。
 */
import { ref } from 'vue'

const showExportBox = ref(false)
const exportReason = ref('')
const desensitizePolicy = ref('手机号/邮箱脱敏')

const filterForm = ref({
  keyword: '',
  actionType: '',
  result: '',
  date: '',
})
</script>

<template>
  <div class="gov-page">
    <header class="page-head">
      <div>
        <p class="micro">平台治理 · B25</p>
        <h1>审计日志</h1>
        <p class="caption">
          设计骨架对照原型 audit.html。全量管理端操作留痕，支持 traceId 全链路追溯与敏感字段脱敏。
        </p>
      </div>
      <div class="head-actions">
        <el-button
          type="danger"
          plain
          size="small"
          @click="showExportBox = !showExportBox"
        >
          导出（需理由）
        </el-button>
      </div>
    </header>

    <el-alert
      type="warning"
      :closable="false"
      show-icon
      class="mb-16"
      title="接口未开放"
      description="无 GET /admin/platform/audit 或审计导出 API。下列列表与筛选为设计约定与原型展示，无假造的运行时日志数据。"
    />

    <!-- 高风险导出申请弹层/区域 -->
    <el-card v-if="showExportBox" shadow="never" class="export-card mb-16">
      <template #header>
        <div class="card-head text-danger">
          <strong>高风险操作：导出审计日志</strong>
        </div>
      </template>
      <div class="grid-2">
        <div class="field-item">
          <label>导出理由 <span class="required">*</span></label>
          <el-input v-model="exportReason" placeholder="如：毕设验收材料 / 安全合规检查" disabled />
        </div>
        <div class="field-item">
          <label>脱敏策略</label>
          <el-select v-model="desensitizePolicy" disabled style="width: 100%">
            <el-option label="手机号/邮箱脱敏" value="手机号/邮箱脱敏" />
            <el-option label="全部脱敏" value="全部脱敏" />
          </el-select>
        </div>
      </div>
      <div class="mt-12">
        <el-tooltip content="审计导出 API 未开放" placement="top">
          <span><el-button type="danger" size="small" disabled>确认导出</el-button></span>
        </el-tooltip>
      </div>
    </el-card>

    <!-- 筛选面板 -->
    <el-card shadow="never" class="filter-card mb-16">
      <div class="filter-row">
        <el-input
          v-model="filterForm.keyword"
          placeholder="操作人 / 资源 / traceId"
          clearable
          style="width: 240px"
          disabled
        />
        <el-select
          v-model="filterForm.actionType"
          placeholder="全部操作类型"
          clearable
          style="width: 160px"
          disabled
        >
          <el-option label="商品发布" value="商品发布" />
          <el-option label="知识回滚" value="知识回滚" />
          <el-option label="库存调整" value="库存调整" />
          <el-option label="发货" value="发货" />
          <el-option label="人工接管" value="人工接管" />
          <el-option label="配置变更" value="配置变更" />
        </el-select>
        <el-select
          v-model="filterForm.result"
          placeholder="全部结果"
          clearable
          style="width: 120px"
          disabled
        >
          <el-option label="成功" value="成功" />
          <el-option label="失败" value="失败" />
        </el-select>
        <el-date-picker
          v-model="filterForm.date"
          type="date"
          placeholder="选择日期"
          style="width: 160px"
          disabled
        />
        <el-tooltip content="查询 API 未开放" placement="top">
          <span><el-button size="small" disabled>查询</el-button></span>
        </el-tooltip>
      </div>
    </el-card>

    <el-card shadow="never">
      <el-table :data="[]" empty-text="当前无审计日志 API 数据" stripe>
        <el-table-column label="时间" width="160" />
        <el-table-column label="操作人" width="140" />
        <el-table-column label="操作" min-width="160" />
        <el-table-column label="资源" min-width="180" />
        <el-table-column label="结果" width="100" />
        <el-table-column label="traceId" width="180" />
      </el-table>
    </el-card>

    <div class="retention-notice mt-16">
      <el-alert
        type="info"
        :closable="false"
        show-icon
        title="审计留痕规则"
        description="审计日志为只读追加结构，任何人（含平台管理员）不可修改或删除；保留期 3 年。所有变更操作均需携带 X-Trace-Id 记录。"
      />
    </div>
  </div>
</template>

<style scoped>
.gov-page {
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
.mt-12 {
  margin-top: 12px;
}
.mt-16 {
  margin-top: 16px;
}
.text-danger {
  color: var(--el-color-danger);
}
.export-card {
  border-color: var(--el-color-danger-light-7);
  background-color: var(--el-color-danger-light-9);
}
.grid-2 {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
}
.field-item label {
  display: block;
  font-size: 13px;
  color: #606266;
  margin-bottom: 6px;
}
.required {
  color: var(--el-color-danger);
  font-weight: bold;
}
.filter-row {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: center;
}
@media (max-width: 900px) {
  .grid-2 {
    grid-template-columns: 1fr;
  }
}
</style>
