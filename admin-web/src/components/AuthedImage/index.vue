<script setup lang="ts">
import { computed, onUnmounted, ref, watch } from 'vue'
import apiClient from '@/api/apiClient'
import { ADMIN_FILE_ENDPOINTS } from '@/api/endpoints'

/**
 * 带鉴权的图片。
 *
 * 背景：媒体内容接口 `GET /admin/files/{fileId}/content` 需要 `catalog:manage`
 * 权限并携带 `Authorization` 头，浏览器的 `<img src>` **不会**带 Bearer 头，
 * 直接塞路径会 401/403。故这里用 `apiClient` 以 `responseType: 'blob'` 取回
 * 二进制，转成 object URL 再交给 `<img>`。
 *
 * 生命周期：`createObjectURL` 产生的 URL 必须显式释放，
 * 本组件在「fileId 变化」与「组件卸载」两处 `revokeObjectURL`，避免内存泄漏。
 *
 * ⚠️ `apiClient` 的响应拦截器对 Blob 是放行的（只检查顶层 `code` 字段，
 * Blob 上没有该字段），会原样返回 `response.data`（即 Blob），因此可直接使用。
 */

const props = defineProps<{
  /** 媒体文件 ID（**优先使用**） */
  fileId?: string
  /**
   * 后端返回的媒体**路径**（如列表页的 `cover`），仅在没有 `fileId` 时兜底解析。
   * 形如 `/api/v1/admin/files/{fileId}/content`。
   */
  src?: string
  /** 图片替代文本 */
  alt?: string
}>()

/**
 * 从媒体路径解析 fileId。
 *
 * 契约路径为 `/api/v1/admin/files/{fileId}/content`，取 `/files/` 与 `/content` 之间的片段；
 * 若路径形态与契约不符，退化为「取倒数第二段」（与后端路径结构约定一致）。
 */
function extractFileIdFromPath(path: string): string | null {
  const clean = path.split('?')[0]

  const matched = clean.match(/\/files\/([^/]+)\/content\/?$/)
  if (matched) return decodeURIComponent(matched[1])

  const segments = clean.split('/').filter(Boolean)
  return segments.length >= 2 ? decodeURIComponent(segments[segments.length - 2]) : null
}

/** 实际用于请求的 fileId：优先 props.fileId，其次从 props.src 解析 */
const effectiveFileId = computed<string | null>(() => {
  if (props.fileId) return props.fileId
  if (props.src) return extractFileIdFromPath(props.src)
  return null
})

const loading = ref(false)
const failed = ref(false)
const objectUrl = ref<string | null>(null)

/**
 * 请求序号：`fileId` 连续变化时，先发出的请求可能后返回，
 * 用序号丢弃过期响应，避免旧图覆盖新图。
 */
let requestSeq = 0

/**
 * 释放当前 object URL（幂等）。
 * 在切换图片或组件卸载时调用，避免 `URL.createObjectURL` 造成内存泄漏。
 */
function revokeObjectUrl(): void {
  if (objectUrl.value) {
    URL.revokeObjectURL(objectUrl.value)
    objectUrl.value = null
  }
}

/**
 * 通过带鉴权的 `apiClient` 请求媒体二进制并生成可展示的 object URL。
 * @param fileId 媒体文件 ID
 */
async function loadObjectUrl(fileId: string): Promise<void> {
  const seq = ++requestSeq
  loading.value = true
  failed.value = false

  try {
    const blob = await apiClient.get<Blob>(ADMIN_FILE_ENDPOINTS.content(fileId), {
      responseType: 'blob',
    })
    if (seq !== requestSeq) return
    if (!(blob instanceof Blob)) {
      failed.value = true
      return
    }
    revokeObjectUrl()
    objectUrl.value = URL.createObjectURL(blob)
  } catch (error) {
    if (seq !== requestSeq) return
    // 静默降级：只保留占位，不弹提示。
    // 说明：apiClient 的响应拦截器已统一走过 errorHandler（失败时可能弹一条提示），
    // 组件层无法拦截；此处保证不再额外报错，避免刷屏。
    console.warn('[AuthedImage] 加载媒体失败：', fileId, error)
    revokeObjectUrl()
    failed.value = true
  } finally {
    if (seq === requestSeq) loading.value = false
  }
}

/**
 * 监听有效 fileId 变化：先释放旧图内存，再拉取新图或重置为无图占位状态。
 */
watch(
  effectiveFileId,
  (fileId) => {
    // 上一张的 object URL 必须先释放，否则每次换图都会泄漏一份内存
    revokeObjectUrl()
    if (fileId) {
      void loadObjectUrl(fileId)
    } else {
      // 无 fileId（如 cover 为空）时直接给占位，连请求都不发
      requestSeq += 1
      loading.value = false
      failed.value = false
    }
  },
  { immediate: true },
)

/**
 * 组件卸载钩子：递增请求序号作废未完成请求，并释放当前 object URL。
 */
onUnmounted(() => {
  requestSeq += 1
  revokeObjectUrl()
})
</script>

<template>
  <span class="authed-image">
    <img v-if="objectUrl" class="authed-image__img" :src="objectUrl" :alt="alt ?? ''" />
    <span
      v-else
      class="authed-image__placeholder"
      :class="{ 'authed-image__placeholder--loading': loading }"
      aria-hidden="true"
    >
      <template v-if="!loading">{{ failed ? '加载失败' : '无图' }}</template>
    </span>
  </span>
</template>

<style scoped>
/* 尺寸完全由调用方的容器决定，组件只负责铺满 */
.authed-image {
  display: block;
  width: 100%;
  height: 100%;
  overflow: hidden;
  background: var(--primary-softer);
}

.authed-image__img {
  display: block;
  width: 100%;
  height: 100%;
  object-fit: cover;
}

/* 加载中 / 失败 / 无图共用的灰色占位（不弹窗，静默降级） */
.authed-image__placeholder {
  display: grid;
  width: 100%;
  height: 100%;
  place-items: center;
  color: var(--muted);
  font-size: var(--fs-micro);
  line-height: 1.2;
  background: var(--primary-softer);
}

.authed-image__placeholder--loading {
  animation: pulse 2s cubic-bezier(.4, 0, .6, 1) infinite;
}
</style>
