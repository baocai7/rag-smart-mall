<script setup lang="ts">
/**
 * AI 助手工具调用结果卡片组件
 * 展示工具名称、数据来源、执行时间戳、结构化字段列表以及降级警告提示
 */
import { computed } from 'vue'
import type { ToolResult } from '@/types/assistant'

/** 组件入参定义 */
const props = defineProps<{
  /** 工具执行返回的结构化结果对象 */
  result: ToolResult
}>()

/**
 * 计算卡片顶部标题文案
 * 标题跟 source 走：订单/商品详情事实旁路不得写死「MCP」
 */
const heading = computed(() => {
  const source = props.result.source || ''
  if (/订单详情|商品详情|GET \/orders|GET \/products/i.test(source)) return '业务事实查询'
  if (/MCP/i.test(source)) return 'MCP 工具结果'
  return '查询结果'
})
</script>

<template>
  <div class="tool" :class="{ 'is-degraded': result.degraded }">
    <header>
      <p class="typo-micro">{{ heading }}</p>
      <strong>{{ result.toolName }}</strong>
      <span class="typo-micro mono">{{ result.timestamp }}</span>
    </header>
    <p class="typo-caption source">{{ result.source }}</p>
    <dl>
      <div v-for="f in result.fields" :key="f.label">
        <dt>{{ f.label }}</dt>
        <dd>{{ f.value }}</dd>
      </div>
    </dl>
    <p v-if="result.degraded" class="typo-caption warn">查询降级，结果可能不完整</p>
  </div>
</template>

<style scoped>
.tool {
  margin-top: 14px;
  padding: 14px;
  border: 1px solid #dedede;
  border-radius: 8px;
  background: #f5f5f7;
}

.tool.is-degraded {
  border-color: rgba(180, 83, 9, 0.35);
  background: #fff8ec;
}

header {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 8px;
}

header p,
header strong {
  margin: 0;
}

header .typo-micro {
  color: var(--ink-secondary);
}

.mono {
  margin-left: auto;
  font-family: var(--font-mono);
  color: var(--ink-tertiary);
}

.source {
  margin: 6px 0 10px;
}

dl {
  margin: 0;
  display: grid;
  gap: 6px;
}

dl > div {
  display: grid;
  grid-template-columns: 72px 1fr;
  gap: 8px;
  font-size: 13px;
}

dl > div + div {
  padding-top: 6px;
  border-top: 1px solid #dedede;
}

dt {
  color: var(--ink-tertiary);
  font-family: var(--font-mono);
}

dd {
  margin: 0;
  font-weight: 600;
}

.warn {
  margin: 8px 0 0;
  color: var(--warning);
}
</style>
