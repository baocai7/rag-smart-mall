<script setup lang="ts">
/**
 * AI 回答证据引用列表组件
 * 展示上游提供的文档来源、版本、页码/章节片段及分值，并支持跳转关联商品；分值含义由检索接口约定，本组件不校验来源真实性。
 */
import { Document } from '@element-plus/icons-vue'
import { useRouter } from 'vue-router'
import type { Citation } from '@/types/assistant'
import { citationVersionLabel } from '@/utils/assistant-citations'

/** 组件入参定义 */
defineProps<{
  /** 证据引用条目数组 */
  citations: Citation[]
}>()

const router = useRouter()

/**
 * 点击引用卡片跳转到对应商品详情页
 * 仅当引用条目包含 productId 时触发路由跳转
 * @param c 引用条目对象
 */
function open(c: Citation) {
  if (c.productId) {
    router.push(`/product/${c.productId}`)
  }
}
</script>

<template>
  <div v-if="citations.length" class="citations" aria-label="证据来源">
    <p class="typo-micro title">证据</p>
    <button
      v-for="(c, i) in citations"
      :key="`${c.sourceFile}-${i}`"
      type="button"
      class="citation"
      :disabled="!c.productId"
      @click="open(c)"
    >
      <el-icon aria-hidden="true"><Document /></el-icon>
      <span>
        <strong>{{ c.sourceFile }}{{ citationVersionLabel(c.version) }}</strong>
        <small>
          <template v-if="c.page">页/节 {{ c.page }}</template>
          <template v-if="c.productId"> · {{ c.productId }}</template>
          <template v-if="c.snippet"> · {{ c.snippet }}</template>
        </small>
      </span>
      <em v-if="c.score != null">{{ c.score.toFixed(2) }}</em>
    </button>
  </div>
</template>

<style scoped>
.citations {
  display: grid;
  gap: 8px;
  margin-top: 14px;
}

.title {
  margin: 0;
  color: var(--ink-secondary);
  font-family: var(--font-sans);
}

.citation {
  display: grid;
  grid-template-columns: 24px minmax(0, 1fr) auto;
  align-items: center;
  gap: 8px;
  width: 100%;
  min-height: 48px;
  padding: 10px 12px;
  text-align: left;
  color: var(--ink);
  border: 1px solid #dedede;
  background: #f5f5f7;
  border-radius: 8px;
  cursor: pointer;
  transition: background-color 180ms ease, border-color 180ms ease;
}

.citation:disabled {
  cursor: default;
}

.citation:not(:disabled):hover {
  border-color: #b8b8bd;
  background: #fff;
}

.citation strong,
.citation small {
  display: block;
}

.citation strong {
  font-size: 13px;
}

.citation small {
  margin-top: 2px;
  color: var(--ink-secondary);
  font-size: 11px;
}

.citation em {
  font-style: normal;
  font-family: var(--font-mono);
  font-size: 11px;
  color: var(--ink-secondary);
}
</style>
