<script setup lang="ts">
/**
 * 管理端工作台首页（Dashboard）
 * 按当前管理员角色过滤入口；指标数值、脉冲和任务均为此文件中的固定演示数据，不是实时运营统计。
 */
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const router = useRouter()

/**
 * 计算当前登录管理员可见的运营概览卡片列表
 * 根据用户所属角色（ADMIN / WAREHOUSE / OPS / CS）过滤对应的业务快捷入口卡片。
 */
const cards = computed(() => {
  const all = [
    {
      title: '待履约订单',
      value: '12',
      desc: '支付完成待拣货',
      path: '/admin/fulfillment/queue',
      roles: ['ADMIN', 'WAREHOUSE'] as const,
    },
    {
      title: '失败索引任务',
      value: '3',
      desc: '可重试的知识/商品同步',
      path: '/admin/catalog/sync',
      roles: ['ADMIN', 'OPS'] as const,
    },
    {
      title: '未解决咨询',
      value: '7',
      desc: '含工具失败与低满意度',
      path: '/admin/support/inbox',
      roles: ['ADMIN', 'CS'] as const,
    },
    {
      title: '依赖健康',
      value: '3/4',
      desc: 'MCP 演示为降级态',
      path: '/admin/platform/health',
      roles: ['ADMIN'] as const,
    },
  ]
  return all.filter((c) => auth.hasAdminRole(...c.roles))
})

/** 用于页面布局展示的固定活跃度示例，不采集系统运行指标。 */
const pulse = [
  { label: '订单', value: 74, color: 'var(--brand)' },
  { label: '商品', value: 58, color: 'var(--ai)' },
  { label: '知识', value: 86, color: 'var(--action)' },
  { label: '客服', value: 42, color: '#ffffff' },
  { label: 'MCP', value: 64, color: 'rgba(255,255,255,0.55)' },
]

/** 固定的运营与巡检任务示例，不与实际任务队列同步。 */
const tasks = [
  { code: 'SYNC-204', title: '商品索引增量同步', status: '运行中', tone: 'info' },
  { code: 'RAG-118', title: '知识源解析待复核', status: '待处理', tone: 'warning' },
  { code: 'FUL-077', title: '仓库异常订单确认', status: '高优先', tone: 'danger' },
]

/**
 * 跳转至指定的管理端业务页面
 * @param path 目标路由路径
 */
function go(path: string) {
  router.push(path)
}
</script>

<template>
  <div class="dash">
      <div class="dash__head">
        <div>
          <p class="typo-micro eyebrow">运营概览</p>
          <h1 class="typo-h1">你好，{{ auth.adminUser?.displayName }}</h1>
          <p class="typo-caption">
            角色：{{ auth.adminUser?.roles.join(' / ') }} · 当前视图按权限实时裁剪
          </p>
        </div>
        <div class="dash__stamp">
          <span class="typo-micro">运营状态</span>
          <strong>09:42:18</strong>
          <span class="typo-caption">实时更新·华东区</span>
        </div>
      </div>

    <div class="dash__grid">
      <button
        v-for="card in cards"
        :key="card.title"
        type="button"
        class="dash-card"
        @click="go(card.path)"
      >
        <span class="dash-card__index typo-micro">智购数据</span>
        <p class="typo-caption">{{ card.title }}</p>
        <strong>{{ card.value }}</strong>
        <span class="typo-caption dash-card__desc">{{ card.desc }}</span>
        <span class="dash-card__arrow" aria-hidden="true">↗</span>
      </button>
    </div>

    <div v-if="cards.length" class="dash__workspace">
      <section class="dash-panel dash-panel--dark">
        <div class="dash-panel__head">
          <div>
            <p class="typo-micro">系统运行状态</p>
            <h2>今日运行概览</h2>
          </div>
          <span class="status-tag status-tag--success">运行正常</span>
        </div>
        <div class="pulse-bars" aria-label="系统运行信号">
          <div v-for="item in pulse" :key="item.label" class="pulse-bar">
            <div class="pulse-bar__track">
              <span :style="{ height: item.value + '%', background: item.color }" />
            </div>
            <strong>{{ item.value }}%</strong>
            <span>{{ item.label }}</span>
          </div>
        </div>
        <div class="dash-panel__foot">
          <span class="typo-caption">上次巡检 2 分钟前</span>
          <span class="typo-micro">最后检查记录</span>
        </div>
      </section>

      <section class="dash-panel dash-panel--tasks">
        <div class="dash-panel__head">
          <div>
            <p class="typo-micro">待办事项</p>
            <h2>下一步动作</h2>
          </div>
          <el-button text @click="go('/admin/platform/health')">查看全部 →</el-button>
        </div>
        <div class="task-list">
          <button
            v-for="task in tasks"
            :key="task.code"
            class="task"
            type="button"
            @click="go('/admin/platform/health')"
          >
            <span class="task__code typo-micro">{{ task.code }}</span>
            <strong>{{ task.title }}</strong>
            <span class="status-tag" :class="'status-tag--' + task.tone">{{ task.status }}</span>
          </button>
        </div>
      </section>
    </div>

    <el-empty v-if="!cards.length" description="当前角色无可视概览，请联系管理员授权" />
  </div>
