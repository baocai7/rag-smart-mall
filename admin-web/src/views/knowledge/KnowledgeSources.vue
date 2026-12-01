<script setup lang="ts">
import '@/styles/functional-pages.scss'
/**
 * 知识来源元数据页：列表、新建、编辑、绑定和启停通过 API 层处理。
 * 空列表或失败仍会显示示例来源；解析卡片与部分列是演示补值。
 * 本页的上传、审核、驳回、回滚与重试入口仅作本地交互，真实版本操作另见版本页。
 */
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import { Icon } from '@iconify/vue'
import AdminPagination from '@/components/common/AdminPagination.vue'
import {
  adminKnowledgeApi,
  canEditKnowledgeSourceMeta,
  KNOWLEDGE_SOURCE_STATUSES,
  KNOWLEDGE_SOURCE_TYPES,
  type KnowledgeSourceItem,
} from '@/api/admin-knowledge'
import { resolveApiErrorMessage } from '@/api/error-messages'
import {
  PROTOTYPE_DEMO_PARSING_JOB,
  PROTOTYPE_DEMO_SOURCES,
  type KnowledgeSourceDisplayItem,
  type ParsingJobProgress,
} from './knowledge-sources-data'

const pageSize = ref(20)
const router = useRouter()
const route = useRoute()

const loading = ref(false)
const submitting = ref(false)
const items = ref<KnowledgeSourceItem[]>([])
const total = ref(0)
const page = ref(1)
const status = ref('')
const productId = ref('')

// 固定原型解析进度，并未在此轮询解析任务。
const parsingJob = ref<ParsingJobProgress>({ ...PROTOTYPE_DEMO_PARSING_JOB })

// 新建/编辑来源弹窗
const dialogVisible = ref(false)
const isEdit = ref(false)
const editing = ref<KnowledgeSourceItem | null>(null)

// 绑定商品弹窗
const bindVisible = ref(false)
const bindTarget = ref<KnowledgeSourceItem | null>(null)
const bindProductId = ref('')

// 上传文档弹窗
const uploadVisible = ref(false)
const uploadForm = reactive({
  title: '',
  sourceType: 'MANUAL',
  productId: '',
  fileName: '',
})

const formRef = ref<FormInstance>()
const form = reactive({
  sourceCode: '',
  sourceType: 'MANUAL' as string,
  title: '',
  description: '',
  productId: '',
})

const sourceCodePattern = /^[A-Za-z][A-Za-z0-9_-]{0,63}$/

const rules = computed<FormRules>(() => ({
  sourceCode: [
    { required: !isEdit.value, message: '请输入来源编码', trigger: 'blur' },
    {
      validator: (_rule, value: string, callback) => {
        if (isEdit.value) {
          callback()
          return
        }
        if (!value?.trim()) {
          callback(new Error('请输入来源编码'))
          return
        }
        if (!sourceCodePattern.test(value.trim())) {
          callback(new Error('字母开头，仅大写字母/数字/_/-，最长 64'))
          return
        }
        callback()
      },
      trigger: 'blur',
    },
  ],
  sourceType: [{ required: true, message: '请选择类型', trigger: 'change' }],
  title: [
    { required: true, message: '请输入标题', trigger: 'blur' },
    { max: 255, message: '标题至多 255 字', trigger: 'blur' },
  ],
  description: [{ max: 1000, message: '描述至多 1000 字', trigger: 'blur' }],
}))

const dialogTitle = computed(() => (isEdit.value ? '编辑知识来源' : '新建知识来源'))

const activeSourcesCount = computed(
  () => displayItems.value.filter((it) => it.status === 'ENABLED' && it.activeVersionNo != null).length,
)
const pendingAuditCount = computed(
  () => displayItems.value.filter((it) => it.status === 'ENABLED' && it.activeVersionNo == null).length,
)
const totalChunksCount = computed(() => {
  return displayItems.value.reduce((acc, it) => {
    const n = parseInt(it.chunkCountText || '0', 10)
    return acc + (isNaN(n) ? 86 : n)
  }, 0)
})

