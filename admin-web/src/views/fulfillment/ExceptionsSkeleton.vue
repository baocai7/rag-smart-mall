<script setup lang="ts">
/**
 * B12 异常订单 —— Day61 设计骨架。
 * 对照原型 exceptions.html。OPEN / PAUSED / RESOLVED 三态流转。
 */
import { ref } from 'vue'

const activeTab = ref('open')
</script>

<template>
  <div class="fulfillment-page">
    <header class="page-head">
      <div>
        <p class="micro">订单履约 · B12</p>
        <h1>异常订单</h1>
        <p class="caption">
          设计骨架对照原型 exceptions.html。OPEN / PAUSED / RESOLVED 三态流转，处理缺货、物流中断与地址异常。
        </p>
      </div>
    </header>

    <el-alert
      type="warning"
      :closable="false"
      show-icon
      class="mb-16"
      title="接口未开放"
      description="无 /admin/fulfillment/exceptions 接口。履约主链路（待履约队列、发货、库存调整）已接通真实 API，本页呈现异常状态流转与操作约定骨架。"
    />

    <el-tabs v-model="activeTab" type="card">
      <el-tab-pane label="待处理 (0)" name="open">
        <el-empty description="暂无待处理异常订单（需后端异常订单流转 API 支持）" />
      </el-tab-pane>

      <el-tab-pane label="挂起 (0)" name="paused">
        <el-empty description="暂无挂起状态异常订单" />
      </el-tab-pane>

      <el-tab-pane label="已解决" name="resolved">
        <div class="resolved-note">
          <el-card shadow="never">
            <h3>异常订单归档规则（设计约定）</h3>
            <p class="caption">已解决的异常会保留完整处理记录（操作人、时间、方式），可在审计日志中追溯。</p>
          </el-card>
        </div>
      </el-tab-pane>
    </el-tabs>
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
.resolved-note {
  margin-top: 12px;
}
.resolved-note h3 {
  margin: 0 0 8px;
  font-size: 16px;
}
</style>