</template>

<style scoped>
.dash__head {
  display: flex;
  justify-content: space-between;
  gap: 24px;
  margin-bottom: 24px;
  padding: 8px 0 18px;
  border-bottom: 1px solid var(--border);
}

.eyebrow {
  margin: 0 0 6px;
  color: var(--ai);
}

h1 {
  margin: 0 0 7px;
}

.dash__stamp {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 3px;
  min-width: 150px;
}

.dash__stamp .typo-micro {
  color: var(--brand);
}

.dash__stamp strong {
  font: 800 22px/1 var(--font-sans);
}

.dash__stamp .typo-caption {
  margin: 0;
}

.dash__grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 14px;
}

.dash-card {
  position: relative;
  min-height: 168px;
  text-align: left;
  border: 1px solid var(--border);
  background: var(--bg-surface);
  border-radius: var(--radius-xl);
  padding: 18px;
  cursor: pointer;
  display: flex;
  flex-direction: column;
  gap: 8px;
  box-shadow: var(--shadow-sm);
  transition: border-color 0.16s ease, transform 0.16s ease, box-shadow 0.16s ease;
}

.dash-card:hover {
  border-color: var(--brand);
  transform: translateY(-3px);
  box-shadow: var(--shadow-md);
}

.dash-card__index {
  color: var(--ai);
}

.dash-card p,
.dash-card span {
  margin: 0;
}

.dash-card strong {
  font-size: 34px;
  font-family: var(--font-sans);
  color: var(--ink);
}

.dash-card__desc {
  max-width: 18em;
}

.dash-card__arrow {
  position: absolute;
  right: 16px;
  bottom: 14px;
  color: var(--action);
  font: 700 22px/1 var(--font-sans);
}

.dash__workspace {
  display: grid;
  grid-template-columns: 1.1fr 0.9fr;
  gap: 14px;
  margin-top: 14px;
}

.dash-panel {
  min-height: 306px;
  padding: 20px;
  border: 1px solid var(--border);
  border-radius: var(--radius-xl);
  box-shadow: var(--shadow-sm);
}

.dash-panel--dark {
  color: #fff;
  background: var(--brand);
}

.dash-panel--tasks {
  background: var(--bg-surface);
}

.dash-panel__head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 12px;
}

.dash-panel__head p,
.dash-panel__head h2 {
  margin: 0;
}

.dash-panel--dark .dash-panel__head p {
  color: rgba(255, 255, 255, 0.62);
  font-family: var(--font-mono);
}

.dash-panel__head h2 {
  margin-top: 5px;
  font-size: 20px;
}

.pulse-bars {
  display: flex;
  align-items: end;
  justify-content: space-around;
  gap: 14px;
  height: 190px;
  margin-top: 18px;
  padding: 0 8px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.12);
}

.pulse-bar {
  display: flex;
  flex: 1;
  flex-direction: column;
  align-items: center;
  justify-content: end;
  gap: 6px;
  height: 100%;
  font-family: var(--font-sans);
  font-size: 11px;
}

.pulse-bar__track {
  display: flex;
  align-items: end;
  width: min(100%, 34px);
  height: 142px;
  background: rgba(255, 255, 255, 0.1);
  border: 1px solid rgba(255, 255, 255, 0.12);
}

.pulse-bar__track span {
  display: block;
  width: 100%;
}

.pulse-bar strong {
  font-size: 12px;
}

.pulse-bar > span {
  color: rgba(255, 255, 255, 0.62);
}

.dash-panel__foot {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  margin-top: 13px;
}

.dash-panel--dark .dash-panel__foot .typo-caption {
  color: rgba(255, 255, 255, 0.56);
}

.task-list {
  margin-top: 16px;
}

.task {
  display: grid;
  grid-template-columns: 84px minmax(0, 1fr) auto;
  align-items: center;
  gap: 10px;
  width: 100%;
  min-height: 66px;
  padding: 10px 0;
  text-align: left;
  border: 0;
  border-top: 1px solid var(--border-light);
  background: transparent;
  cursor: pointer;
}

.task:first-child {
  border-top-color: var(--border-strong);
}

.task:hover strong {
  color: var(--brand);
}

.task__code {
  color: var(--ink-tertiary);
}

.task .status-tag {
  white-space: nowrap;
}

@media (max-width: 1100px) {
  .dash__grid {
    grid-template-columns: repeat(2, 1fr);
  }

  .dash__workspace {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 620px) {
  .dash__head {
    align-items: flex-start;
    flex-direction: column;
  }

  .dash__stamp {
    align-items: flex-start;
  }

  .dash__grid {
    grid-template-columns: 1fr;
  }

  .dash-card {
    min-height: 132px;
  }

  .task {
    grid-template-columns: 1fr auto;
  }

  .task__code {
    grid-column: 1 / -1;
  }
}
</style>
