<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  adminFaqApi,
  FAQ_STATUSES,
  type CreateFaqPayload,
  type FaqDetailData,
  type FaqItem,
  type FaqVersionItem,
} from '@/api/admin-faq'
import { resolveApiErrorMessage } from '@/api/error-messages'

/**
 * B16 FAQ 管理 —— Day59 真实接口闭环。
 * 对照原型 mall-ui-prototype/admin/faq.html。
 * 规则：每个问题同一时间只有一个 ACTIVE 版本，发布后同步至知识库参与 RAG 检索。
 */

const PAGE_SIZE = 15

const loading = ref(false)
const items = ref<FaqItem[]>([])
const total = ref(0)
const page = ref(1)

const filterProductId = ref('')
const filterStatus = ref('')

const actionLoadingId = ref<string | null>(null)

// 详情抽屉
const detailVisible = ref(false)
const detailLoading = ref(false)
const currentDetail = ref<FaqDetailData | null>(null)

// 新建对话框
const createVisible = ref(false)
const createSubmitting = ref(false)
const createForm = reactive<CreateFaqPayload>({
  productId: '',
  title: '',
  question: '',
  answer: '',
})

function asFaq(row: unknown): FaqItem {
  return row as FaqItem
}

function formatTime(val?: string | null) {
  if (!val) return '—'
  try {
    return new Date(val).toLocaleString('zh-CN', { hour12: false })
  } catch {
    return val
  }
}

function statusTagType(
  status: string,
): 'primary' | 'success' | 'info' | 'warning' | 'danger' | undefined {
  switch (status) {
    case 'ACTIVE':
      return 'success'
    case 'SUBMITTED':
      return 'warning'
    case 'DISABLED':
    case 'ARCHIVED':
      return 'info'
    default:
      return undefined
  }
}

function statusLabel(status: string) {
  switch (status) {
    case 'ACTIVE':
      return '已发布'
    case 'SUBMITTED':
      return '待审核'
    case 'DRAFT':
      return '草稿'
    case 'DISABLED':
      return '已停用'
    case 'ARCHIVED':
      return '已归档'
    default:
      return status
  }
}

