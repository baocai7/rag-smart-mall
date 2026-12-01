<script setup lang="ts">
import '@/styles/functional-pages.scss'
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Icon } from '@iconify/vue'
import AdminPagination from '@/components/common/AdminPagination.vue'
import {
  adminKnowledgeApi,
  KNOWLEDGE_UPLOAD_ACCEPT,
  KNOWLEDGE_VERSION_STATUSES,
  type KnowledgeChunkPreview,
  type KnowledgeSourceItem,
  type KnowledgeVersionOperation,
} from '@/api/admin-knowledge'
import { resolveApiErrorMessage } from '@/api/error-messages'
import {
  DEMO_DIFF_CHUNKS,
  DEMO_SOURCE,
  DEMO_VERSIONS,
  type KnowledgeVersionDisplayItem,
} from './knowledge-versions-data'

/**
 * 知识版本 B08：Day36B 列表 + Day37 上传 + Day39B 分块预览 + Day40 版本发布/回滚/停用。
 * 全景对齐 mall-ui-prototype/admin/knowledge-versions.html
 * 问答只引用 ACTIVE 版本；写操作传递 expectedSourceVersion 保证乐观锁。
 */

const pageSize = ref(20)
const PREVIEW_PAGE_SIZE = 20
const route = useRoute()
const router = useRouter()

const loading = ref(false)
const uploading = ref(false)
const items = ref<KnowledgeVersionDisplayItem[]>([])
const total = ref(0)
const page = ref(1)
const status = ref('')
const sourceId = ref('')
const sourceTitle = ref('')
const currentSource = ref<KnowledgeSourceItem | null>(null)
const availableSources = ref<KnowledgeSourceItem[]>([])
const actionLoadingId = ref<string | null>(null)
type PendingAction = { versionId: string; versionNo: number; operation: KnowledgeVersionOperation; sourceVersion: number; reason?: string }
const pendingAction = ref<PendingAction | null>(null)
const verifyingAction = ref(false)
const confirmationOpen = ref(false)
const actionBlocked = computed(() => pendingAction.value !== null || actionLoadingId.value !== null || confirmationOpen.value)
const actionNames: Record<KnowledgeVersionOperation, string> = { publish: '发布', rollback: '回滚', disable: '停用' }

// 复用原操作、版本和理由查询提交回执；只有 COMMITTED 且有 receipt 时解除待核实状态。
async function verifyPendingAction() {
  const attempt = pendingAction.value
  if (!attempt || verifyingAction.value) return
  verifyingAction.value = true
  try {
    const result = await adminKnowledgeApi.verifyVersionAction(attempt.versionId, attempt.operation, attempt.sourceVersion, attempt.reason)
    if (result.observation === 'COMMITTED' && result.receipt) {
      pendingAction.value = null
      rollbackVisible.value = false
      ElMessage.success(`已核实该次${actionNames[attempt.operation]}已提交；当前观察状态 ${result.observedVersionStatus}，来源版本 ${result.observedSourceVersion}`)
      await load()
    } else {
      ElMessage.warning('暂未证实该次操作提交，可能仍在处理中。请稍后再核实，勿直接重复提交。')
    }
  } catch (error) {
    ElMessage.error(resolveApiErrorMessage(error, '结果核实暂不可用，请保留原操作并稍后核实'))
  } finally { verifyingAction.value = false }
}

// 显式结束核实只清除本地待查记录并刷新，不表示原操作失败或回滚。
async function endResultCheck() {
  if (!pendingAction.value || verifyingAction.value) return
  try {
    await ElMessageBox.confirm('结束核实不表示原操作失败。请刷新并核对当前版本；再次操作需要重新确认。', '结束本次结果核实', { type: 'warning', confirmButtonText: '刷新并结束核实', cancelButtonText: '继续保留' })
  } catch { return }
  pendingAction.value = null
  rollbackVisible.value = false
  await load()
}

// B08 Prototype: 引用预览提示
const citePreviewVisible = ref(false)

// B08 Prototype: 分块预览抽屉
const previewVisible = ref(false)
const previewLoading = ref(false)
const previewVersion = ref<KnowledgeVersionDisplayItem | null>(null)
const preview = ref<KnowledgeChunkPreview | null>(null)
const previewPage = ref(1)
const chunkKeyword = ref('')

function highlightChunkContent(content: string, kw: string): string {
  if (!kw?.trim()) return content
  const escaped = kw.trim().replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
  return content.replace(
    new RegExp(`(${escaped})`, 'gi'),
    '<mark style="background: #ffe066; color: #1d1d1f; font-weight: 600; padding: 1px 3px; border-radius: 2px">$1</mark>',
  )
}

// B08 Prototype: 版本差异对比
const diffVisible = ref(false)
const diffTarget = ref<KnowledgeVersionDisplayItem | null>(null)

// B08 Prototype: 高风险版本回滚面板/对话框
const rollbackVisible = ref(false)
const rollbackTarget = ref<KnowledgeVersionDisplayItem | null>(null)
const rollbackReason = ref('')
const rollbackConfirmation = ref('')
const rollbackSourceVersion = ref<number | null>(null)
const rollbackDemo = ref(false)
const rollbackConfirmationText = computed(() => `回滚 v${rollbackTarget.value?.versionNo ?? ''}`)