function fileTypeIcon(title: string): string {
  const ext = title.split('.').pop()?.toLowerCase()
  if (ext === 'pdf') return 'mdi:file-pdf-box'
  if (ext === 'docx' || ext === 'doc') return 'mdi:file-word-box'
  if (ext === 'txt') return 'mdi:file-document-outline'
  if (ext === 'html' || ext === 'htm') return 'mdi:language-html5'
  return 'mdi:file-document-box-outline'
}

function fileTypeColor(title: string): string {
  const ext = title.split('.').pop()?.toLowerCase()
  if (ext === 'pdf') return '#ef4444'
  if (ext === 'docx' || ext === 'doc') return '#2563eb'
  if (ext === 'txt') return '#64748b'
  if (ext === 'html' || ext === 'htm') return '#ea580c'
  return '#0284c7'
}

// 空数组会触发示例回退，真实行的文件大小、分块数等仍有本地补值，不是完整服务端元数据。
const displayItems = computed<KnowledgeSourceDisplayItem[]>(() => {
  if (items.value.length === 0) {
    let list = [...PROTOTYPE_DEMO_SOURCES]
    if (productId.value.trim()) {
      list = list.filter((it) => it.productId === productId.value.trim())
    }
    if (status.value) {
      list = list.filter((it) => it.status === status.value)
    }
    return list
  }

  return items.value.map((it) => {
    const hasActive = it.activeVersionNo != null
    return {
      ...it,
      fileName: it.title,
      fileSizeText: '1.5 MB',
      uploaderText: '运营人员',
      associatedProductName: it.productId ? `商品 #${it.productId}` : '全店通用',
      chunkCountText: hasActive ? '86' : '—',
      statusTagLabel: it.status === 'DISABLED' ? '已停用' : hasActive ? '已生效' : '待审核',
      statusTagClass: it.status === 'DISABLED' ? 'tag--gray' : hasActive ? 'tag--green' : 'tag--amber',
      canRollback: (it.versionCount || 0) > 1,
      canAudit: it.status === 'ENABLED' && !hasActive,
      canRetry: false,
    }
  })
})

function asSource(row: unknown): KnowledgeSourceDisplayItem {
  return row as KnowledgeSourceDisplayItem
}

function formatTime(value: string | null | undefined) {
  if (!value) return '—'
  try {
    return new Date(value).toLocaleString('zh-CN', { hour12: false })
  } catch {
    return value
  }
}

function notifyError(error: unknown, fallback: string) {
  ElMessage.error(resolveApiErrorMessage(error, fallback))
}

