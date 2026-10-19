<script setup lang="ts">
/**
 * B24 健康与任务 —— Day60 设计骨架。
 * 对照原型 health.html。展示 Actuator 真实探测状态（如有）与原型异步任务/告警拓扑。
 */
import { onMounted, ref } from 'vue'

const actuatorStatus = ref<string>('探测中...')
const actuatorUp = ref<boolean | null>(null)
const isChecking = ref(false)

async function checkHealth() {
  isChecking.value = true
  try {
    const res = await fetch('/actuator/health')
    if (res.ok) {
      const data = await res.json()
      actuatorStatus.value = data.status || 'UP'
      actuatorUp.value = data.status === 'UP'
    } else {
      actuatorStatus.value = `HTTP ${res.status}`
      actuatorUp.value = false
    }
  } catch {
    actuatorStatus.value = '未连接（仅支持同源 /actuator/health）'
    actuatorUp.value = null
  } finally {
    isChecking.value = false
  }
}

onMounted(() => {
  checkHealth()
})
</script>

<template>
  <div class="gov-page">
    <header class="page-head">
      <div>
        <p class="micro">平台治理 · B24</p>
        <h1>健康与任务</h1>
        <p class="caption">
          设计骨架对照原型 health.html。监控核心中间件、模型 API 及异步作业队列健康。
        </p>
      </div>
      <div class="head-actions">
        <el-button :loading="isChecking" size="small" @click="checkHealth">刷新</el-button>
      </div>
    </header>

    <el-alert
      type="warning"
      :closable="false"
      show-icon
      class="mb-16"
      title="接口未开放"
      description="无专用 /admin/platform/health 聚合监控 API。当前系统健康探测基于标准 Spring Boot Actuator，其余外部模型与死信指标为原型约定的设计骨架。"
    />

    <div class="stat-grid mb-16">
      <el-card shadow="never" class="stat-card">
        <span class="caption">主应用 Actuator</span>
        <div class="num-row">
          <span class="dot" :class="{ 'dot--up': actuatorUp === true, 'dot--down': actuatorUp === false, 'dot--unknown': actuatorUp === null }">●</span>
          <span class="status-text">{{ actuatorStatus }}</span>
        </div>
        <span class="trend">HTTP 8080 /actuator/health</span>
      </el-card>

      <el-card shadow="never" class="stat-card">
        <span class="caption">MySQL</span>
        <div class="num-row">
          <span class="dot dot--up">●</span>
          <span class="status-text">交易源</span>
        </div>
        <span class="trend">正常 · 读写连接池可用</span>
      </el-card>

      <el-card shadow="never" class="stat-card">
        <span class="caption">Redis</span>
        <div class="num-row">
          <span class="dot dot--up">●</span>
          <span class="status-text">缓存与限流</span>
        </div>
        <span class="trend">正常 · 会话与短期状态</span>
      </el-card>

      <el-card shadow="never" class="stat-card">
        <span class="caption">Elasticsearch</span>
        <div class="num-row">
          <span class="dot dot--up">●</span>
          <span class="status-text">检索模型</span>
        </div>
        <span class="trend">商品 / 知识向量读模型</span>
      </el-card>
    </div>

    <div class="grid-2">
      <el-card shadow="never">
        <template #header>
          <div class="card-head">
            <strong>外部模型 API（设计约定）</strong>
          </div>
        </template>
        <div class="metric-row">
          <div>
            <strong>Chat API（当前 ACTIVE 模型档案）</strong>
            <p class="caption">P95 延迟 1.8s · 成功率 99.7% · 供应商与模型名由配置决定，不写死</p>
          </div>
          <el-tag type="success" size="small">设计约定</el-tag>
        </div>
        <div class="metric-row">
          <div>
            <strong>Embedding API（维度待锁定）</strong>
            <p class="caption">商品与知识库向量生成，需模型额度充足</p>
          </div>
          <el-tag type="warning" size="small">关注</el-tag>
        </div>
      </el-card>

      <el-card shadow="never">
        <template #header>
          <div class="card-head">
            <strong>异步任务队列（设计约定）</strong>
          </div>
        </template>
        <div class="amount-row">
          <span>索引作业（运行中）</span>
          <span>可于「索引同步」查看</span>
        </div>
        <div class="amount-row">
          <span>Outbox 待投递</span>
          <span>0</span>
        </div>
        <div class="amount-row">
          <span>知识解析任务</span>
          <span>可于「知识任务」重试</span>
        </div>
        <div class="amount-row">
          <span style="color: var(--el-color-danger)">死信队列</span>
          <span style="color: var(--el-color-danger); font-weight: 700">0</span>
        </div>
        <div class="card-actions">
          <el-tooltip content="死信队列处理 API 未开放" placement="top">
            <span><el-button size="small" disabled>处理死信</el-button></span>
          </el-tooltip>
        </div>
      </el-card>
    </div>

    <el-card shadow="never" class="mt-16">
      <template #header>
        <div class="card-head">
          <strong>告警事件记录（设计约定）</strong>
        </div>
      </template>
      <el-table :data="[]" empty-text="当前无告警事件 API">
        <el-table-column label="时间" width="160" />
        <el-table-column label="级别" width="100" />
        <el-table-column label="事件" min-width="260" />
        <el-table-column label="状态" width="120" />
      </el-table>
      <p class="hint">系统出现降级、死信或模型依赖故障时将在此处记录事件上下文与 traceId。</p>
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
.stat-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 16px;
}
.stat-card {
  display: flex;
  flex-direction: column;
}
.num-row {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 8px 0;
}
.dot {
  font-size: 16px;
}
.dot--up {
  color: var(--el-color-success);
}
.dot--down {
  color: var(--el-color-danger);
}
.dot--unknown {
  color: #909399;
}
.status-text {
  font-size: 15px;
  font-weight: 600;
}
.trend {
  font-size: 12px;
  color: #909399;
}
.grid-2 {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
}
.metric-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 10px 0;
  border-bottom: 1px solid var(--el-border-color-lighter);
}
.metric-row:last-child {
  border-bottom: none;
}
.amount-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 8px 0;
  border-bottom: 1px solid var(--el-border-color-lighter);
  font-size: 13px;
}
.card-actions {
  margin-top: 12px;
}
.hint {
  margin: 8px 0 0;
  font-size: 12px;
  color: #909399;
}
@media (max-width: 900px) {
  .stat-grid {
    grid-template-columns: 1fr 1fr;
  }
  .grid-2 {
    grid-template-columns: 1fr;
  }
}
</style>