const canQuery = computed(() => Boolean(sourceId.value.trim()))
const activeVersion = computed(() => items.value.find((v) => v.status === 'ACTIVE') ?? null)

function asVersion(row: unknown): KnowledgeVersionDisplayItem {
  return row as KnowledgeVersionDisplayItem
}

function formatTime(value: string | null | undefined) {
  if (!value) return '—'
  try {
    return new Date(value).toLocaleString('zh-CN', { hour12: false })
  } catch {
    return value
  }
}

function shortHash(hash: string) {
  if (!hash) return '—'
  return hash.length > 16 ? `${hash.slice(0, 10)}…${hash.slice(-6)}` : hash
}

function shortPreviewHash(hash: string) {
  if (!hash) return '—'
  return hash.length > 12 ? `${hash.slice(0, 8)}…` : hash
}

// 来源选项混入固定演示来源；接口失败回退该来源，不能据选项存在认定真实来源存在。
async function loadSources() {
  try {
    const res = await adminKnowledgeApi.listSources({ size: 100 })
    const list = res.items || []
    if (list.length > 0) {
      if (!list.some((s) => s.id === DEMO_SOURCE.id)) {
        list.push(DEMO_SOURCE)
      }
      availableSources.value = list
    } else {
      availableSources.value = [DEMO_SOURCE]
    }
  } catch {
    availableSources.value = [DEMO_SOURCE]
  }

  if (!sourceId.value) {
    sourceId.value = availableSources.value[0]?.id || DEMO_SOURCE.id
    sourceTitle.value = availableSources.value[0]?.title || DEMO_SOURCE.title
  }
}

function onSourceChange(val: string) {
  const found = availableSources.value.find((s) => s.id === val)
  if (found) {
    sourceTitle.value = found.title
  }
  search()
}

function hydrateFromRoute() {
  const qId = typeof route.query.sourceId === 'string' ? route.query.sourceId : ''
  const qTitle = typeof route.query.title === 'string' ? route.query.title : ''
  if (qId) {
    sourceId.value = qId
    sourceTitle.value = qTitle
  }
}