async function load() {
  loading.value = true
  try {
    const res = await adminFaqApi.list({
      productId: filterProductId.value.trim() || undefined,
      status: filterStatus.value || undefined,
      page: page.value,
      size: PAGE_SIZE,
    })
    items.value = res.items || []
    total.value = res.total || 0
  } catch (error) {
    items.value = []
    total.value = 0
    ElMessage.error(resolveApiErrorMessage(error, '加载 FAQ 列表失败'))
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  void load()
}

function resetSearch() {
  filterProductId.value = ''
  filterStatus.value = ''
  page.value = 1
  void load()
}

async function openDetail(row: FaqItem) {
  detailVisible.value = true
  detailLoading.value = true
  currentDetail.value = null
  try {
    currentDetail.value = await adminFaqApi.detail(row.id)
  } catch (error) {
    ElMessage.error(resolveApiErrorMessage(error, '加载 FAQ 详情失败'))
  } finally {
    detailLoading.value = false
  }
}

function openCreate() {
  createForm.productId = ''
  createForm.title = ''
  createForm.question = ''
  createForm.answer = ''
  createVisible.value = true
}

async function submitCreate() {
  if (!createForm.title.trim() || !createForm.question.trim() || !createForm.answer.trim()) {
    ElMessage.warning('请填写标题、问题与答案内容')
    return
  }

  createSubmitting.value = true
  try {
    await adminFaqApi.create({
      productId: createForm.productId?.trim() || null,
      title: createForm.title.trim(),
      question: createForm.question.trim(),
      answer: createForm.answer.trim(),
    })
    ElMessage.success('FAQ 创建成功')
    createVisible.value = false
    await load()
  } catch (error) {
    ElMessage.error(resolveApiErrorMessage(error, '创建 FAQ 失败'))
  } finally {
    createSubmitting.value = false
  }
}

async function handleApprove(faq: FaqItem, version: FaqVersionItem) {
  try {
    await ElMessageBox.confirm(
      `确认审核通过并发布 FAQ「${faq.title}」v${version.versionNo}？\n发布后将自动同步至知识库参与 RAG 检索。`,
      '审核发布确认',
      { confirmButtonText: '审核发布', cancelButtonText: '取消', type: 'success' },
    )
  } catch {
    return
  }

  actionLoadingId.value = `${faq.id}-${version.id}`
  try {
    const res = await adminFaqApi.approveVersion(faq.id, version.id, faq.version)
    ElMessage.success(
      `v${version.versionNo} 审核发布成功，已生成知识源 #${res.knowledgeSourceId} 与任务 #${res.indexJobNo}`,
    )
    if (detailVisible.value && currentDetail.value?.faq.id === faq.id) {
      currentDetail.value = res.faq
    }
    await load()
  } catch (error) {
    ElMessage.error(resolveApiErrorMessage(error, '审核发布失败'))
  } finally {
    actionLoadingId.value = null
  }
}

async function handleSubmitForReview(faq: FaqItem, version: FaqVersionItem) {
  actionLoadingId.value = `${faq.id}-${version.id}`
  try {
    const res = await adminFaqApi.submitVersion(faq.id, version.id, faq.version)
    ElMessage.success(`v${version.versionNo} 已提交审核`)
    if (detailVisible.value && currentDetail.value?.faq.id === faq.id) {
      currentDetail.value = res
    }
    await load()
  } catch (error) {
    ElMessage.error(resolveApiErrorMessage(error, '提交审核失败'))
  } finally {
    actionLoadingId.value = null
  }
}

onMounted(() => {
  void load()
})
</script>

<template>
  <div class="cs-page">
    <header class="page-head">
      <div>
        <p class="micro">客服与质量 · B16</p>
        <h1>FAQ 管理</h1>
        <p class="caption">
          对照原型 faq.html。维护高频问答知识对，支持版本流转、审核发布与 RAG 检索联动。
        </p>
      </div>
      <div class="head-actions">
        <span class="caption mr-12">规则：每个问题同一时间只有一个 ACTIVE 版本</span>
        <el-button type="primary" size="small" @click="openCreate">＋ 新建 FAQ</el-button>
      </div>
    </header>

    <el-form class="toolbar" inline @submit.prevent="search">
      <el-form-item label="适用商品 ID">
        <el-input v-model="filterProductId" clearable placeholder="商品 ID，留空全部" style="width: 180px" />
      </el-form-item>
      <el-form-item label="状态">
        <el-select v-model="filterStatus" clearable placeholder="全部" style="width: 140px">
          <el-option v-for="item in FAQ_STATUSES" :key="item" :label="statusLabel(item)" :value="item" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" :loading="loading" @click="search">查询</el-button>
        <el-button :disabled="loading" @click="resetSearch">重置</el-button>
      </el-form-item>
    </el-form>

    <el-card shadow="never">
      <el-table v-loading="loading" :data="items" empty-text="暂无 FAQ 数据" stripe>
        <el-table-column label="问题" min-width="280">
          <template #default="{ row }">
            <strong>{{ asFaq(row).title }}</strong>
            <p class="caption mt-4">编码：{{ asFaq(row).faqCode }} · 更新于 {{ formatTime(asFaq(row).updatedAt) }}</p>
          </template>
        </el-table-column>
        <el-table-column label="适用商品" width="160">
          <template #default="{ row }">
            <span v-if="asFaq(row).productId">商品 #{{ asFaq(row).productId }}</span>
            <span v-else class="text-secondary">全店通用</span>
          </template>
        </el-table-column>
        <el-table-column label="版本" width="120" align="center">
          <template #default="{ row }">
            <span v-if="asFaq(row).activeVersionNo">v{{ asFaq(row).activeVersionNo }}</span>
            <span v-else-if="asFaq(row).latestVersionNo" class="text-warning">
              v{{ asFaq(row).latestVersionNo }} ({{ statusLabel(asFaq(row).latestVersionStatus || '') }})
            </span>
            <span v-else>—</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="120" align="center">
          <template #default="{ row }">
            <el-tag size="small" :type="statusTagType(asFaq(row).status)">
              {{ statusLabel(asFaq(row).status) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="180" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(asFaq(row))">查看与版本</el-button>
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
    </el-card>

    <div class="retention-notice mt-16">
      <el-alert
        type="info"
        :closable="false"
        show-icon
        title="知识联动规则"
        description="FAQ 发布后进入知识库参与 RAG 检索；命中量过低（30 天 < 5 次）的 FAQ 会进入优化建议列表。"
      />
    </div>

    <!-- 新建 FAQ 对话框 -->
    <el-dialog v-model="createVisible" title="新建 FAQ 问答对" width="560px" destroy-on-close>
      <el-form label-position="top">
        <el-form-item label="标题 / 概述" required>
          <el-input v-model="createForm.title" placeholder="如：智听 Pro 如何连接两台设备？" maxlength="200" show-word-limit />
        </el-form-item>
        <el-form-item label="适用商品 ID（留空为全店通用）">
          <el-input v-model="createForm.productId" placeholder="可选，关联特定商品 ID" />
        </el-form-item>
        <el-form-item label="标准问题" required>
          <el-input v-model="createForm.question" type="textarea" :rows="2" placeholder="用户常问的标准问题句式" maxlength="1000" />
        </el-form-item>
        <el-form-item label="标准答案内容" required>
          <el-input v-model="createForm.answer" type="textarea" :rows="4" placeholder="解答内容，发布后进入 RAG 知识检索" maxlength="5000" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="createSubmitting" @click="submitCreate">创建 FAQ</el-button>
      </template>
    </el-dialog>

    <!-- 版本流转与详情抽屉 -->
    <el-drawer
      v-model="detailVisible"
      :title="`FAQ 详情 · ${currentDetail?.faq.title || '加载中…'}`"
      size="640px"
      destroy-on-close
    >
      <div v-loading="detailLoading" class="detail-container">
        <template v-if="currentDetail">
          <div class="faq-meta-card mb-16">
            <h3>{{ currentDetail.faq.title }}</h3>
            <p class="caption">
              编码：{{ currentDetail.faq.faqCode }} · 适用：{{ currentDetail.faq.productId ? `商品 #${currentDetail.faq.productId}` : '全店通用' }} · 状态：
              <el-tag size="small" :type="statusTagType(currentDetail.faq.status)">{{ statusLabel(currentDetail.faq.status) }}</el-tag>
            </p>
          </div>

          <h4>版本历史与审核流转</h4>
          <div class="version-list">
            <div
              v-for="ver in currentDetail.versions"
              :key="ver.id"
              class="version-card mb-16"
              :class="{ 'version-card--active': ver.status === 'ACTIVE' }"
            >
              <div class="version-card__head">
                <strong>v{{ ver.versionNo }}</strong>
                <el-tag size="small" :type="statusTagType(ver.status)">{{ statusLabel(ver.status) }}</el-tag>
                <span class="caption">创建于 {{ formatTime(ver.createdAt) }}</span>
              </div>
              <div class="version-card__body">
                <p><strong>问：</strong>{{ ver.question }}</p>
                <p class="mt-4"><strong>答：</strong>{{ ver.answer }}</p>
              </div>
              <div v-if="ver.knowledgeVersionId || ver.indexJobNo" class="version-card__rag">
                <span class="micro">RAG 知识联动</span>
                <p class="caption">
                  知识版本 ID: {{ ver.knowledgeVersionId || '—' }} ({{ ver.knowledgeVersionStatus || '—' }}) · 索引任务: {{ ver.indexJobNo || '—' }} ({{ ver.indexJobStatus || '—' }})
                </p>
              </div>
              <div class="version-card__actions mt-8">
                <el-button
                  v-if="ver.status === 'DRAFT'"
                  size="small"
                  type="primary"
                  :loading="actionLoadingId === `${currentDetail.faq.id}-${ver.id}`"
                  @click="handleSubmitForReview(currentDetail.faq, ver)"
                >
                  提交审核
                </el-button>
                <el-button
                  v-if="ver.status === 'SUBMITTED'"
                  size="small"
                  type="success"
                  :loading="actionLoadingId === `${currentDetail.faq.id}-${ver.id}`"
                  @click="handleApprove(currentDetail.faq, ver)"
                >
                  审核通过并发布生效
                </el-button>
              </div>
            </div>
          </div>
        </template>
      </div>
    </el-drawer>
  </div>
</template>

<style scoped>
.cs-page {
  padding: 8px 4px 24px;
}
.page-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  margin-bottom: 16px;
}
.page-head h1 {
  margin: 4px 0 8px;
  font-size: 22px;
}
.head-actions {
  display: flex;
  align-items: center;
}
.mr-12 {
  margin-right: 12px;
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
.mt-4 {
  margin-top: 4px;
}
.mt-8 {
  margin-top: 8px;
}
.mt-16 {
  margin-top: 16px;
}
.pager {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-top: 16px;
}
.text-secondary {
  color: #909399;
}
.text-warning {
  color: #e6a23c;
}
.faq-meta-card {
  background: #f8f9fb;
  border-radius: 8px;
  padding: 14px 16px;
}
.faq-meta-card h3 {
  margin: 0 0 6px;
  font-size: 16px;
}
.version-card {
  border: 1px solid #ebeef5;
  border-radius: 8px;
  padding: 12px 16px;
  background: #fafafa;
}
.version-card--active {
  border-color: #67c23a;
  background: #f0f9eb;
}
.version-card__head {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 8px;
}
.version-card__body {
  font-size: 13px;
  line-height: 1.6;
  color: #303133;
}
.version-card__rag {
  margin-top: 8px;
  padding: 6px 10px;
  background: #f4f4f5;
  border-radius: 4px;
}
.version-card__actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}
</style>
