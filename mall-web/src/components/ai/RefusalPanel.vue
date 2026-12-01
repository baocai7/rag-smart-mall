<script setup lang="ts">
/**
 * AI 拒答提示面板组件
 * 以警示框展示调用方提供的拒答文案；是否缺少依据或超出范围由上游判断。
 */

/** 组件入参定义 */
defineProps<{
  /** 拒答说明文案 */
  text: string
  /** 可选插图资源地址 */
  illustration?: string
}>()
</script>

<template>
  <div class="refusal" role="alert">
    <img v-if="illustration" :src="illustration" alt="空白知识文档与暂停生成标记" loading="lazy" />
    <p class="typo-micro">无检索依据</p>
    <strong>无法基于当前知识库作答</strong>
    <p>{{ text }}</p>
  </div>
</template>

<style scoped>
.refusal {
  padding: 16px;
  border-radius: 8px;
  border: 1px solid rgba(185, 28, 28, 0.25);
  background: #fff5f5;
  color: var(--danger);
}

.refusal img {
  display: block;
  width: min(100%, 220px);
  aspect-ratio: 3 / 2;
  object-fit: contain;
  margin: 0 auto 10px;
  border-radius: 8px;
}

.refusal p,
.refusal strong {
  margin: 0;
}

.refusal .typo-micro {
  margin-bottom: 4px;
  font-family: var(--font-mono);
}

.refusal strong {
  display: block;
  margin-bottom: 6px;
  color: var(--ink);
}

.refusal > p:last-child {
  color: var(--ink-secondary);
  line-height: 1.55;
  font-size: 14px;
}
</style>
