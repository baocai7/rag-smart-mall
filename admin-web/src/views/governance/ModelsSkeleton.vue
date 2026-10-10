<script setup lang="ts">
/**
 * B22 模型 / Prompt —— Day60 设计骨架。
 * 无 Admin API：不渲染演示档案、不写死供应商/模型名/维度，按钮全部禁用。
 */
</script>

<template>
  <div class="gov-page">
    <header class="page-head">
      <div>
        <p class="micro">平台治理 · B22</p>
        <h1>模型 / Prompt 配置</h1>
        <p class="caption">
          设计骨架对照原型 models.html。密钥永不回显；激活前须草稿测试通过——上述规则待后端档案
          API 开放后实现，本页不假装已配置。
        </p>
      </div>
    </header>

    <el-alert
      type="warning"
      :closable="false"
      show-icon
      class="mb-16"
      title="接口未开放"
      description="无 GET/POST /admin/models 或 /admin/prompts。下列区块仅为布局与字段约定，无列表数据、无写入。"
    />

    <div class="grid-2">
      <el-card shadow="never">
        <template #header>
          <div class="card-head">
            <strong>模型档案</strong>
            <el-tooltip content="创建档案接口未开放" placement="top">
              <span><el-button size="small" disabled>＋ 新增</el-button></span>
            </el-tooltip>
          </div>
        </template>
        <el-empty description="无档案列表接口；不展示演示 ACTIVE/备用档案">
          <template #description>
            <p class="empty-desc">
              预期字段（开放后）：供应商、模型名、向量维度、Chat/Embedding 范围、密钥末四位、状态。页面不得写死供应商或维度（OQ-01/02）。
            </p>
          </template>
        </el-empty>
      </el-card>

      <el-card shadow="never">
        <template #header>
          <div class="card-head">
            <strong>Prompt 版本</strong>
            <el-tooltip content="新建版本接口未开放" placement="top">
              <span><el-button type="primary" size="small" disabled>＋ 新建版本</el-button></span>
            </el-tooltip>
          </div>
        </template>
        <el-table :data="[]" empty-text="无 Prompt 版本接口">
          <el-table-column label="版本" width="100" />
          <el-table-column label="场景" min-width="140" />
          <el-table-column label="状态" width="100" />
          <el-table-column label="测试" min-width="120" />
          <el-table-column label="操作" width="120" />
        </el-table>
        <p class="hint">
          激活规则（设计约定）：草稿须在黄金集达标后方可激活；激活/回滚记审计。当前无测试与激活 API。
        </p>
      </el-card>
    </div>
  </div>
</template>

<style scoped>
.gov-page {
  padding: 8px 4px 24px;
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
.grid-2 {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
}
.card-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.empty-desc {
  margin: 0;
  max-width: 320px;
  font-size: 13px;
  color: #909399;
  line-height: 1.5;
}
.hint {
  margin: 12px 0 0;
  font-size: 12px;
  color: #909399;
  line-height: 1.5;
}
@media (max-width: 960px) {
  .grid-2 {
    grid-template-columns: 1fr;
  }
}
</style>
