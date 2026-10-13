<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  adminKnowledgeApi,
  KNOWLEDGE_UPLOAD_ACCEPT,
  KNOWLEDGE_VERSION_STATUSES,
  type KnowledgeChunkPreview,
  type KnowledgeVersionItem,
} from '@/api/admin-knowledge'
import { resolveApiErrorMessage } from '@/api/error-messages'

/**
 * 知识版本 B08：Day36B 列表 + Day37 上传 + Day39B 分块预览。
 * 发布/停用/回滚 API 未开放：仅按状态显示禁用按钮。
 * 预览为只读即时分块，不落库、不宣称 INDEXED/Embedding。
 */

const PAGE_SIZE = 20
const PREVIEW_PAGE_SIZE = 20
const route = useRoute()
const router = useRouter()

const loading = ref(false)
const uploading = ref(false)
const items = ref<KnowledgeVersionItem[]>([])
const total = ref(0)
const page = ref(1)
const status = ref('')
const sourceId = ref('')
const sourceTitle = ref('')

const previewVisible = ref(false)
const previewLoading = ref(false)
const previewVersion = ref<KnowledgeVersionItem | null>(null)
const preview = ref<KnowledgeChunkPreview | null>(null)
const previewPage = ref(1)

const canQuery = computed(() => Boolean(sourceId.value.trim()))

