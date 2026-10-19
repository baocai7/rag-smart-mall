<script setup lang="ts">
/**
 * B17 反馈标注 —— Day60 后 P1 设计骨架。
 * 对照原型 feedback.html。点踩反馈关联 traceId，标注后进入知识修复或 Prompt 优化。
 */
import { ref } from 'vue'

const activeTab = ref('todo')
</script>

<template>
  <div class="cs-page">
    <header class="page-head">
      <div>
        <p class="micro">客服与质量 · B17</p>
        <h1>反馈标注</h1>
        <p class="caption">
          设计骨架对照原型 feedback.html。点踩反馈关联 traceId，标注后闭环进入知识库修复或 Prompt 调优流程。
        </p>
      </div>
    </header>

    <el-alert
      type="warning"
      :closable="false"
      show-icon
      class="mb-16"
      title="接口未开放"
      description="无 /admin/ai/issues 或反馈标注工作台 API。展示点踩反馈卡片结构、traceId 关联与标注类别约定。"
    />

    <el-tabs v-model="activeTab" type="card">
      <el-tab-pane label="待标注 (2)" name="todo">
        <el-card shadow="never" class="feedback-card mb-12">
          <div class="card-top">
            <el-tag type="danger" effect="plain">👎 点踩</el-tag>
            <span class="caption">traceId: tr-20260901-08f2 · 今天 18:42 · AI 助手全页</span>
          </div>
          <el-alert
            type="warning"
            :closable="false"
            class="dialog-box"
          >
            <template #title>
              <div class="dialog-text">
                <p><strong>用户问：</strong>智听 Pro 能连 Switch 吗？</p>
                <p><strong>AI 答：</strong>「支持蓝牙连接的设备都可以使用。」——用户点踩并留言：「答非所问，Switch 蓝牙音频有限制」</p>
              </div>
            </template>
          </el-alert>
          <div class="chips-row">
            <span class="caption">标注为：</span>
            <el-button size="small" round disabled>知识缺失</el-button>
            <el-button size="small" round disabled>检索召回错误</el-button>
            <el-button size="small" round disabled>回答质量差</el-button>
            <el-button size="small" round disabled>无效反馈</el-button>
          </div>
        </el-card>

        <el-card shadow="never" class="feedback-card">
          <div class="card-top">
            <el-tag type="danger" effect="plain">👎 点踩</el-tag>
            <span class="caption">traceId: tr-20260901-07a1 · 今天 17:15 · 商品详情抽屉</span>
          </div>
          <el-alert
            type="warning"
            :closable="false"
            class="dialog-box"
          >
            <template #title>
              <div class="dialog-text">
                <p><strong>用户问：</strong>这个键盘有背光吗？</p>
                <p><strong>AI 答：</strong>引用《K87 说明书》回答「支持三段式背光」。<strong>用户反馈：商品页规格表写的是无背光。</strong></p>
              </div>
            </template>
          </el-alert>
          <div class="chips-row">
            <span class="caption">标注为：</span>
            <el-button size="small" round disabled>数据冲突</el-button>
            <el-button size="small" round disabled>检索召回错误</el-button>
            <el-button size="small" round disabled>无效反馈</el-button>
          </div>
        </el-card>
      </el-tab-pane>

      <el-tab-pane label="已标注" name="done">
        <el-empty description="今日已标注 0 条（需后端标注归档 API 支持）" />
      </el-tab-pane>
    </el-tabs>
  </div>
</template>

<style scoped>
.cs-page {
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
.mb-12 {
  margin-bottom: 12px;
}
.mb-16 {
  margin-bottom: 16px;
}
.feedback-card {
  border-left: 3px solid var(--el-color-danger);
}
.card-top {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 10px;
}
.dialog-box {
  margin: 10px 0;
}
.dialog-text p {
  margin: 4px 0;
  font-size: 13px;
  line-height: 1.5;
}
.chips-row {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
  align-items: center;
  margin-top: 10px;
}
</style>
