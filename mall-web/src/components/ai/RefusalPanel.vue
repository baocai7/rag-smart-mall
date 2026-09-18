<script setup lang="ts">
defineProps<{
  text: string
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