function asVersion(row: unknown): KnowledgeVersionItem {
  return row as KnowledgeVersionItem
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

function hydrateFromRoute() {
  sourceId.value = typeof route.query.sourceId === 'string' ? route.query.sourceId : ''
  sourceTitle.value = typeof route.query.title === 'string' ? route.query.title : ''
}

async function load() {
  if (!canQuery.value) {
    items.value = []
    total.value = 0
    return
  }
  loading.value = true
  try {
    const data = await adminKnowledgeApi.listVersions({
      sourceId: sourceId.value.trim(),
      status: status.value || undefined,
      page: page.value,
      size: PAGE_SIZE,
    })
    items.value = data.items || []
    total.value = data.total || 0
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

/** 待审 / 索引中等可进入发布流的状态才显示「发布」入口（仍禁用，等 API） */
function showPublish(status: string) {
  return status === 'NEEDS_REVIEW' || status === 'INDEXING' || status === 'UPLOADED'
}

/** 仅 ACTIVE 显示停用 / 回滚骨架 */
function showActiveActions(status: string) {
  return status === 'ACTIVE'
}

function openJobs(versionId: string) {
  void router.push({ path: '/knowledge/jobs', query: { versionId } })
}

function shortPreviewHash(hash: string) {
  if (!hash) return '—'
  return hash.length > 12 ? `${hash.slice(0, 8)}…` : hash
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
    preview.value = null
    ElMessage.error(resolveApiErrorMessage(error, '加载分块预览失败'))
  } finally {
    previewLoading.value = false
  }
}

function openPreview(row: KnowledgeVersionItem) {
  previewVersion.value = row
  previewPage.value = 1
  preview.value = null
  previewVisible.value = true
  void loadPreview()
}

function onPreviewPageChange(next: number) {
  previewPage.value = next
  void loadPreview()
}

function blockedAction(label: string) {
  ElMessage.info(`${label}接口尚未开放；ACTIVE 只能由服务端确认，前端不做乐观成功`)
}

onMounted(() => {
  hydrateFromRoute()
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
  <div class="knowledge-versions">
    <header class="page-head">
      <div>
        <p class="micro">知识库 · B06</p>
        <h1>版本与上传</h1>
        <p class="caption">
          列表 + 上传 + Day39B 分块预览已联调；发布/停用/回滚仍为禁用骨架。预览不落库，不宣称 Embedding / ACTIVE。
        </p>
      </div>
      <div class="page-head__actions">
        <el-button @click="router.push('/knowledge/sources')">返回来源</el-button>
        <el-button @click="router.push('/knowledge/jobs')">解析任务</el-button>
      </div>
    </header>

    <el-form class="toolbar" inline @submit.prevent="search">
      <el-form-item label="知识源 ID" required>
        <el-input v-model="sourceId" clearable placeholder="从知识来源页带入或手填" style="width: 220px" />
      </el-form-item>
      <el-form-item label="状态">
        <el-select v-model="status" clearable placeholder="全部" style="width: 160px">
          <el-option v-for="item in KNOWLEDGE_VERSION_STATUSES" :key="item" :label="item" :value="item" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" :loading="loading" :disabled="!canQuery" @click="search">查询</el-button>
        <el-button :loading="loading" :disabled="!canQuery" @click="load">刷新</el-button>
      </el-form-item>
      <el-form-item v-if="canQuery">
        <el-upload
          :show-file-list="false"
          :accept="KNOWLEDGE_UPLOAD_ACCEPT"
          :disabled="uploading"
          :before-upload="beforeUpload"
        >
          <el-button type="success" :loading="uploading">上传新版本</el-button>
        </el-upload>
      </el-form-item>
    </el-form>

    <el-alert
      v-if="sourceTitle || sourceId"
      type="info"
      :closable="false"
      class="mb-16"
      :title="`当前来源：${sourceTitle || '—'}（ID ${sourceId || '—'}）`"
      description="白名单：PDF / DOCX / HTML / TXT，≤10 MiB。重复内容哈希会冲突。"
    />

    <el-table v-loading="loading" :data="items" stripe empty-text="请先选择知识源，或当前无版本">
      <el-table-column label="版本" width="90" align="right">
        <template #default="{ row }">v{{ asVersion(row).versionNo }}</template>
      </el-table-column>
      <el-table-column label="状态" width="120">
        <template #default="{ row }">
          <el-tag size="small">{{ asVersion(row).status }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="内容哈希" min-width="160" show-overflow-tooltip>
        <template #default="{ row }">{{ shortHash(asVersion(row).contentHash) }}</template>
      </el-table-column>
      <el-table-column label="页/字/块" width="130" align="right">
        <template #default="{ row }">
          {{ asVersion(row).pageCount }} / {{ asVersion(row).charCount }} / {{ asVersion(row).chunkCount }}
        </template>
      </el-table-column>
      <el-table-column label="错误" min-width="160" show-overflow-tooltip>
        <template #default="{ row }">
          {{ asVersion(row).errorMessage || asVersion(row).errorCode || '—' }}
        </template>
      </el-table-column>
      <el-table-column label="创建时间" min-width="160">
        <template #default="{ row }">{{ formatTime(asVersion(row).createdAt) }}</template>
      </el-table-column>
      <el-table-column label="发布时间" min-width="160">
        <template #default="{ row }">{{ formatTime(asVersion(row).publishedAt) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="280" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openPreview(asVersion(row))">分块预览</el-button>
          <el-button link type="primary" @click="openJobs(asVersion(row).id)">任务</el-button>
          <el-tooltip
            v-if="showPublish(asVersion(row).status)"
            content="发布接口未开放"
            placement="top"
          >
            <span>
              <el-button link type="success" disabled @click="blockedAction('发布')">
                发布
              </el-button>
            </span>
          </el-tooltip>
          <el-tooltip
            v-if="showActiveActions(asVersion(row).status)"
            content="停用/回滚接口未开放"
            placement="top"
          >
            <span class="op-group">
              <el-button link type="warning" disabled @click="blockedAction('停用')">
                停用
              </el-button>
              <el-button link type="danger" disabled @click="blockedAction('回滚')">
                回滚
              </el-button>
            </span>
          </el-tooltip>
        </template>
      </el-table-column>
    </el-table>

    <div class="pager">
      <span class="caption">共 {{ total }} 条</span>
      <el-pagination
        v-model:current-page="page"
        :page-size="PAGE_SIZE"
        :total="total"
        layout="prev, pager, next"
        @current-change="load"
      />
    </div>

    <el-drawer
      v-model="previewVisible"
      :title="`分块预览 · v${previewVersion?.versionNo ?? '—'}`"
      size="520px"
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
              <pre class="chunk-card__body">{{ item.content }}</pre>
            </article>
          </div>
          <div v-if="preview.total > PREVIEW_PAGE_SIZE" class="pager preview-pager">
            <el-pagination
              :current-page="previewPage"
              :page-size="PREVIEW_PAGE_SIZE"
              :total="preview.total"
              layout="prev, pager, next"
              @current-change="onPreviewPageChange"
            />
          </div>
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
.op-group {
  display: inline-flex;
  gap: 0;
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
.toolbar {
  margin-bottom: 8px;
}
.mb-16 {
  margin-bottom: 16px;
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
.chunk-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.chunk-card {
  border: 1px solid #ebeef5;
  border-radius: 8px;
  padding: 10px 12px;
  background: #fafafa;
}
.chunk-card__head {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: baseline;
  margin-bottom: 8px;
  font-size: 12px;
  color: #909399;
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
  color: #303133;
  max-height: 220px;
  overflow: auto;
}
</style>
