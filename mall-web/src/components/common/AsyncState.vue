<script setup lang="ts">
/** 把异步状态映射为加载、空态、权限、冲突、限流和失败视图；retry 只通知父页，不直接重发请求。降级态仍渲染默认插槽，是否隐藏旧数据由父页决定。 */
import type { ApiError } from '@/api/http/error'
import type { AsyncUiStatus } from '@/types/ui'
import PageLoading from './PageLoading.vue'
import EmptyState from './EmptyState.vue'
import ErrorState from './ErrorState.vue'
import DegradedBanner from './DegradedBanner.vue'
import PermissionDenied from './PermissionDenied.vue'

defineProps<{
  status: AsyncUiStatus
  error?: ApiError | null
  emptyTitle?: string
  emptyDescription?: string
  emptyIllustration?: string
  emptyIllustrationAlt?: string
}>()

const emit = defineEmits<{
  retry: []
}>()
</script>

<template>
  <div class="async-state" :aria-busy="status === 'loading'">
    <slot v-if="status === 'loading'" name="loading">
      <PageLoading />
    </slot>
    <PermissionDenied v-else-if="status === 'forbidden'" :message="error?.message" />
    <EmptyState
      v-else-if="status === 'notFound'"
      title="未找到"
      :description="error?.message || '内容不存在，或你无权查看。'"
      action-text="返回重试"
      @action="emit('retry')"
    />
    <ErrorState
      v-else-if="status === 'conflict'"
      title="状态已变化"
      :description="error?.message || '请刷新后再试，不要覆盖他人刚完成的操作。'"
      :trace-id="error?.traceId"
      retry-text="刷新"
      @retry="emit('retry')"
    />
    <ErrorState
      v-else-if="status === 'rateLimited'"
      title="请求过于频繁"
      :description="error?.message || (error?.retryAfterSeconds ? `请 ${error.retryAfterSeconds} 秒后再试。` : '请稍后再试。')"
      :trace-id="error?.traceId"
      @retry="emit('retry')"
    />
    <div v-else-if="status === 'degraded'">
      <DegradedBanner :message="error?.message || '部分能力暂不可用'" />
      <slot />
    </div>
    <EmptyState
      v-else-if="status === 'empty'"
      :title="emptyTitle"
      :description="emptyDescription"
      :illustration="emptyIllustration"
      :illustration-alt="emptyIllustrationAlt"
      @action="emit('retry')"
    >
      <slot name="empty" />
    </EmptyState>
    <ErrorState
      v-else-if="status === 'error'"
      :description="error?.message"
      :trace-id="error?.traceId"
      @retry="emit('retry')"
    >
      <slot name="error" />
    </ErrorState>
    <slot v-else />
  </div>
</template>
