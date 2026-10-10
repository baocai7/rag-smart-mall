<script setup lang="ts">
/**
 * B23 MCP 工具策略 —— Day60 设计骨架。
 * 无 Admin API：不展示调用次数/ACTIVE 演示行；仅列出首期只读策略约定。
 */

/** 首期设计约定的工具名（文档/原型），非运行时 allowlist 事实 */
const PLANNED_TOOLS = [
  {
    name: 'getProductRealtimeInfo',
    purpose: '商品实时价格与可售库存（只读）',
    schema: 'productId/skuId → price, available',
  },
  {
    name: 'getOrderStatus',
    purpose: '本人订单状态与物流事件（只读）',
    schema: 'orderNo → status, events',
  },
  {
    name: 'estimateDelivery',
    purpose: '配送时效估算（只读）',
    schema: 'warehouseId, region → eta',
  },
] as const
</script>

<template>
  <div class="gov-page">
    <header class="page-head">
      <div>
        <p class="micro">平台治理 · B23</p>
        <h1>MCP 工具策略</h1>
        <p class="caption">
          设计骨架对照原型 mcp.html。首期策略约定：只读 allowlist，禁止写操作。本页不宣称工具已上线或有调用量。
        </p>
      </div>
      <el-tag type="info">策略草案 · 非运行态</el-tag>
    </header>

    <el-alert
      type="warning"
      :closable="false"
      show-icon
      class="mb-16"
      title="接口未开放"
      description="无 /admin/mcp/tools 或调用日志 API。下表为计划中的只读工具清单，状态一律「未接入」，无今日调用数。"
    />

    <el-card shadow="never">
      <el-table :data="[...PLANNED_TOOLS]" stripe>
        <el-table-column label="工具" min-width="200">
          <template #default="{ row }">
            <strong>{{ row.name }}</strong>
          </template>
        </el-table-column>
        <el-table-column label="说明" min-width="200" prop="purpose" />
        <el-table-column label="Schema（约定）" min-width="220">
          <template #default="{ row }">
            <code class="schema">{{ row.schema }}</code>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <el-tag size="small" type="info">未接入</el-tag>
        </el-table-column>
        <el-table-column label="操作" width="100">
          <el-tooltip content="调用日志接口未开放" placement="top">
            <span><el-button link type="primary" disabled>日志</el-button></span>
          </el-tooltip>
        </el-table-column>
      </el-table>
      <p class="hint">写操作类工具（下单、改库存、发货等）不在首期范围，开放后仍须默认禁用。</p>
    </el-card>

    <el-card shadow="never" class="mt-16">
      <template #header><strong>调用安全规则（设计约定）</strong></template>
      <ul class="rules">
        <li>订单类工具强制校验会话身份，仅本人数据；越权按不存在处理。</li>
        <li>工具结果须带数据查询时间，避免被当成无时间戳的实时事实。</li>
        <li>单会话调用上限与审计表（如 ai_mcp_call）待后端落地后联调。</li>
        <li>C 端当前物流/库存旁路为业务事实查询，不宣称 MCP 传输已接通。</li>
      </ul>
    </el-card>
  </div>
</template>

<style scoped>
.gov-page {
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
.mt-16 {
  margin-top: 16px;
}
.schema {
  font-size: 12px;
}
.hint {
  margin: 12px 0 0;
  font-size: 12px;
  color: #909399;
}
.rules {
  margin: 0;
  padding-left: 1.2em;
  font-size: 14px;
  line-height: 1.8;
  color: #606266;
}
</style>