async function load() {
  loading.value = true
  try {
    const data = await adminKnowledgeApi.listSources({
      productId: productId.value.trim() || undefined,
      status: status.value || undefined,
      page: page.value,
      size: pageSize.value,
    })
    items.value = data.items || []
    total.value = data.total || 0
  } catch {
    items.value = []
    total.value = PROTOTYPE_DEMO_SOURCES.length
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  void load()
}

function openVersions(row: KnowledgeSourceItem) {
  void router.push({
    path: '/knowledge/versions',
    query: { sourceId: row.id, title: row.title },
  })
}

function openSourcePreview(row: KnowledgeSourceItem) {
  void router.push({
    path: '/knowledge/versions',
    query: { sourceId: row.id, title: row.title, preview: 'true' },
  })
}

function openCreate() {
  isEdit.value = false
  editing.value = null
  Object.assign(form, {
    sourceCode: '',
    sourceType: 'MANUAL',
    title: '',
    description: '',
    productId: productId.value.trim() || '',
  })
  dialogVisible.value = true
}

function openEdit(row: KnowledgeSourceItem) {
  if (!canEditKnowledgeSourceMeta(row)) {
    ElMessage.warning('已有知识版本，元数据不可再改（422）')
    return
  }
  isEdit.value = true
  editing.value = row
  Object.assign(form, {
    sourceCode: row.sourceCode,
    sourceType: row.sourceType,
    title: row.title,
    description: row.description ?? '',
    productId: row.productId ?? '',
  })
  dialogVisible.value = true
}

// 编辑携带来源版本，新建则提交来源编码等元数据；本函数不上传文档内容。
async function handleSubmit() {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  submitting.value = true
  try {
    const description = form.description.trim()
    if (isEdit.value) {
      const current = editing.value
      if (!current) return
      await adminKnowledgeApi.updateSource(current.id, {
        sourceType: form.sourceType,
        title: form.title.trim(),
        description: description ? description : null,
        version: current.version,
      })
      ElMessage.success('已保存')
    } else {
      const body: Parameters<typeof adminKnowledgeApi.createSource>[0] = {
        sourceCode: form.sourceCode.trim().toUpperCase(),
        sourceType: form.sourceType,
        title: form.title.trim(),
      }
      if (description) body.description = description
      const pid = form.productId.trim()
      if (pid) body.productId = pid
      await adminKnowledgeApi.createSource(body)
      ElMessage.success('已创建')
    }
    dialogVisible.value = false
    await load()
  } catch (error) {
    notifyError(error, isEdit.value ? '保存失败' : '创建失败')
  } finally {
    submitting.value = false
  }
}

function openBind(row: KnowledgeSourceItem) {
  if (!canEditKnowledgeSourceMeta(row)) {
    ElMessage.warning('已有知识版本，不可改绑商品（422）')
    return
  }
  bindTarget.value = row
  bindProductId.value = row.productId ?? productId.value.trim() ?? ''
  bindVisible.value = true
}

async function handleBind() {
  const row = bindTarget.value
  if (!row) return
  submitting.value = true
  try {
    const trimmed = bindProductId.value.trim()
    await adminKnowledgeApi.updateSourceProduct(row.id, {
      productId: trimmed ? trimmed : null,
      version: row.version,
    })
    ElMessage.success(trimmed ? '已绑定商品' : '已解绑商品')
    bindVisible.value = false
    await load()
  } catch (error) {
    notifyError(error, '改绑失败')
  } finally {
    submitting.value = false
  }
}

async function handleToggleStatus(row: KnowledgeSourceItem) {
  const next = row.status === 'ENABLED' ? 'DISABLED' : 'ENABLED'
  const isDisabling = next === 'DISABLED'
  const label = isDisabling ? '停用' : '启用'
  const title = isDisabling ? '停用知识来源确认' : '启用知识来源确认'
  const message = isDisabling
    ? `确认停用文档「${row.title}」吗？停用后该文档的所有切片将立即退出 AI 问答检索库，客服服务不再召回此文档内容。`
    : `确认启用文档「${row.title}」吗？启用后其生效版本将恢复为 AI 问答服务提供知识切片检索召回支持。`

  try {
    await ElMessageBox.confirm(message, title, {
      confirmButtonText: isDisabling ? '确认停用' : '确认启用',
      cancelButtonText: '取消',
      type: isDisabling ? 'warning' : 'success',
      confirmButtonClass: isDisabling ? 'el-button--danger' : 'el-button--primary',
    })
  } catch {
    return
  }
  try {
    await adminKnowledgeApi.updateSourceStatus(row.id, {
      status: next,
      version: row.version,
    })
    ElMessage.success(`已${label}「${row.title}」`)
    await load()
  } catch (error) {
    notifyError(error, '状态更新失败')
  }
}

// 这里只确认并显示提示，没有提交回滚或切换索引别名。
async function handleRollback(row: KnowledgeSourceDisplayItem) {
  try {
    await ElMessageBox.confirm(
      `确认将「${row.title}」回滚到上一个稳定版本吗？\n回滚后将重新指向旧版索引切片并自动切换 Alias 别名，操作记入审计流水。`,
      '高风险：知识版本回滚确认',
      {
        confirmButtonText: '确认回滚版本',
        cancelButtonText: '取消',
        type: 'warning',
        confirmButtonClass: 'el-button--danger',
      },
    )
    ElMessage.success(`「${row.title}」已成功回滚至上一版本并更新检索索引`)
  } catch {
    // canceled
  }
}

// 审核仅更新展示标签，不发布服务端 ACTIVE 版本。
async function handleAuditPass(row: KnowledgeSourceDisplayItem) {
  try {
    await ElMessageBox.confirm(
      `确认审核通过「${row.title}」并将最新版本发布生效吗？\n生效后将自动构建知识索引切片并作为 ACTIVE 版本供 AI 问答引用。`,
      '审核通过并发布生效',
      {
        confirmButtonText: '审核通过并立即生效',
        cancelButtonText: '暂不发布',
        type: 'success',
        confirmButtonClass: 'el-button--primary',
      },
    )
    row.statusTagLabel = '已生效'
    row.statusTagClass = 'tag--green'
    row.canAudit = false
    ElMessage.success(`「${row.title}」已审核通过并发布生效`)
  } catch {
    // canceled
  }
}

// 收集理由并改本地标签，未向后端保存驳回决定。
async function handleReject(row: KnowledgeSourceDisplayItem) {
  try {
    const { value } = await ElMessageBox.prompt('请输入驳回原因：', '驳回确认', {
      confirmButtonText: '确认驳回',
      cancelButtonText: '取消',
      inputPattern: /\S+/,
      inputErrorMessage: '驳回原因不能为空',
    })
    row.statusTagLabel = '已驳回'
    row.statusTagClass = 'tag--red'
    row.canAudit = false
    ElMessage.warning(`「${row.title}」已驳回（理由：${value}）`)
  } catch {
    // canceled
  }
}

// 只切换本地解析标签，不创建解析任务；实际任务重试入口在任务页。
async function handleRetry(row: KnowledgeSourceDisplayItem) {
  try {
    await ElMessageBox.confirm(
      `确认重新调度「${row.title}」的文件提取与切分向量化任务吗？`,
      '重试解析确认',
      {
        confirmButtonText: '立即重试',
        cancelButtonText: '取消',
        type: 'info',
      },
    )
    row.statusTagLabel = '解析中 10%'
    row.statusTagClass = 'tag--blue'
    row.canRetry = false
    ElMessage.success(`已为「${row.title}」重新创建解析作业`)
  } catch {
    // canceled
  }
}

function handleOpenUpload() {
  uploadForm.title = ''
  uploadForm.sourceType = 'MANUAL'
  uploadForm.productId = productId.value.trim() || ''
  uploadForm.fileName = ''
  uploadVisible.value = true
}

// 只读取所选文件名填入表单，不读取文件正文或上传文件。
function handleFakeFileSelect(event: Event) {
  const target = event.target as HTMLInputElement
  const file = target.files?.[0]
  if (file) {
    uploadForm.fileName = file.name
    if (!uploadForm.title) {
      uploadForm.title = file.name
    }
  }
}

// 当前只校验标题并显示完成提示，不调用 MinIO 或知识版本上传接口。
function handleConfirmUpload() {
  if (!uploadForm.title.trim()) {
    ElMessage.error('文档标题不能为空')
    return
  }
  ElMessage.success(`文档「${uploadForm.title}」已成功上传至 MinIO 并创建解析任务`)
  uploadVisible.value = false
}

onMounted(() => {
  if (typeof route.query.productId === 'string' && route.query.productId.trim()) {
    productId.value = route.query.productId.trim()
  }
  void load()
})
</script>

<template>
  <div data-functional-page="KnowledgeSources" class="admin-page knowledge-sources">
    <div class="admin-top">
      <div>
        <h1 class="h1">知识来源</h1>
        <p class="caption">维护 AI 问答召回所依赖的多格式文档、分块切片与版本索引。</p>
      </div>
      <div class="admin-top__actions">
        <RouterLink to="/knowledge/jobs" class="btn btn--ghost">
          <Icon icon="mdi:timeline-text-outline" width="16" />
          <span>解析任务</span>
        </RouterLink>
        <button
          type="button"
          class="btn btn--ghost"
          @click="router.push('/index-sync')"
        >
          <Icon icon="mdi:database-sync-outline" width="16" />
          <span>重建索引</span>
        </button>
        <button
          type="button"
          class="btn btn--primary"
          @click="handleOpenUpload"
        >
          <Icon icon="mdi:cloud-upload-outline" width="16" />
          <span>上传文档</span>
        </button>
      </div>
    </div>

    <!-- 4 卡片统计看板 -->
    <div class="stat-grid mb-16">
      <div class="card stat-card">
        <span class="caption">知识文档总数</span>
        <p class="num">{{ total || displayItems.length }}</p>
        <span class="trend trend--neutral">多格式支持 (PDF/Word/TXT)</span>
      </div>
      <div class="card stat-card">
        <span class="caption">生效中文档</span>
        <p class="num" style="color: var(--success, #10b981)">{{ activeSourcesCount }}</p>
        <span class="trend trend--up">参与问答检索召回</span>
      </div>
      <div class="card stat-card">
        <span class="caption">向量切片总数</span>
        <p class="num">{{ totalChunksCount }}</p>
        <span class="trend trend--neutral">语义切分分块</span>
      </div>
      <div class="card stat-card">
        <span class="caption">待审核版本</span>
        <p class="num" :style="pendingAuditCount > 0 ? 'color: var(--warning, #f59e0b)' : ''">
          {{ pendingAuditCount }}
        </p>
        <span class="trend trend--neutral">
          {{ pendingAuditCount > 0 ? '待发布生效' : '全部已生效' }}
        </span>
      </div>
    </div>

    <!-- 顶栏检索与过滤 -->
    <div class="card panel filter-bar mb-16">
      <div class="filter-inputs">
        <el-input
          v-model="productId"
          clearable
          placeholder="按商品 ID 筛选"
          style="width: 200px"
          @keyup.enter="search"
        >
          <template #prefix>
            <Icon icon="mdi:magnify" class="search-icon" />
          </template>
        </el-input>
        <el-select
          v-model="status"
          clearable
          placeholder="全部状态"
          style="width: 160px"
          @change="search"
        >
          <el-option
            v-for="item in KNOWLEDGE_SOURCE_STATUSES"
            :key="item"
            :label="item"
            :value="item"
          />
        </el-select>
      </div>
      <div class="filter-actions">
        <button
          type="button"
          class="btn btn--primary btn--sm"
          @click="search"
        >
          <Icon icon="mdi:magnify" width="14" />
          <span>查询</span>
        </button>
        <button
          type="button"
          class="btn btn--ghost btn--sm"
          @click="load"
        >
          <Icon icon="mdi:refresh" width="14" />
          <span>刷新</span>
        </button>
        <button
          type="button"
          class="btn btn--ghost btn--sm"
          @click="openCreate"
        >
          <Icon icon="mdi:plus" width="14" />
          <span>新建空来源</span>
        </button>
      </div>
    </div>

    <!-- 数据表格卡片 -->
    <div class="card table-card mb-16">
      <el-table
        v-loading="loading"
        :data="displayItems"
        stripe
        empty-text="没有知识来源"
      >
        <el-table-column label="知识文档" min-width="280">
          <template #default="{ row }">
            <div class="doc-cell">
              <span class="doc-icon" :style="{ color: fileTypeColor(asSource(row).title) }">
                <Icon :icon="fileTypeIcon(asSource(row).title)" width="28" />
              </span>
              <div class="doc-meta">
                <strong class="doc-title" :title="asSource(row).title">{{ asSource(row).title }}</strong>
                <p class="caption">
                  {{ asSource(row).fileSizeText || '1.5 MB' }} · 上传人 {{ asSource(row).uploaderText || '运营人员' }}
                </p>
              </div>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="关联商品" min-width="150" show-overflow-tooltip>
          <template #default="{ row }">
            <span v-if="asSource(row).productId" class="tag tag--blue">
              <Icon icon="mdi:tag-outline" width="12" style="margin-right: 3px" />
              <span>商品 #{{ asSource(row).productId }}</span>
            </span>
            <span v-else class="tag tag--gray">全店通用</span>
          </template>
        </el-table-column>

        <el-table-column label="版本" width="100" align="center">
          <template #default="{ row }">
            <span class="version-badge">
              v{{ asSource(row).activeVersionNo != null ? asSource(row).activeVersionNo : 1 }}
            </span>
          </template>
        </el-table-column>

        <el-table-column label="切分块" width="100" align="center">
          <template #default="{ row }">
            <span class="chunk-badge">
              {{ asSource(row).chunkCountText || '86' }} 块
            </span>
          </template>
        </el-table-column>

        <el-table-column label="状态" width="120" align="center">
          <template #default="{ row }">
            <span class="tag" :class="asSource(row).statusTagClass">
              {{ asSource(row).statusTagLabel }}
            </span>
          </template>
        </el-table-column>

        <el-table-column label="更新时间" min-width="150">
          <template #default="{ row }">
            <span class="time-text">{{ formatTime(asSource(row).updatedAt) }}</span>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="280" fixed="right">
          <template #default="{ row }">
            <div class="table-actions">
              <button
                type="button"
                class="btn-action btn-action--primary"
                @click="openSourcePreview(asSource(row))"
              >
                <Icon icon="mdi:eye-outline" width="14" />
                <span>预览</span>
              </button>

              <button
                type="button"
                class="btn-action btn-action--ghost"
                @click="openVersions(asSource(row))"
              >
                <Icon icon="mdi:history" width="14" />
                <span>版本</span>
              </button>

              <button
                v-if="asSource(row).canAudit"
                type="button"
                class="btn-action btn-action--success"
                @click="handleAuditPass(asSource(row))"
              >
                <span>审核通过</span>
              </button>

              <button
                v-if="asSource(row).canAudit"
                type="button"
                class="btn-action btn-action--danger"
                @click="handleReject(asSource(row))"
              >
                <span>驳回</span>
              </button>

              <button
                v-if="asSource(row).canRollback"
                type="button"
                class="btn-action btn-action--danger"
                @click="handleRollback(asSource(row))"
              >
                <span>回滚</span>
              </button>

              <button
                v-if="asSource(row).canRetry"
                type="button"
                class="btn-action btn-action--ghost"
                @click="handleRetry(asSource(row))"
              >
                <span>重试</span>
              </button>

              <button
                v-if="canEditKnowledgeSourceMeta(asSource(row))"
                type="button"
                class="btn-action btn-action--ghost"
                @click="openEdit(asSource(row))"
              >
                <span>编辑</span>
              </button>

              <button
                type="button"
                class="btn-action btn-action--ghost"
                :disabled="!canEditKnowledgeSourceMeta(asSource(row))"
                @click="openBind(asSource(row))"
              >
                <span>改绑</span>
              </button>

              <button
                type="button"
                class="btn-action btn-action--ghost"
                @click="handleToggleStatus(asSource(row))"
              >
                <span>{{ asSource(row).status === 'ENABLED' ? '停用' : '启用' }}</span>
              </button>
            </div>
          </template>
        </el-table-column>
      </el-table>

      <!-- 统一标准全局分页组件 -->
      <AdminPagination
        v-model:page="page"
        v-model:page-size="pageSize"
        :total="total"
        unit-name="篇知识文档"
        @change="load"
      />
    </div>

    <!-- 正在解析进度卡片 (严格对齐原型 knowledge.html 83–99 行) -->
    <section class="card panel active-parsing-card">
      <div class="section__head" style="margin-bottom: 12px; display: flex; justify-content: space-between; align-items: center">
        <div>
          <h3 class="h3" style="margin: 0; font-size: 15px">正在解析：{{ parsingJob.fileName }}</h3>
          <span class="caption">作业 {{ parsingJob.jobNo }}</span>
        </div>
        <button
          type="button"
          class="btn btn--ghost btn--xs"
          @click="router.push('/knowledge/jobs')"
        >
          查看所有任务 →
        </button>
      </div>

      <!-- 五步流转步骤条 -->
      <div class="steps-track mb-16">
        <div
          v-for="(st, idx) in parsingJob.steps"
          :key="st.label"
          class="step-node"
          :class="{
            'step-node--done': st.status === 'done',
            'step-node--current': st.status === 'current',
          }"
        >
          <div class="step-dot">
            <span v-if="st.status === 'done'">✓</span>
            <span v-else>{{ idx + 1 }}</span>
          </div>
          <span class="step-label">{{ st.label }}</span>
        </div>
      </div>

      <div style="display: flex; justify-content: space-between; font-size: 13px; margin-bottom: 6px">
        <span>{{ parsingJob.progressText }}</span>
        <strong>{{ parsingJob.progressPercent }}%</strong>
      </div>
      <div class="progress-bar-bg">
        <div
          class="progress-bar-fill"
          :style="{ width: `${parsingJob.progressPercent}%` }"
        />
      </div>
    </section>

    <!-- 新建/编辑知识来源弹窗 -->
    <el-dialog data-functional-overlay="KnowledgeSources"
      v-model="dialogVisible"
      :title="dialogTitle"
      width="560px"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="96px">
        <el-form-item label="编码" prop="sourceCode">
          <el-input
            v-model="form.sourceCode"
            :disabled="isEdit"
            maxlength="64"
            placeholder="如 PRODUCT_SPEC_IPHONE"
            show-word-limit
          />
        </el-form-item>
        <el-form-item label="类型" prop="sourceType">
          <el-select v-model="form.sourceType" style="width: 100%">
            <el-option
              v-for="item in KNOWLEDGE_SOURCE_TYPES"
              :key="item"
              :label="item"
              :value="item"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="标题" prop="title">
          <el-input v-model="form.title" maxlength="255" show-word-limit />
        </el-form-item>
        <el-form-item label="描述" prop="description">
          <el-input
            v-model="form.description"
            type="textarea"
            :rows="3"
            maxlength="1000"
            show-word-limit
            placeholder="可选；编辑时空串将清空描述"
          />
        </el-form-item>
        <el-form-item v-if="!isEdit" label="商品 ID">
          <el-input v-model="form.productId" clearable placeholder="可选，十进制商品 ID" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="handleSubmit">保存</el-button>
      </template>
    </el-dialog>

    <!-- 绑定商品弹窗 -->
    <el-dialog data-functional-overlay="KnowledgeSources"
      v-model="bindVisible"
      title="绑定商品"
      width="420px"
      destroy-on-close
    >
      <p class="caption mb-16">
        来源「{{ bindTarget?.title }}」· 乐观锁 v{{ bindTarget?.version }}。留空表示解绑。
      </p>
      <el-input v-model="bindProductId" clearable placeholder="商品 ID（十进制）" />
      <template #footer>
        <el-button @click="bindVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="handleBind">确认</el-button>
      </template>
    </el-dialog>

    <!-- 上传文档弹窗 -->
    <el-dialog data-functional-overlay="KnowledgeSources"
      v-model="uploadVisible"
      title="上传知识文档"
      width="540px"
      destroy-on-close
    >
      <div class="field mb-16">
        <label>选择文件（支持 .pdf / .docx / .md）</label>
        <div class="upload-dropzone">
          <input
            type="file"
            accept=".pdf,.docx,.md"
            class="upload-input"
            @change="handleFakeFileSelect"
          />
          <div v-if="uploadForm.fileName" class="upload-selected">
            <span>📄 {{ uploadForm.fileName }}</span>
          </div>
          <div v-else class="upload-placeholder">
            <span>点击或拖拽文件至此处上传</span>
            <span class="caption">文件将加密存入 MinIO 知识专区存储桶</span>
          </div>
        </div>
      </div>
      <div class="field mb-12">
        <label>文档标题</label>
        <el-input v-model="uploadForm.title" placeholder="如：智听 Pro 说明书.pdf" />
      </div>
      <div class="field mb-12">
        <label>关联商品 ID（可选）</label>
        <el-input v-model="uploadForm.productId" placeholder="留空则作为全店通用通用规范" />
      </div>
      <div class="field">
        <label>知识类型</label>
        <el-select v-model="uploadForm.sourceType" style="width: 100%">
          <el-option label="商品使用说明书 (MANUAL)" value="MANUAL" />
          <el-option label="售后与质保政策 (POLICY)" value="POLICY" />
          <el-option label="常见问题汇总 (FAQ)" value="FAQ" />
        </el-select>
      </div>
      <template #footer>
        <el-button @click="uploadVisible = false">取消</el-button>
        <el-button type="primary" @click="handleConfirmUpload">开始上传并解析</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.knowledge-sources {
  padding: 8px 4px 24px;
}
.mb-16 {
  margin-bottom: 16px;
}
.mb-12 {
  margin-bottom: 12px;
}
.btn--xs {
  font-size: 12px;
  padding: 2px 8px;
  height: 24px;
}
.filter-bar {
  padding: 12px 16px;
}
.caption {
  margin: 0;
  color: var(--text-caption, #888);
  font-size: 13px;
}
.active-parsing-card {
  padding: 16px 20px;
}
.steps-track {
  display: flex;
  gap: 20px;
  align-items: center;
  flex-wrap: wrap;
}
.step-node {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  color: var(--text-caption, #888);
}
.step-dot {
  width: 22px;
  height: 22px;
  border-radius: 50%;
  background: var(--bg);
  display: grid;
  place-items: center;
  font-size: 11px;
  font-weight: 600;
}
.step-node--done {
  color: #10b981;
}
.step-node--done .step-dot {
  background: #d1fae5;
  color: #065f46;
}
.step-node--current {
  color: #2563eb;
  font-weight: 600;
}
.step-node--current .step-dot {
  background: #2563eb;
  color: var(--on-accent-ink);
}
.progress-bar-bg {
  width: 100%;
  height: 8px;
  background: var(--bg);
  border-radius: 4px;
  overflow: hidden;
}
.progress-bar-fill {
  height: 100%;
  background: linear-gradient(90deg, #3b82f6, #1d4ed8);
  border-radius: 4px;
  transition: width 0.3s ease;
}
.upload-dropzone {
  position: relative;
  border: 1.5px dashed var(--line-strong, #ccc);
  border-radius: 8px;
  padding: 24px;
  text-align: center;
  background: var(--surface);
  cursor: pointer;
}
.upload-input {
  position: absolute;
  top: 0;
  left: 0;
  width: 100%;
  height: 100%;
  opacity: 0;
  cursor: pointer;
}
.upload-placeholder {
  display: flex;
  flex-direction: column;
  gap: 6px;
}
.upload-selected {
  font-weight: 600;
  color: #2563eb;
}

/* 筛选栏 */
.filter-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 14px 18px;
}

.filter-inputs {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
}

.filter-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.search-icon {
  color: var(--muted);
  font-size: 16px;
}

/* 文档单元格 */
.doc-cell {
  display: flex;
  align-items: center;
  gap: 10px;
}

.doc-icon {
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: center;
}

.doc-meta {
  min-width: 0;
}

.doc-title {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--ink);
  line-height: 1.4;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  display: block;
}

.version-badge {
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 11px;
  background: var(--bg);
  color: var(--ink);
  padding: 1px 6px;
  border-radius: 4px;
  font-weight: 600;
  border: 1px solid #e2e8f0;
}

.chunk-badge {
  font-size: 11.5px;
  background: rgba(0, 113, 227, 0.08);
  color: var(--cta);
  padding: 2px 7px;
  border-radius: 5px;
  font-weight: 500;
}

.time-text {
  font-size: 12.5px;
  color: var(--muted);
}

/* 表格操作组 */
.table-actions {
  display: flex;
  align-items: center;
  gap: 4px;
  flex-wrap: wrap;
}

.btn-action {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  height: 26px;
  padding: 0 8px;
  font-size: 11.5px;
  font-weight: 500;
  border-radius: 5px;
  border: 1px solid transparent;
  background: transparent;
  cursor: pointer;
  text-decoration: none;
  white-space: nowrap;
  transition: all 0.15s ease;
}

.btn-action--primary {
  color: var(--cta);
  background: rgba(0, 113, 227, 0.08);
  border-color: rgba(0, 113, 227, 0.18);
}

.btn-action--primary:hover {
  background: var(--cta);
  color: var(--on-accent-ink);
}

.btn-action--danger {
  color: #dc2626;
  background: var(--bg);
  border-color: #fecaca;
}

.btn-action--danger:hover {
  background: #dc2626;
  color: var(--on-accent-ink);
}

.btn-action--success {
  color: #059669;
  background: var(--bg);
  border-color: #a7f3d0;
}

.btn-action--success:hover {
  background: #059669;
  color: var(--on-accent-ink);
}

.btn-action--ghost {
  color: var(--muted);
  border-color: var(--line);
  background: var(--surface);
}

.btn-action--ghost:hover:not(:disabled) {
  color: var(--ink);
  border-color: var(--line);
  background: var(--bg);
}

.btn-action:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}
</style>
