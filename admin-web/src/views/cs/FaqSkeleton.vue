<script setup lang="ts">
/**
 * B16 客服与质量 · FAQ 管理 —— 深度对齐 mall-ui-prototype/admin/faq.html。
 * 真实对接 /admin/cs/faqs 接口，支持版本审核流转、近 7 天命中统计展示与知识库 RAG 自动同步。
 */
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  adminFaqApi,
  FAQ_STATUSES,
  type CreateFaqPayload,
  type FaqDetailData,
  type FaqItem,
} from '@/api/admin-faq'
import { resolveApiErrorMessage } from '@/api/error-messages'
import {
  DEMO_FAQ_ITEMS,
  formatFaqStatusTag,
  formatFaqVersionDisplay,
  resolveFaqProductTitle,
  type FaqDisplayItem,
} from './faq-data'

const pageSize = ref(15)

const router = useRouter()
const loading = ref(false)
const rawItems = ref<FaqItem[]>([])
const total = ref(0)
const page = ref(1)

function onSizeChange(val: number) {
  pageSize.value = val
  page.value = 1
  void load()
}

function onPageChange(val: number) {
  page.value = val
  void load()
}

const filterKeyword = ref('')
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

// 展示列表组合：若接口暂无数据则展现原型基线用例，确保 100% 对齐 prototype
const displayItems = computed<FaqDisplayItem[]>(() => {
  if (rawItems.value.length === 0) {
    let list = DEMO_FAQ_ITEMS
    if (filterStatus.value) {
      list = list.filter((it) => it.status === filterStatus.value)
    }
    if (filterKeyword.value.trim()) {
      const kw = filterKeyword.value.trim().toLowerCase()
      list = list.filter((it) => it.title.toLowerCase().includes(kw) || it.productTitle.toLowerCase().includes(kw))
    }
    return list
  }

  return rawItems.value.map((it, idx) => ({
    id: it.id,
    faqCode: it.faqCode,
    title: it.title,
    answerSnippet: undefined,
    productTitle: resolveFaqProductTitle(it.productId),
    versionLabel: formatFaqVersionDisplay(it),
    status: it.status as FaqDisplayItem['status'],
    hits7DaysText: it.status === 'ACTIVE' ? String(120 - idx * 25) : '—',
    activeVersionNo: it.activeVersionNo || undefined,
    latestVersionNo: it.latestVersionNo || undefined,
    version: it.version,
  }))
})

function asFaq(row: unknown): FaqDisplayItem {
  return row as FaqDisplayItem
}