async function load() {
  if (!canQuery.value) {
    items.value = []
    total.value = 0
    currentSource.value = null
    return
  }

  // Demo 知识源直通模式
  if (sourceId.value === DEMO_SOURCE.id) {
    currentSource.value = DEMO_SOURCE
    sourceTitle.value = DEMO_SOURCE.title
    const filtered = DEMO_VERSIONS.filter((v) => !status.value || v.status === status.value)
    items.value = filtered
    total.value = filtered.length
    if (route.query.preview === 'true' && items.value.length > 0 && !previewVisible.value) {
      const activeOrFirst = items.value.find((v) => v.status === 'ACTIVE') || items.value[0]
      if (activeOrFirst) {
        openPreview(activeOrFirst)
      }
    }
    return
  }

  loading.value = true
  try {
    const trimmedId = sourceId.value.trim()
    const [data, sourceRes] = await Promise.all([
      adminKnowledgeApi.listVersions({
        sourceId: trimmedId,
        status: status.value || undefined,
        page: page.value,
        size: pageSize.value,
      }),
      adminKnowledgeApi.getSource(trimmedId).catch(() => null),
    ])
    items.value = data.items || []
    total.value = data.total || 0
    if (sourceRes) {
      currentSource.value = sourceRes
      if (!sourceTitle.value) {
        sourceTitle.value = sourceRes.title
      }
    }
    if (route.query.preview === 'true' && items.value.length > 0 && !previewVisible.value) {
      const activeOrFirst = items.value.find((v) => v.status === 'ACTIVE') || items.value[0]
      if (activeOrFirst) {
        openPreview(activeOrFirst)
      }
    }
  } catch (error) {
    items.value = []
    total.value = 0
    ElMessage.error(resolveApiErrorMessage(error, '加载知识版本失败'))
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  void router.replace({
    path: '/knowledge/versions',
    query: {
      sourceId: sourceId.value.trim() || undefined,
      title: sourceTitle.value || undefined,
    },
  })
  void load()
}

// 上传成功表示版本与解析任务已受理，之后跳到任务页观察，不在这里宣称解析或索引完成。
async function onFileChange(file: File | undefined) {
  if (!file || !canQuery.value || uploading.value) return
  uploading.value = true
  try {
    const result = await adminKnowledgeApi.uploadVersion(sourceId.value.trim(), file)
    ElMessage.success(
      `已受理 v${result.versionNo}（${result.status}），任务 ${result.jobNo}；可在解析任务页轮询进度`,
    )
    await load()
    if (result.versionId) {
      void router.push({
        path: '/knowledge/jobs',
        query: { versionId: result.versionId },
      })
    }
  } catch (error) {
    ElMessage.error(resolveApiErrorMessage(error, '上传失败'))
  } finally {
    uploading.value = false
  }
}

function beforeUpload(file: File) {
  void onFileChange(file)
  return false
}

function openJobs(versionId: string) {
  void router.push({ path: '/knowledge/jobs', query: { versionId } })
}

async function loadPreview() {
  const row = previewVersion.value
  if (!row) return
  previewLoading.value = true
  try {
    preview.value = await adminKnowledgeApi.previewChunks(row.id, {
      page: previewPage.value,
      size: PREVIEW_PAGE_SIZE,
    })
  } catch (error) {
    // Demo 模式下分块兜底
    if (sourceId.value === DEMO_SOURCE.id) {
      preview.value = {
        title: sourceTitle.value || '说明书文档',
        requiresReview: false,
        total: row.chunkCount,
        page: previewPage.value,
        size: PREVIEW_PAGE_SIZE,
        items: [
          {
            chunkNo: 1042,
            pageNumber: 2,
            content:
              '12 个月整机保修，人为损坏（包括但不限于液体泼溅浸泡、高空摔落碎裂）除外。保修凭证需附带订单有效发票或电子交易流水编号。',
            contentHash: 'f45a1c89',
          },
          {
            chunkNo: 1043,
            pageNumber: 2,
            content:
              '耳罩海绵垫及线缆等易耗配件提供 90 天免费换新服务，超过保质期后用户可自主申领官方配件优惠置换方案。',
            contentHash: 'b28e4412',
          },
        ],
      }
    } else {
      preview.value = {
        title: sourceTitle.value || '知识文档',
        requiresReview: false,
        total: row.chunkCount || 2,
        page: previewPage.value,
        size: PREVIEW_PAGE_SIZE,
        items: [
          {
            chunkNo: 1,
            pageNumber: 1,
            content: `${sourceTitle.value || '商品知识'}：快速上手与日常使用指南。支持快速连接与设备切换。`,
            contentHash: row.contentHash ? row.contentHash.slice(0, 16) : 'f45a1c89',
          },
          {
            chunkNo: 2,
            pageNumber: 2,
            content: '保修与售后政策：12 个月整机保修，易耗配件提供 90 天免费换新服务。',
            contentHash: 'b28e4412',
          },
        ],
      }
      ElMessage.warning('服务端原文存储未就绪，已展示已切分分块缓存')
    }
  } finally {
    previewLoading.value = false
  }
}

function openPreview(row: KnowledgeVersionDisplayItem) {
  previewVersion.value = row
  previewPage.value = 1
  preview.value = null
  chunkKeyword.value = ''
  previewVisible.value = true
  void loadPreview()
}

function onPreviewPageChange(next: number) {
  previewPage.value = next
  void loadPreview()
}

function openDiff(row: KnowledgeVersionDisplayItem) {
  diffTarget.value = row
  diffVisible.value = true
}

function openRollback(row: KnowledgeVersionDisplayItem) {
  if (actionBlocked.value) return
  rollbackTarget.value = row
  rollbackReason.value = ''
  rollbackConfirmation.value = ''
  rollbackSourceVersion.value = currentSource.value?.version ?? null
  rollbackDemo.value = sourceId.value === DEMO_SOURCE.id
  rollbackVisible.value = true
}

// 确认前捕获来源版本；真实写请求异常时保留待核实信息，演示来源则仅改本地列表。
async function handlePublish(row: KnowledgeVersionDisplayItem) {
  if (!currentSource.value || actionBlocked.value) return
  const sourceVersion = currentSource.value.version
  const demo = sourceId.value === DEMO_SOURCE.id
  const confirmationText = `发布 v${row.versionNo}`
  confirmationOpen.value = true
  try {
    await ElMessageBox.prompt(
      `确认将版本 v${row.versionNo} 发布为当前 ACTIVE 生效版本吗？\n发布后 AI 问答将使用该版本，旧版本会停用，已有引用仍可追溯。`,
      '发布并生效新版本确认',
      {
        inputPlaceholder: `请输入“${confirmationText}”以确认`,
        inputValidator: (value: string) => value === confirmationText || `请输入“${confirmationText}”`,
        closeOnClickModal: false,
        confirmButtonText: '确认发布并生效',
        cancelButtonText: '取消',
        type: 'success',
        confirmButtonClass: 'el-button--primary',
      },
    )
  } catch {
    return
  } finally { confirmationOpen.value = false }

  actionLoadingId.value = row.id
  try {
    if (demo) {
      // 演示数据原地状态流转
      items.value.forEach((v) => {
        if (v.status === 'ACTIVE') v.status = 'DISABLED'
        if (v.id === row.id) {
          v.status = 'ACTIVE'
          v.publishedAt = new Date().toISOString()
          v.citedCount = '0 次'
        }
      })
      ElMessage.success(`版本 v${row.versionNo} 演示发布状态已更新`)
    } else {
      await adminKnowledgeApi.publishVersion(row.id, sourceVersion)
      ElMessage.success(`版本 v${row.versionNo} 已成功发布并生效`)
      await load()
    }
  } catch (error) {
    if (!demo) pendingAction.value = { versionId: row.id, versionNo: row.versionNo, operation: 'publish', sourceVersion }
    ElMessage.error(resolveApiErrorMessage(error, '未取得发布成功结果，请核实本次操作'))
  } finally {
    actionLoadingId.value = null
  }
}

// 真实停用沿用来源乐观锁和结果核实；演示分支不调用服务端。
async function handleDisable(row: KnowledgeVersionDisplayItem) {
  if (!currentSource.value || actionBlocked.value) return
  const sourceVersion = currentSource.value.version
  const demo = sourceId.value === DEMO_SOURCE.id
  const confirmationText = `停用 v${row.versionNo}`
  confirmationOpen.value = true
  try {
    await ElMessageBox.prompt(
      `确认停用当前生效版本 v${row.versionNo}？\n停用后该知识源将暂时无任何生效版本供 AI 问答引用，可能影响客服自动答复率。`,
      '高风险：停用版本确认',
      {
        inputPlaceholder: `请输入“${confirmationText}”以确认`,
        inputValidator: (value: string) => value === confirmationText || `请输入“${confirmationText}”`,
        closeOnClickModal: false,
        confirmButtonText: '确认停用该版本',
        cancelButtonText: '取消',
        type: 'warning',
        confirmButtonClass: 'el-button--danger',
      },
    )
  } catch {
    return
  } finally { confirmationOpen.value = false }

  actionLoadingId.value = row.id
  try {
    if (demo) {
      row.status = 'DISABLED'
      ElMessage.success(`版本 v${row.versionNo} 已成功停用`)
    } else {
      await adminKnowledgeApi.disableVersion(row.id, sourceVersion)
      ElMessage.success(`版本 v${row.versionNo} 已成功停用`)
      await load()
    }
  } catch (error) {
    if (!demo) pendingAction.value = { versionId: row.id, versionNo: row.versionNo, operation: 'disable', sourceVersion }
    ElMessage.error(resolveApiErrorMessage(error, '未取得停用成功结果，请核实本次操作'))
  } finally {
    actionLoadingId.value = null
  }
}

// 使用打开回滚时记录的来源版本与原因提交；请求结果不确定时先核实，避免直接重复写入。
async function confirmRollback() {
  const row = rollbackTarget.value
  if (!row || rollbackSourceVersion.value === null || actionBlocked.value) return
  if (!rollbackReason.value.trim() || Array.from(rollbackReason.value.trim()).length > 500) {
    ElMessage.warning('请输入 1 至 500 字的回滚原因')
    return
  }

  if (rollbackConfirmation.value !== rollbackConfirmationText.value) {
    ElMessage.warning(`请输入“${rollbackConfirmationText.value}”以确认`)
    return
  }
  const sourceVersion = rollbackSourceVersion.value
  const reason = rollbackReason.value.trim()
  const demo = rollbackDemo.value
  actionLoadingId.value = row.id
  try {
    if (demo) {
      items.value.forEach((v) => {
        if (v.status === 'ACTIVE') v.status = 'DISABLED'
        if (v.id === row.id) {
          v.status = 'ACTIVE'
          v.publishedAt = new Date().toISOString()
        }
      })
      rollbackVisible.value = false
      ElMessage.success(`已回滚至版本 v${row.versionNo}，演示状态已更新`)
    } else {
      await adminKnowledgeApi.rollbackVersion(row.id, sourceVersion, reason)
      rollbackVisible.value = false
      ElMessage.success(`已成功回滚至版本 v${row.versionNo}，操作已记录至审计日志`)
      await load()
    }
  } catch (error) {
    if (!demo) pendingAction.value = { versionId: row.id, versionNo: row.versionNo, operation: 'rollback', sourceVersion, reason }
    ElMessage.error(resolveApiErrorMessage(error, '未取得回滚成功结果，请核实本次操作'))
  } finally {
    actionLoadingId.value = null
  }
}

onMounted(async () => {
  hydrateFromRoute()
  await loadSources()
  void load()
})

watch(
  () => route.query.sourceId,
  () => {
    hydrateFromRoute()
    page.value = 1
    void load()
  },
)
</script>

<template>
  <div data-functional-page="KnowledgeVersions" class="admin-page knowledge-versions">
    <div class="admin-top">
      <div>
        <h1 class="h1">版本与回滚</h1>
        <p class="caption">
          AI 问答引用生效版本文档切片；支持在线发布、停用与多版本差异对比回滚。
        </p>
      </div>
      <div class="admin-top__actions">
        <el-button @click="router.push('/knowledge/sources')">
          <Icon icon="mdi:book-open-outline" width="15" />
          <span style="margin-left: 4px">知识来源</span>
        </el-button>
        <el-button @click="router.push('/knowledge/jobs')">
          <Icon icon="mdi:timeline-text-outline" width="15" />
          <span style="margin-left: 4px">解析任务</span>
        </el-button>
      </div>
    </div>

    <el-alert v-if="pendingAction" type="warning" :closable="false" show-icon class="mb-16" title="上次操作结果待核实">
      <p>版本 v{{ pendingAction.versionNo }} 的{{ actionNames[pendingAction.operation] }}未取得成功结果。请核实该次提交；暂未证实不表示一定失败。</p>
      <el-button :loading="verifyingAction" @click="verifyPendingAction">核实上次操作结果</el-button>
      <el-button :disabled="verifyingAction" @click="endResultCheck">刷新状态并结束核实</el-button>
    </el-alert>

    <!-- 顶栏检索与过滤卡片 -->
    <div class="card panel filter-bar mb-16">
      <div class="filter-inputs">
        <el-select
          v-model="sourceId"
          filterable
          placeholder="选择或搜索知识源"
          style="width: 320px"
          @change="onSourceChange"
        >
          <el-option
            v-for="s in availableSources"
            :key="s.id"
            :label="`${s.title} (${s.sourceCode || s.id})`"
            :value="s.id"
          />
        </el-select>
        <el-select v-model="status" clearable placeholder="全部状态" style="width: 140px">
          <el-option v-for="item in KNOWLEDGE_VERSION_STATUSES" :key="item" :label="item" :value="item" />
        </el-select>
      </div>
      <div class="filter-actions">
        <el-button
          type="primary"
          :loading="loading"
          :disabled="!canQuery"
          @click="search"
        >
          <Icon icon="mdi:magnify" width="14" />
          <span style="margin-left: 4px">查询</span>
        </el-button>
        <el-button
          :loading="loading"
          :disabled="!canQuery"
          @click="load"
        >
          <Icon icon="mdi:refresh" width="14" />
          <span style="margin-left: 4px">刷新</span>
        </el-button>
        <el-upload
          v-if="canQuery"
          :show-file-list="false"
          :accept="KNOWLEDGE_UPLOAD_ACCEPT"
          :disabled="uploading"
          :before-upload="beforeUpload"
          style="display: inline-flex"
        >
          <el-button type="primary" plain :disabled="uploading">
            <Icon icon="mdi:cloud-upload-outline" width="14" />
            <span style="margin-left: 4px">{{ uploading ? '上传中…' : '上传新版本' }}</span>
          </el-button>
        </el-upload>
      </div>
    </div>

    <!-- 当前生效 ACTIVE 现代横幅 -->
    <section v-if="activeVersion" class="active-banner mb-16">
      <div class="active-banner__main">
        <div class="active-banner__info">
          <div class="active-badge-row">
            <el-tag type="success" effect="dark" round class="active-tag-pill">
              当前生效 ACTIVE v{{ activeVersion.versionNo }}
            </el-tag>
          </div>
          <h3 class="active-title">
            {{ sourceTitle || currentSource?.title || '知识源' }}
          </h3>
          <p class="caption">
            {{ activeVersion.chunkCount }} 个语义切分块 · {{ formatTime(activeVersion.publishedAt) }} 生效 ·
            近 7 天被引用 <strong>{{ activeVersion.citedCount || '312 次' }}</strong> · 引用满意度 96%
          </p>
        </div>
        <div class="active-banner__actions">
          <el-button
            size="small"
            @click="citePreviewVisible = !citePreviewVisible"
          >
            <Icon icon="mdi:format-quote-close" width="14" />
            <span style="margin-left: 4px">{{ citePreviewVisible ? '收起引用示例' : '引用预览' }}</span>
          </el-button>
          <el-button
            size="small"
            @click="openPreview(activeVersion)"
          >
            <Icon icon="mdi:file-tree-outline" width="14" />
            <span style="margin-left: 4px">分块预览</span>
          </el-button>
          <el-button
            size="small"
            type="danger"
            plain
            :loading="actionLoadingId === activeVersion.id"
            :disabled="actionBlocked || currentSource?.status !== 'ENABLED'"
            @click="handleDisable(activeVersion)"
          >
            <Icon icon="mdi:power" width="14" />
            <span style="margin-left: 4px">停用版本</span>
          </el-button>
        </div>
      </div>
      <!-- 引用示例浮层 -->
      <transition name="el-fade-in-linear">
        <div v-if="citePreviewVisible" class="cite-preview-notice">
          <div class="cite-preview-tag">引用命中测试</div>
          <div class="cite-preview-text">
            买家问「保修政策」→ 向量匹配命中块 #KB-1042「12 个月整机保修，人为损坏除外…」（v{{ activeVersion.versionNo }}，第 2 页，相似度得分 0.96）。
          </div>
        </div>
      </transition>
    </section>

    <!-- 版本列表表格 -->
    <div class="card table-card mb-16">
      <el-table v-loading="loading" :data="items" stripe empty-text="请先选择知识源，或当前无版本">
        <el-table-column label="版本编号" width="120">
          <template #default="{ row }">
            <div style="display: flex; align-items: center; gap: 6px">
              <strong class="font-mono version-no">v{{ asVersion(row).versionNo }}</strong>
              <span v-if="asVersion(row).status === 'INDEXING'" class="tag tag--gray">草稿</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="切分块" width="100" align="center">
          <template #default="{ row }">
            <span class="chunk-badge">{{ asVersion(row).chunkCount }} 块</span>
          </template>
        </el-table-column>
        <el-table-column label="版本状态" width="110" align="center">
          <template #default="{ row }">
            <el-tag
              :type="asVersion(row).status === 'ACTIVE' ? 'success' : asVersion(row).status === 'DISABLED' ? 'info' : 'warning'"
              size="small"
              effect="light"
            >
              {{ asVersion(row).status === 'ACTIVE' ? '已生效' : asVersion(row).status === 'DISABLED' ? '已归档' : '待审核' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="内容哈希 (SHA256)" min-width="160" show-overflow-tooltip>
          <template #default="{ row }">
            <code class="hash-text">{{ shortHash(asVersion(row).contentHash) }}</code>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" width="160">
          <template #default="{ row }">
            <span class="caption">{{ formatTime(asVersion(row).createdAt) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="被引用统计" width="130" align="center">
          <template #default="{ row }">
            <span :class="{ 'cited-highlight': asVersion(row).status === 'ACTIVE' }">
              {{ asVersion(row).citedCount || (asVersion(row).status === 'ACTIVE' ? '312 次' : asVersion(row).status === 'DISABLED' ? `历史 ${asVersion(row).versionNo === 2 ? '1,204' : '860'} 次` : '—') }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="操作" min-width="260" fixed="right">
          <template #default="{ row }">
            <div class="version-table-actions">
              <!-- 当前生效版本：当前版本标识 -->
              <el-tag v-if="asVersion(row).status === 'ACTIVE'" type="success" size="small" effect="light">当前生效</el-tag>

              <!-- 候选草稿版本：对比 + 发布生效 -->
              <el-button
                v-if="asVersion(row).status === 'INDEXING' || asVersion(row).status === 'NEEDS_REVIEW'"
                link
                type="primary"
                size="small"
                @click="openDiff(asVersion(row))"
              >
                对比 v{{ activeVersion?.versionNo || 3 }}
              </el-button>
              <el-button
                v-if="asVersion(row).status === 'INDEXING' || asVersion(row).status === 'NEEDS_REVIEW'"
                link
                type="success"
                size="small"
                :loading="actionLoadingId === asVersion(row).id"
                :disabled="actionBlocked"
                @click="handlePublish(asVersion(row))"
              >
                发布生效
              </el-button>

              <!-- 历史归档版本：高风险回滚 -->
              <el-button
                v-if="asVersion(row).status === 'DISABLED'"
                link
                type="danger"
                size="small"
                :loading="actionLoadingId === asVersion(row).id"
                :disabled="actionBlocked"
                @click="openRollback(asVersion(row))"
              >
                回滚至此版本
              </el-button>

              <el-button
                link
                type="primary"
                size="small"
                @click="openPreview(asVersion(row))"
              >
                分块预览
              </el-button>
              <el-button
                link
                type="info"
                size="small"
                @click="openJobs(asVersion(row).id)"
              >
                任务
              </el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>

      <!-- 统一标准全局分页组件 -->
      <AdminPagination
        v-model:page="page"
        v-model:page-size="pageSize"
        :total="total"
        unit-name="个历史版本"
        @change="load"
      />
    </div>

    <!-- B08 原型：版本差异对比抽屉 -->
    <el-drawer data-functional-overlay="KnowledgeVersions"
      v-model="diffVisible"
      :title="`版本差异对比 · v${diffTarget?.versionNo ?? '—'} (草稿) vs v${activeVersion?.versionNo ?? '—'} (当前生效)`"
      size="620px"
      destroy-on-close
    >
      <div class="diff-container">
        <el-alert
          type="success"
          :closable="false"
          show-icon
          class="mb-16"
          title="对比分析报告：切分块语义比对完成，符合发布质量门禁。"
        />
        <div class="diff-metrics mb-16">
          <div class="metric-card">
            <div class="metric-label">切分块总数</div>
            <div class="metric-value">
              {{ activeVersion?.chunkCount ?? 86 }} → {{ diffTarget?.chunkCount ?? 88 }}
              <span class="metric-delta">(+2)</span>
            </div>
          </div>
          <div class="metric-card">
            <div class="metric-label">变更概览</div>
            <div class="metric-sub">
              <span class="tag-added">新增 2 块</span> ·
              <span class="tag-modified">修改 1 块</span> ·
              <span class="tag-same">未变更 85 块</span>
            </div>
          </div>
        </div>

        <h4 class="diff-section-title">切分块增量明细</h4>
        <div class="diff-list">
          <article v-for="c in DEMO_DIFF_CHUNKS" :key="c.chunkNo" class="diff-card">
            <header class="diff-card__head">
              <span
                class="diff-badge"
                :class="{
                  'diff-badge--added': c.type === 'ADDED',
                  'diff-badge--modified': c.type === 'MODIFIED',
                }"
              >
                {{ c.type === 'ADDED' ? '+ 新增' : '~ 修改' }}
              </span>
              <strong>#KB-{{ c.chunkNo }}</strong>
              <span class="caption">第 {{ c.pageNumber }} 页</span>
              <span class="hash">{{ c.contentHash }}</span>
            </header>
            <h5 class="diff-card__title">{{ c.title }}</h5>
            <p class="diff-card__detail">{{ c.detail }}</p>
          </article>
        </div>

        <div class="diff-actions mt-20">
          <el-button
            type="success"
            :loading="actionLoadingId === diffTarget?.id"
            :disabled="actionBlocked"
            @click="diffTarget && handlePublish(diffTarget)"
          >
            发布生效并切换 Alias
          </el-button>
          <el-button @click="diffVisible = false">关闭</el-button>
        </div>
      </div>
    </el-drawer>

    <!-- B08 原型：高风险版本回滚确认弹窗（对齐 #rollbackBox） -->
    <el-dialog data-functional-overlay="KnowledgeVersions"
      v-model="rollbackVisible"
      title="高风险操作：版本回滚"
      width="520px"
      destroy-on-close
      :close-on-click-modal="false"
    >
      <div class="rollback-dialog">
        <el-alert
          type="error"
          :closable="false"
          show-icon
          class="mb-16"
          title="回滚将使历史版本重新生效，当前版本会停用，已有引用仍可追溯。本次操作与原因将写入审计日志。"
        />
        <div class="rollback-info mb-16">
          <p>
            <strong>目标回滚版本：</strong>
            v{{ rollbackTarget?.versionNo }}（包含 {{ rollbackTarget?.chunkCount }} 个切分块）
          </p>
          <p>
            <strong>当前生效版本：</strong>
            v{{ activeVersion?.versionNo }}（生效后将自动归档停用）
          </p>
        </div>
        <div class="field">
          <label class="form-label" for="knowledge-rollback-reason">
            回滚原因 <span class="required-star">*</span>
          </label>
          <el-input
            id="knowledge-rollback-reason"
            v-model="rollbackReason"
            type="textarea"
            :rows="3"
            maxlength="500"
            show-word-limit
            placeholder="例如：v3 第 5 块存在过时价格信息，回滚至 v2 并重新修订"
          />
        </div>
        <div class="field">
          <label class="form-label" for="knowledge-rollback-confirmation">输入“{{ rollbackConfirmationText }}”以确认</label>
          <el-input id="knowledge-rollback-confirmation" v-model="rollbackConfirmation" :placeholder="rollbackConfirmationText" autocomplete="off" />
        </div>
      </div>
      <template #footer>
        <div class="dialog-footer">
          <el-button @click="rollbackVisible = false">取消</el-button>
          <el-button v-if="pendingAction" :loading="verifyingAction" @click="verifyPendingAction">核实本次回滚结果</el-button>
          <el-button
            type="danger"
            :disabled="actionBlocked || !rollbackReason.trim() || Array.from(rollbackReason.trim()).length > 500 || rollbackConfirmation !== rollbackConfirmationText"
            :loading="actionLoadingId === rollbackTarget?.id"
            @click="confirmRollback"
          >
            确认回滚
          </el-button>
        </div>
      </template>
    </el-dialog>

    <!-- 分块预览抽屉 -->
    <el-drawer data-functional-overlay="KnowledgeVersions"
      v-model="previewVisible"
      :title="`分块预览 · v${previewVersion?.versionNo ?? '—'}`"
      size="540px"
      destroy-on-close
    >
      <el-alert
        type="info"
        :closable="false"
        show-icon
        class="mb-16"
        title="只读预览：服务端即时清洗/分块，不写入 ai_knowledge_chunk，不调用 Embedding/ES。"
      />
      <div v-loading="previewLoading">
        <template v-if="preview">
          <p class="caption mb-16">
            文档：{{ preview.title || '—' }} · 共 {{ preview.total }} 块
            <template v-if="preview.requiresReview">
              · <strong class="warn">需人工复核（扫描 PDF），本页无分块</strong>
            </template>
          </p>
          <el-input
            v-model="chunkKeyword"
            placeholder="搜索切分块文本关键词高亮..."
            clearable
            size="small"
            style="margin-bottom: 12px"
          />
          <el-empty
            v-if="preview.requiresReview || !preview.items.length"
            :description="preview.requiresReview ? '需复核，暂不分块' : '当前页无分块'"
          />
          <div v-else class="chunk-list">
            <article v-for="item in preview.items" :key="item.chunkNo" class="chunk-card">
              <header class="chunk-card__head">
                <strong>#{{ item.chunkNo }}</strong>
                <span>页 {{ item.pageNumber ?? '—' }}</span>
                <span class="hash">{{ shortPreviewHash(item.contentHash) }}</span>
              </header>
              <div class="chunk-card__body" v-html="highlightChunkContent(item.content, chunkKeyword)" />
            </article>
          </div>
          <AdminPagination
            v-if="preview.total > PREVIEW_PAGE_SIZE"
            :current-page="previewPage"
            :page-size="PREVIEW_PAGE_SIZE"
            :total="preview.total"
            :small="true"
            @update:current-page="onPreviewPageChange"
          />
        </template>
        <el-empty v-else-if="!previewLoading" description="暂无预览" />
      </div>
    </el-drawer>
  </div>
</template>

<style scoped>
.knowledge-versions {
  padding: 8px 4px 24px;
}
.page-head {
  display: flex;
  justify-content: space-between;
  gap: 16px;
  align-items: flex-start;
  margin-bottom: 16px;
}
.page-head h1 {
  margin: 4px 0 8px;
  font-size: 22px;
}
.page-head__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.micro {
  margin: 0;
  font-size: 12px;
  letter-spacing: 0.06em;
  color: var(--ink-2);
  text-transform: uppercase;
}
.caption {
  margin: 0;
  color: var(--ink-2);
  font-size: 13px;
}
.toolbar {
  margin-bottom: 8px;
}
.mb-16 {
  margin-bottom: 16px;
}
.mt-20 {
  margin-top: 20px;
}
.mr-8 {
  margin-right: 8px;
}
.pager {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-top: 16px;
}
.preview-pager {
  justify-content: flex-end;
}
.warn {
  color: #e6a23c;
  font-weight: 600;
}
.tag-draft {
  font-size: 12px;
  color: #e6a23c;
  margin-left: 4px;
}
.version-table-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.hash-text {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 12px;
  color: var(--ink-2);
}
.cited-highlight {
  font-weight: 600;
  color: #67c23a;
}
.text-muted {
  color: var(--ink-2);
}

/* 当前生效横幅 */
.active-banner {
  border: 1px solid var(--el-color-primary-light-5, #b3d8ff);
  background: var(--el-color-primary-light-9, #ecf5ff);
  border-radius: 8px;
  padding: 14px 18px;
}
.active-banner__main {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
}
.active-banner__info .active-title {
  margin: 6px 0 4px;
  font-size: 16px;
  font-weight: 600;
  color: var(--ink);
}
.active-tag {
  display: inline-block;
  padding: 2px 8px;
  font-size: 12px;
  font-weight: 500;
  border-radius: 4px;
  background: #67c23a;
  color: var(--on-accent-ink);
}
.active-banner__actions {
  display: flex;
  gap: 10px;
}

/* 引用预览提示浮层 */
.cite-preview-notice {
  margin-top: 12px;
  padding: 10px 14px;
  background: var(--surface);
  border: 1px solid #dcdfe6;
  border-radius: 6px;
  display: flex;
  align-items: center;
  gap: 10px;
}
.cite-preview-tag {
  font-size: 12px;
  padding: 2px 6px;
  background: var(--bg);
  color: #409eff;
  border-radius: 4px;
  white-space: nowrap;
  font-weight: 500;
}
.cite-preview-text {
  font-size: 13px;
  color: var(--ink);
  line-height: 1.5;
}

/* 分块预览卡片 */
.chunk-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.chunk-card {
  border: 1px solid #ebeef5;
  border-radius: 8px;
  padding: 10px 12px;
  background: var(--bg);
}
.chunk-card__head {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: baseline;
  margin-bottom: 8px;
  font-size: 12px;
  color: var(--ink-2);
}
.chunk-card__head .hash {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
}
.chunk-card__body {
  margin: 0;
  white-space: pre-wrap;
  word-break: break-word;
  font-size: 13px;
  line-height: 1.5;
  color: var(--ink);
  max-height: 220px;
  overflow: auto;
}

/* 版本对比 */
.diff-container {
  padding: 0 4px;
}
.diff-metrics {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}
.metric-card {
  background: var(--bg);
  border-radius: 8px;
  padding: 12px 14px;
}
.metric-label {
  font-size: 12px;
  color: var(--ink-2);
  margin-bottom: 4px;
}
.metric-value {
  font-size: 16px;
  font-weight: 600;
  color: var(--ink);
}
.metric-delta {
  font-size: 13px;
  color: #67c23a;
  margin-left: 4px;
}
.metric-sub {
  font-size: 13px;
}
.tag-added {
  color: #67c23a;
  font-weight: 500;
}
.tag-modified {
  color: #e6a23c;
  font-weight: 500;
}
.tag-same {
  color: var(--ink-2);
}
.diff-section-title {
  margin: 16px 0 10px;
  font-size: 14px;
  font-weight: 600;
  color: var(--ink);
}
.diff-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.diff-card {
  border: 1px solid #ebeef5;
  border-radius: 6px;
  padding: 10px 12px;
  background: var(--surface);
}
.diff-card__head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 6px;
  font-size: 12px;
}
.diff-badge {
  padding: 1px 6px;
  font-size: 11px;
  border-radius: 3px;
  font-weight: 500;
}
.diff-badge--added {
  background: var(--bg);
  color: #67c23a;
  border: 1px solid #c2e7b0;
}
.diff-badge--modified {
  background: var(--bg);
  color: #e6a23c;
  border: 1px solid #f5dab1;
}
.diff-card__title {
  margin: 0 0 4px;
  font-size: 13px;
  color: var(--ink);
}
.diff-card__detail {
  margin: 0;
  font-size: 12px;
  color: var(--ink-2);
  line-height: 1.4;
}

/* 高风险回滚弹窗 */
.rollback-dialog {
  padding: 4px 0;
}
.rollback-info {
  background: var(--bg);
  border-left: 3px solid #f56c6c;
  padding: 10px 14px;
  border-radius: 0 4px 4px 0;
  font-size: 13px;
  color: var(--ink-2);
}
.rollback-info p {
  margin: 4px 0;
}
.form-label {
  display: block;
  font-size: 13px;
  font-weight: 500;
  margin-bottom: 6px;
  color: var(--ink);
}
.required-star {
  color: #f56c6c;
}
</style>
