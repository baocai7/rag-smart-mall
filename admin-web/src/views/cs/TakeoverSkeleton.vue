<script setup lang="ts">
/**
 * B15 会话接管台 —— Day60 后 P1 设计骨架。
 * 对照原型 takeover.html。HUMAN 人工接管流、AI 暂停、工单信息与知识引用建议。
 */
import { ref } from 'vue'

const messageInput = ref('')
</script>

<template>
  <div class="cs-page">
    <header class="page-head">
      <div>
        <p class="micro">客服与质量 · B15</p>
        <h1>会话接管台 · #C-8821</h1>
        <p class="caption">
          设计骨架对照原型 takeover.html。人工接管状态下 AI 暂停插话，提供工单上下文与说明书知识引用辅助。
        </p>
      </div>
      <div class="head-actions">
        <el-tag type="warning" effect="dark">HUMAN 人工接管中 · AI 已暂停</el-tag>
        <el-tooltip content="结束接管 API 未开放" placement="top">
          <span><el-button type="danger" plain size="small" disabled>结束接管</el-button></span>
        </el-tooltip>
      </div>
    </header>

    <el-alert
      type="warning"
      :closable="false"
      show-icon
      class="mb-16"
      title="接口未开放"
      description="无 /admin/cs/takeover 会话接管与实时消息推送 API。本页呈现设计骨架、两栏会话布局与说明书引用辅助约定。"
    />

    <div class="chat-layout">
      <!-- 消息会话主区 -->
      <el-card shadow="never" class="chat-card">
        <div class="chat-messages">
          <div class="msg-item msg-user">
            <div class="msg-avatar">
              <el-icon><User /></el-icon>
            </div>
            <div class="msg-content">
              <div class="bubble">我的耳机连不上电脑，已经重启三次了！！</div>
            </div>
          </div>

          <div class="msg-item msg-assistant">
            <div class="msg-avatar assistant-avatar">
              <el-icon><Service /></el-icon>
            </div>
            <div class="msg-content">
              <div class="bubble">抱歉给你带来困扰。请问是蓝牙搜索不到设备，还是配对后没有声音？</div>
              <p class="negative-note">用户对此回答点踩 ×2 → 触发人工接管</p>
            </div>
          </div>

          <div class="msg-item msg-human-agent">
            <div class="msg-avatar human-avatar">
              <el-icon><Headset /></el-icon>
            </div>
            <div class="msg-content">
              <div class="bubble agent-bubble">
                您好，我是客服小周，已接管本次对话。我看一下您的设备情况——您的电脑是什么系统？
              </div>
            </div>
          </div>
        </div>

        <div class="chat-input-bar">
          <el-input
            v-model="messageInput"
            placeholder="以客服身份回复…（AI 已暂停，不会插话）"
            disabled
          >
            <template #append>
              <el-button disabled>发送</el-button>
            </template>
          </el-input>
        </div>
      </el-card>

      <!-- 侧边辅助信息区 -->
      <div class="sidebar-info">
        <el-card shadow="never" class="mb-14">
          <template #header>
            <strong>工单信息</strong>
          </template>
          <div class="info-row"><span>工单号</span><strong>#C-8821</strong></div>
          <div class="info-row"><span>触发原因</span><span class="text-danger">连续点踩 ×2</span></div>
          <div class="info-row"><span>接管人</span><span>客服-小周</span></div>
          <div class="info-row"><span>接管时间</span><span>20:11:04</span></div>
          <div class="info-row"><span>关联商品</span><span>智听 Pro 降噪耳机</span></div>
        </el-card>

        <el-card shadow="never" class="mb-14">
          <template #header>
            <strong>AI 辅助建议</strong>
          </template>
          <p class="caption line-height-tall">
            该用户会话中，AI 检索到《智听 Pro 说明书》第 6 页「电脑连接故障排查」，低置信度（0.42）未敢直接给出结论，建议按文档第 6 页引导用户重置蓝牙模块。
          </p>
          <el-tooltip content="插入引用 API 未开放" placement="top">
            <span><el-button size="small" style="margin-top: 10px" disabled>插入引用回复</el-button></span>
          </el-tooltip>
        </el-card>

        <el-card shadow="never">
          <template #header>
            <strong>快捷操作（设计约定）</strong>
          </template>
          <div class="quick-actions">
            <el-button size="small" disabled>发送退换货引导</el-button>
            <el-button size="small" disabled>代客申请售后</el-button>
            <el-button size="small" disabled>标记质量问题并转反馈</el-button>
          </div>
        </el-card>
      </div>
    </div>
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
.head-actions {
  display: flex;
  gap: 12px;
  align-items: center;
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
.line-height-tall {
  line-height: 1.6;
}
.mb-14 {
  margin-bottom: 14px;
}
.mb-16 {
  margin-bottom: 16px;
}
.text-danger {
  color: var(--el-color-danger);
}
.chat-layout {
  display: grid;
  grid-template-columns: 1fr 320px;
  gap: 16px;
}
.chat-card {
  display: flex;
  flex-direction: column;
  min-height: 520px;
}
.chat-messages {
  flex: 1;
  overflow-y: auto;
  padding: 12px 4px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.msg-item {
  display: flex;
  gap: 10px;
  align-items: flex-start;
}
.msg-avatar {
  width: 32px;
  height: 32px;
  border-radius: 50%;
  background: var(--el-fill-color);
  display: flex;
  align-items: center;
  justify-content: center;
  color: #606266;
}
.assistant-avatar {
  background: var(--el-color-primary-light-8);
  color: var(--el-color-primary);
}
.human-avatar {
  background: #0071e3;
  color: #fff;
}
.msg-content {
  max-width: 80%;
}
.bubble {
  padding: 10px 14px;
  background: var(--el-fill-color-light);
  border-radius: 12px;
  font-size: 14px;
  line-height: 1.5;
}
.agent-bubble {
  background: #0071e3;
  color: #fff;
}
.negative-note {
  margin: 4px 0 0;
  font-size: 12px;
  color: var(--el-color-danger);
}
.chat-input-bar {
  margin-top: 16px;
  border-top: 1px solid var(--el-border-color-lighter);
  padding-top: 12px;
}
.info-row {
  display: flex;
  justify-content: space-between;
  padding: 6px 0;
  font-size: 13px;
  border-bottom: 1px solid var(--el-border-color-lighter);
}
.info-row:last-child {
  border-bottom: none;
}
.quick-actions {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
@media (max-width: 900px) {
  .chat-layout {
    grid-template-columns: 1fr;
  }
}
</style>