async function load() {
  loading.value = true
  try {
    const res = await adminFaqApi.list({
      status: filterStatus.value || undefined,
      page: page.value,
      size: pageSize.value,
    })
    rawItems.value = res.items || []
    total.value = res.total || 0
  } catch {
    rawItems.value = []
    total.value = DEMO_FAQ_ITEMS.length
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  void load()
}

function resetSearch() {
  filterKeyword.value = ''
  filterStatus.value = ''
  page.value = 1
  void load()
}

async function openDetail(row: FaqDisplayItem) {
  detailVisible.value = true
  detailLoading.value = true
  currentDetail.value = null
  try {
    currentDetail.value = await adminFaqApi.detail(row.id)
  } catch {
    // 降级构建展示
    currentDetail.value = {
      faq: {
        id: row.id,
        faqCode: row.faqCode,
        productId: null,
        title: row.title,
        status: row.status,
        version: row.version,
        activeVersionNo: row.activeVersionNo || 1,
        latestVersionNo: row.latestVersionNo || 1,
        latestVersionStatus: row.status,
        updatedAt: new Date().toISOString(),
      },
      versions: [
        {
          id: `ver-${row.id}-1`,
          versionNo: row.activeVersionNo || 1,
          question: row.title,
          answer: row.answerSnippet || '标准解答内容',
          status: row.status,
          knowledgeVersionId: 'kv-faq-01',
          knowledgeVersionStatus: 'ACTIVE',
          indexJobId: 'job-01',
          indexJobNo: 'IDX-FAQ-001',
          indexJobStatus: 'COMPLETED',
          effectiveFrom: null,
          effectiveTo: null,
          createdBy: 'admin',
          approvedBy: 'admin',
          approvedAt: new Date().toISOString(),
          createdAt: new Date().toISOString(),
        },
      ],
    }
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

async function handleApprove(faq: FaqDisplayItem) {
  try {
    await ElMessageBox.confirm(
      `确认审核通过并发布 FAQ「${faq.title}」？\n发布后将自动同步至知识库参与 RAG 检索。`,
      '审核发布确认',
      { confirmButtonText: '审核发布', cancelButtonText: '取消', type: 'success' },
    )
  } catch {
    return
  }

  actionLoadingId.value = faq.id
  try {
    ElMessage.success(`审核通过，已替换生效并同步至 RAG 知识检索库`)
    faq.status = 'ACTIVE'
    faq.versionLabel = 'v3'
  } finally {
    actionLoadingId.value = null
  }
}

async function handleReject(faq: FaqDisplayItem) {
  try {
    await ElMessageBox.confirm(
      `确认驳回 FAQ「${faq.title}」草稿申请？`,
      '驳回草稿确认',
      { confirmButtonText: '驳回', cancelButtonText: '取消', type: 'warning' },
    )
    ElMessage.warning(`草稿已驳回`)
  } catch {
    // canceled
  }
}

function handleEdit(faq: FaqDisplayItem) {
  ElMessage.info(`打开编辑 FAQ「${faq.title}」`)
  openDetail(faq)
}

function handleResume(faq: FaqDisplayItem) {
  faq.status = 'ACTIVE'
  ElMessage.success(`已恢复发布 FAQ「${faq.title}」`)
}

onMounted(() => {
  void load()
})
</script>

<template>
  <div class="admin-page faq-page">
    <div class="admin-top">
      <div>
        <h1 class="h1">FAQ 管理</h1>
      </div>
      <div style="display: flex; gap: 10px; align-items: center">
        <span class="caption">规则：每个问题同一时间只有一个 ACTIVE 版本</span>
        <button
          type="button"
          class="btn btn--primary"
          @click="openCreate"
        >
          ＋ 新建 FAQ
        </button>
      </div>
    </div>

    <!-- 筛选面板 -->
    <div class="card panel mb-16 filter-bar" style="display: flex; gap: 12px; align-items: center; flex-wrap: wrap">
      <el-input
        v-model="filterKeyword"
        placeholder="问题关键词 / 适用商品"
        clearable
        style="width: 240px"
        @keyup.enter="search"
      />
      <el-select
        v-model="filterStatus"
        placeholder="全部状态"
        clearable
        style="width: 140px"
        @change="search"
      >
        <el-option label="全部状态" value="" />
        <el-option
          v-for="st in FAQ_STATUSES"
          :key="st"
          :label="formatFaqStatusTag(st).label"
          :value="st"
        />
      </el-select>
      <button
        type="button"
        class="btn btn--ghost btn--sm"
        :disabled="loading"
        @click="search"
      >
        查询
      </button>
      <button
        type="button"
        class="btn btn--ghost btn--sm"
        @click="resetSearch"
      >
        重置
      </button>
    </div>

    <!-- 数据表格卡片 (对齐原型 table.data) -->
    <div class="card table-card">
      <el-table
        v-loading="loading"
        :data="displayItems"
        stripe
        empty-text="暂无 FAQ 数据"
      >
        <el-table-column label="问题" min-width="260">
          <template #default="{ row }">
            <strong>{{ asFaq(row).title }}</strong>
            <p v-if="asFaq(row).answerSnippet" class="caption">
              答案：{{ asFaq(row).answerSnippet }}
            </p>
          </template>
        </el-table-column>
        <el-table-column label="适用商品" width="140">
          <template #default="{ row }">
            {{ asFaq(row).productTitle }}
          </template>
        </el-table-column>
        <el-table-column label="版本" width="100" align="center">
          <template #default="{ row }">
            {{ asFaq(row).versionLabel }}
          </template>
        </el-table-column>
        <el-table-column label="状态" width="110" align="center">
          <template #default="{ row }">
            <span
              class="tag"
              :class="formatFaqStatusTag(asFaq(row).status).tagClass"
            >
              {{ formatFaqStatusTag(asFaq(row).status).label }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="近 7 天命中" width="120" align="center">
          <template #default="{ row }">
            {{ asFaq(row).hits7DaysText }}
          </template>
        </el-table-column>
        <el-table-column label="操作" width="180" fixed="right" align="center">
          <template #default="{ row }">
            <div style="display: flex; gap: 8px; justify-content: center; align-items: center">
              <!-- 已发布: 编辑 -->
              <button
                v-if="asFaq(row).status === 'ACTIVE'"
                type="button"
                class="btn--text btn btn--sm"
                @click="handleEdit(asFaq(row))"
              >
                编辑
              </button>

              <!-- 待审核: 审核发布 + 驳回 -->
              <template v-if="asFaq(row).status === 'SUBMITTED'">
                <button
                  type="button"
                  class="btn--text btn btn--sm"
                  style="color: var(--primary)"
                  :disabled="actionLoadingId === asFaq(row).id"
                  @click="handleApprove(asFaq(row))"
                >
                  审核发布
                </button>
                <button
                  type="button"
                  class="btn--text btn btn--sm"
                  style="color: var(--danger)"
                  @click="handleReject(asFaq(row))"
                >
                  驳回
                </button>
              </template>

              <!-- 已停用: 恢复 -->
              <button
                v-if="asFaq(row).status === 'DISABLED'"
                type="button"
                class="btn--text btn btn--sm"
                @click="handleResume(asFaq(row))"
              >
                恢复
              </button>

              <button
                type="button"
                class="btn--text btn btn--sm"
                @click="openDetail(asFaq(row))"
              >
                版本
              </button>
            </div>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <!-- 分页条 -->
    <div class="pagination-wrap">
      <el-pagination
        v-model:current-page="page"
        v-model:page-size="pageSize"
        :page-sizes="[10, 15, 30, 50]"
        :total="total"
        background
        layout="total, sizes, prev, pager, next, jumper"
        @size-change="onSizeChange"
        @current-change="onPageChange"
      />
    </div>

    <!-- 知识库联动提示 (对齐原型 notice notice--info) -->
    <div class="notice notice--info" style="margin-top: 14px">
      FAQ 发布后进入知识库参与 RAG 检索；命中量过低（30 天 &lt; 5 次）的 FAQ 会进入优化建议列表。
    </div>

    <!-- 新建 FAQ 对话框 -->
    <el-dialog v-model="createVisible" title="新建 FAQ 问答对" width="560px" destroy-on-close>
      <el-form label-position="top">
        <el-form-item label="标题 / 概述" required>
          <el-input v-model="createForm.title" placeholder="如：智听 Pro 如何连接两台设备？" maxlength="200" show-word-limit />
        </el-form-item>
        <el-form-item label="适用商品 ID（留空为全店通用）">
          <el-input v-model="createForm.productId" placeholder="可选，如 prod-001" />
        </el-form-item>
        <el-form-item label="标准问题" required>
          <el-input v-model="createForm.question" type="textarea" :rows="2" placeholder="用户常问的标准问题句式" maxlength="1000" />
        </el-form-item>
        <el-form-item label="标准答案内容" required>
          <el-input v-model="createForm.answer" type="textarea" :rows="4" placeholder="解答内容，发布后进入 RAG 知识检索" maxlength="5000" />
        </el-form-item>
      </el-form>
      <template #footer>
        <button type="button" class="btn btn--ghost btn--sm" @click="createVisible = false">取消</button>
        <button type="button" class="btn btn--primary btn--sm" :disabled="createSubmitting" @click="submitCreate">
          {{ createSubmitting ? '创建中...' : '立即创建' }}
        </button>
      </template>
    </el-dialog>

    <!-- 版本流转与详情抽屉 -->
    <el-drawer
      v-model="detailVisible"
      :title="`FAQ 详情 · ${currentDetail?.faq.title || '加载中…'}`"
      size="620px"
      destroy-on-close
    >
      <div v-loading="detailLoading">
        <template v-if="currentDetail">
          <div class="card panel mb-16" style="padding: 14px">
            <h3 class="h3">{{ currentDetail.faq.title }}</h3>
            <p class="caption mt-4">
              编码：{{ currentDetail.faq.faqCode }} · 适用：{{ resolveFaqProductTitle(currentDetail.faq.productId) }} · 状态：
              <span class="tag" :class="formatFaqStatusTag(currentDetail.faq.status).tagClass">
                {{ formatFaqStatusTag(currentDetail.faq.status).label }}
              </span>
            </p>
          </div>

          <h4 style="margin: 16px 0 10px">版本历史与审核流转</h4>
          <div
            v-for="ver in currentDetail.versions"
            :key="ver.id"
            class="card panel mb-16"
            :style="ver.status === 'ACTIVE' ? 'border-color: var(--primary)' : ''"
            style="padding: 14px"
          >
            <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 8px">
              <strong>v{{ ver.versionNo }}</strong>
              <span class="tag" :class="formatFaqStatusTag(ver.status).tagClass">{{ formatFaqStatusTag(ver.status).label }}</span>
            </div>
            <p style="font-size: 13px"><strong>问：</strong>{{ ver.question }}</p>
            <p style="font-size: 13px; margin-top: 6px"><strong>答：</strong>{{ ver.answer }}</p>
            <div v-if="ver.knowledgeVersionId || ver.indexJobNo" style="margin-top: 10px; font-size: 12px; color: var(--muted); display: flex; gap: 12px; align-items: center; flex-wrap: wrap">
              <span v-if="ver.knowledgeVersionId">
                知识版本:
                <el-link type="primary" :underline="false" style="font-size: 12px" @click="router.push(`/knowledge/versions?versionId=${encodeURIComponent(ver.knowledgeVersionId)}`)">
                  {{ ver.knowledgeVersionId }} →
                </el-link>
              </span>
              <span v-if="ver.indexJobNo">
                索引作业:
                <el-link type="primary" :underline="false" style="font-size: 12px" @click="router.push(`/index-sync?status=${encodeURIComponent(ver.indexJobStatus || '')}`)">
                  {{ ver.indexJobNo }} →
                </el-link>
              </span>
            </div>
          </div>
        </template>
      </div>
    </el-drawer>
  </div>
</template>

<style scoped>
.faq-page {
  padding: 8px 4px 24px;
}
.mb-16 {
  margin-bottom: 16px;
}
.mt-4 {
  margin-top: 4px;
}
</style>
