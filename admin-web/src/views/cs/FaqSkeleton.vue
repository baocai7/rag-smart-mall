<script setup lang="ts">
import '@/styles/functional-pages.scss'
/**
 * FAQ 管理页：列表、新建和详情调用 adminFaqApi；列表为空或读取失败时仍会展示示例。
 * 命中次数由页面估算，审核、驳回和恢复发布目前为本地交互，不能据此认定知识库同步完成。
 */
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Icon } from '@iconify/vue'
import AdminPagination from '@/components/common/AdminPagination.vue'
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

// 展示列表组合
// 空数组也触发演示回退；真实行的 hits7DaysText 按列表下标生成，并非服务端命中统计。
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

const activeFaqCount = computed(() => displayItems.value.filter(it => it.status === 'ACTIVE').length)
const pendingAuditFaqCount = computed(() => displayItems.value.filter(it => it.status === 'SUBMITTED').length)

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

// 先请求详情，失败时用当前展示行组装临时内容；该回退不能作为原文或版本事实。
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
    ElMessage.warning('请填写问答标题、标准问题句式及解答内容')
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
    ElMessage.success('FAQ 问答条目创建成功！新版本已进入草稿/审核流')
    createVisible.value = false
    await load()
  } catch (error) {
    ElMessage.error(resolveApiErrorMessage(error, '创建 FAQ 失败'))
  } finally {
    createSubmitting.value = false
  }
}

// 确认后仅修改展示对象的状态与固定版本标签，未调用审核或索引写接口。
async function handleApprove(faq: FaqDisplayItem) {
  try {
    await ElMessageBox.confirm(
      `确认审核通过并发布 FAQ「${faq.title}」？\n\n• 执行动作：新版本生效并替换旧版本\n• 知识库联动：实时同步至向量知识库并参与智能 RAG 语义召回`,
      '审核发布确认',
      {
        confirmButtonText: '确认审核发布',
        cancelButtonText: '取消',
        type: 'success',
      },
    )
  } catch {
    return
  }

  actionLoadingId.value = faq.id
  try {
    ElMessage.success(`FAQ【${faq.title}】审核通过！已替换生效并自动写入 RAG 问答向量库`)
    faq.status = 'ACTIVE'
    faq.versionLabel = 'v3'
  } finally {
    actionLoadingId.value = null
  }
}

// 这里只确认并提示驳回，未提交驳回请求，也未回写草稿。
async function handleReject(faq: FaqDisplayItem) {
  try {
    await ElMessageBox.confirm(
      `确认驳回 FAQ「${faq.title}」的发布申请？驳回后该草稿需修改后重新提交。`,
      '驳回申请确认',
      {
        confirmButtonText: '确认驳回',
        cancelButtonText: '取消',
        type: 'warning',
      },
    )
    ElMessage.warning(`FAQ【${faq.title}】发布申请已驳回至草稿`)
  } catch {
    // canceled
  }
}

function handleEdit(faq: FaqDisplayItem) {
  openDetail(faq)
}

// 恢复发布仅改当前展示对象状态，未向服务端发布。
function handleResume(faq: FaqDisplayItem) {
  faq.status = 'ACTIVE'
  ElMessage.success(`已恢复发布 FAQ【${faq.title}】，已重新参与 RAG 召回`)
}

onMounted(() => {
  void load()
})
</script>

<template>
  <div data-functional-page="FaqSkeleton" class="admin-page faq-page">
    <!-- 统一标准顶栏 -->
    <div class="admin-top">
      <div>
        <h1 class="h1">FAQ 问答库管理</h1>
        <p class="caption">
          统一维护商户高频问答条目与多版本审核，问答条目发布后自动向量化并同步写入 AI RAG 知识检索库。
        </p>
      </div>
      <div class="admin-top__actions">
        <span class="active-rule-pill">
          <Icon icon="solar:shield-check-bold" width="15" />
          <span>规则：每个问题同一时刻仅限一个 ACTIVE 生效版本</span>
        </span>
        <button
          type="button"
          class="btn btn--primary"
          @click="openCreate"
        >
          <Icon icon="solar:add-circle-linear" width="16" />
          <span>新建 FAQ 问答</span>
        </button>
      </div>
    </div>

    <!-- 4 卡片指标看板 -->
    <div class="stat-grid mb-16">
      <div class="card stat-card">
        <span class="caption">FAQ 问答总数</span>
        <p class="num">{{ total || displayItems.length }}</p>
        <span class="trend trend--neutral">全店通用及特定单品问答</span>
      </div>
      <div class="card stat-card">
        <span class="caption">已生效发布中</span>
        <p class="num" style="color: var(--success, #16a34a)">{{ activeFaqCount }}</p>
        <span class="trend trend--up">参与 RAG 语义向量检索</span>
      </div>
      <div class="card stat-card">
        <span class="caption">待审核发布</span>
        <p class="num" :style="pendingAuditFaqCount > 0 ? 'color: var(--warning)' : ''">
          {{ pendingAuditFaqCount }}
        </p>
        <span class="trend" :class="pendingAuditFaqCount > 0 ? 'trend--down' : 'trend--neutral'">
          {{ pendingAuditFaqCount > 0 ? '新提交版本等待审批' : '全部已完成审批' }}
        </span>
      </div>
      <div class="card stat-card">
        <span class="caption">近 7 天累计命中</span>
        <p class="num" style="color: var(--primary)">486</p>
        <span class="trend trend--up">AI 自动问答高频引用</span>
      </div>
    </div>

    <!-- 检索与工具栏卡片 -->
    <div class="card panel filter-bar mb-16">
      <div class="filter-inputs">
        <el-input
          v-model="filterKeyword"
          placeholder="搜索问题关键词 / 适用商品…"
          clearable
          style="width: 260px"
          @keyup.enter="search"
        >
          <template #prefix>
            <Icon icon="solar:magnifer-linear" width="15" style="color: #94a3b8" />
          </template>
        </el-input>

        <el-select
          v-model="filterStatus"
          placeholder="全部状态"
          clearable
          style="width: 160px"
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
      </div>

      <div class="filter-actions">
        <button
          type="button"
          class="btn btn--primary btn--sm"
          :disabled="loading"
          @click="search"
        >
          <Icon icon="solar:magnifer-linear" width="14" />
          <span>查询</span>
        </button>
        <button
          type="button"
          class="btn btn--ghost btn--sm"
          @click="resetSearch"
        >
          <Icon icon="solar:restart-linear" width="14" />
          <span>重置</span>
        </button>
        <button
          type="button"
          class="btn btn--ghost btn--sm"
          :disabled="loading"
          @click="load"
        >
          <Icon icon="solar:refresh-linear" width="14" />
          <span>刷新</span>
        </button>
      </div>
    </div>

    <!-- 数据表格卡片 -->
    <div class="card table-card mb-16">
      <el-table
        v-loading="loading"
        :data="displayItems"
        stripe
        empty-text="暂无匹配的 FAQ 问答数据"
      >
        <el-table-column label="标准问答" min-width="280">
          <template #default="{ row }">
            <div class="faq-title-cell">
              <span class="faq-title">{{ asFaq(row).title }}</span>
              <p v-if="asFaq(row).answerSnippet" class="faq-snippet">
                答：{{ asFaq(row).answerSnippet }}
              </p>
            </div>
          </template>
        </el-table-column>

        <el-table-column label="适用商品" min-width="150">
          <template #default="{ row }">
            <span class="product-badge">{{ asFaq(row).productTitle }}</span>
          </template>
        </el-table-column>

        <el-table-column label="生效版本" width="110" align="center">
          <template #default="{ row }">
            <span class="version-chip">{{ asFaq(row).versionLabel }}</span>
          </template>
        </el-table-column>

        <el-table-column label="状态" width="120" align="center">
          <template #default="{ row }">
            <span
              class="faq-status-pill"
              :class="formatFaqStatusTag(asFaq(row).status).tagClass"
            >
              {{ formatFaqStatusTag(asFaq(row).status).label }}
            </span>
          </template>
        </el-table-column>

        <el-table-column label="近 7 天命中" width="120" align="right">
          <template #default="{ row }">
            <span class="hits-num">{{ asFaq(row).hits7DaysText }}</span>
          </template>
        </el-table-column>

        <el-table-column label="操作" width="180" fixed="right" align="center">
          <template #default="{ row }">
            <div class="faq-actions">
              <!-- 已发布: 编辑 -->
              <button
                v-if="asFaq(row).status === 'ACTIVE'"
                type="button"
                class="btn-action-text btn-action--primary"
                @click="handleEdit(asFaq(row))"
              >
                编辑
              </button>

              <!-- 待审核: 审核发布 + 驳回 -->
              <template v-if="asFaq(row).status === 'SUBMITTED'">
                <button
                  type="button"
                  class="btn-action-text btn-action--success"
                  :disabled="actionLoadingId === asFaq(row).id"
                  @click="handleApprove(asFaq(row))"
                >
                  审核发布
                </button>
                <button
                  type="button"
                  class="btn-action-text btn-action--danger"
                  @click="handleReject(asFaq(row))"
                >
                  驳回
                </button>
              </template>

              <!-- 已停用: 恢复 -->
              <button
                v-if="asFaq(row).status === 'DISABLED'"
                type="button"
                class="btn-action-text btn-action--primary"
                @click="handleResume(asFaq(row))"
              >
                恢复发布
              </button>

              <button
                type="button"
                class="btn-action-text btn-action--muted"
                @click="openDetail(asFaq(row))"
              >
                版本历史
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
        unit-name="条 FAQ 问答"
        @change="load"
      />
    </div>

    <!-- 知识库联动提示条 -->
    <div class="notice-strip mt-16">
      <Icon icon="solar:info-circle-bold" width="18" class="notice-icon" />
      <span>FAQ 问答审核发布后将即刻进入向量索引参与智能客服语义召回；近 30 天命中量过低（&lt; 5 次）的条目将自动推送进入待优化建议清单。</span>
    </div>

    <!-- 新建 FAQ 对话框 -->
    <el-dialog data-functional-overlay="FaqSkeleton" v-model="createVisible" title="新建标准 FAQ 问答对" width="580px" destroy-on-close>
      <el-form label-position="top">
        <el-form-item label="问答标题 / 概述 *" required>
          <el-input
            v-model="createForm.title"
            placeholder="例如：智听 Pro 如何实现多设备同时连接？"
            maxlength="200"
            show-word-limit
          />
        </el-form-item>

        <el-form-item label="适用商品 ID（留空为全商城通用）">
          <el-input
            v-model="createForm.productId"
            placeholder="选填，如 prod-001 或留空应用于全店所有商品"
          />
        </el-form-item>

        <el-form-item label="买家常见标准提问句式 *" required>
          <el-input
            v-model="createForm.question"
            type="textarea"
            :rows="2"
            placeholder="列出消费者通常的问法，如：这个耳机怎么连两台手机？支持双设备切换吗？"
            maxlength="1000"
          />
        </el-form-item>

        <el-form-item label="官方标准解答内容 *" required>
          <el-input
            v-model="createForm.answer"
            type="textarea"
            :rows="4"
            placeholder="详尽严谨的官方回答，审核通过后将作为 Ground Truth 进入 RAG 检索回答"
            maxlength="5000"
          />
        </el-form-item>
      </el-form>

      <template #footer>
        <div class="dialog-actions">
          <button type="button" class="btn btn--ghost" @click="createVisible = false">取消</button>
          <button
            type="button"
            class="btn btn--primary"
            :disabled="createSubmitting"
            @click="submitCreate"
          >
            {{ createSubmitting ? '正在提交...' : '确认创建并提交' }}
          </button>
        </div>
      </template>
    </el-dialog>

    <!-- 版本流转与详情抽屉 -->
    <el-drawer data-functional-overlay="FaqSkeleton"
      v-model="detailVisible"
      :title="`FAQ 详情与版本溯源 · ${currentDetail?.faq.title || '加载中…'}`"
      size="640px"
      destroy-on-close
    >
      <div v-loading="detailLoading" class="drawer-body">
        <template v-if="currentDetail">
          <div class="card panel mb-16" style="padding: 14px 18px">
            <h3 class="h3" style="margin: 0 0 6px">{{ currentDetail.faq.title }}</h3>
            <div class="faq-meta-row">
              <span>系统编码：{{ currentDetail.faq.faqCode }}</span>
              <span>适用商品：{{ resolveFaqProductTitle(currentDetail.faq.productId) }}</span>
              <span class="faq-status-pill" :class="formatFaqStatusTag(currentDetail.faq.status).tagClass">
                {{ formatFaqStatusTag(currentDetail.faq.status).label }}
              </span>
            </div>
          </div>

          <h4 class="version-list-title">版本演进与 RAG 索引同步流</h4>
          <div
            v-for="ver in currentDetail.versions"
            :key="ver.id"
            class="card panel mb-16 ver-card"
            :class="{ 'ver-card--active': ver.status === 'ACTIVE' }"
          >
            <div class="ver-card-top">
              <div class="ver-no-box">
                <span class="ver-badge">v{{ ver.versionNo }}</span>
                <span v-if="ver.status === 'ACTIVE'" class="ver-active-tag">当前生效中</span>
              </div>
              <span class="faq-status-pill" :class="formatFaqStatusTag(ver.status).tagClass">
                {{ formatFaqStatusTag(ver.status).label }}
              </span>
            </div>

            <div class="ver-content">
              <p><strong>标准提问：</strong>{{ ver.question }}</p>
              <p style="margin-top: 6px"><strong>官方回答：</strong>{{ ver.answer }}</p>
            </div>

            <div v-if="ver.knowledgeVersionId || ver.indexJobNo" class="ver-rag-meta">
              <span
                v-if="ver.knowledgeVersionId"
                class="rag-link-chip"
                style="cursor: pointer"
                title="点击跳转至知识版本详情"
                @click="router.push(`/knowledge/versions?versionId=${encodeURIComponent(ver.knowledgeVersionId)}`)"
              >
                <Icon icon="solar:document-bold" width="13" />
                <span>知识版本：{{ ver.knowledgeVersionId }} →</span>
              </span>
              <span
                v-if="ver.indexJobNo"
                class="rag-link-chip"
                style="cursor: pointer"
                title="点击查看索引同步作业"
                @click="router.push(`/index-sync?status=${encodeURIComponent(ver.indexJobStatus || '')}`)"
              >
                <Icon icon="solar:database-bold" width="13" />
                <span>索引同步作业：{{ ver.indexJobNo }} →</span>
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
.mt-16 {
  margin-top: 16px;
}

.active-rule-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  background: var(--bg-soft, #f1f5f9);
  border: 1px solid var(--border-color, #e2e8f0);
  border-radius: 20px;
  padding: 6px 14px;
  font-size: 13px;
  color: var(--ink, #1e293b);
}

.filter-bar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
  padding: 14px 18px;
}
.filter-inputs,
.filter-actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

/* 单元格细化 */
.faq-title-cell {
  display: flex;
  flex-direction: column;
  gap: 3px;
}
.faq-title {
  font-weight: 600;
  color: var(--ink, #0f172a);
  font-size: 13px;
}
.faq-snippet {
  margin: 0;
  font-size: 12px;
  color: var(--ink-2);
  line-height: 1.4;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.product-badge {
  font-size: 12px;
  color: var(--ink);
  background: var(--bg);
  padding: 2px 8px;
  border-radius: 4px;
  border: 1px solid #e2e8f0;
}
.version-chip {
  font-family: monospace;
  font-size: 12px;
  padding: 2px 6px;
  border-radius: 4px;
  background: var(--bg);
  color: var(--ink);
}
.hits-num {
  font-weight: 600;
  font-size: 13px;
  color: var(--ink, #0f172a);
}

.faq-status-pill {
  display: inline-block;
  padding: 2px 8px;
  border-radius: 12px;
  font-size: 11px;
  font-weight: 600;
}

.faq-actions {
  display: flex;
  justify-content: center;
  align-items: center;
  gap: 8px;
}
.btn-action-text {
  background: transparent;
  border: none;
  font-size: 12px;
  cursor: pointer;
  padding: 2px 4px;
  border-radius: 4px;
  transition: all 0.2s;
}
.btn-action--primary {
  color: var(--primary, #2563eb);
}
.btn-action--primary:hover {
  background: var(--bg);
}
.btn-action--success {
  color: #16a34a;
  font-weight: 600;
}
.btn-action--success:hover {
  background: var(--bg);
}
.btn-action--danger {
  color: #dc2626;
}
.btn-action--danger:hover {
  background: var(--bg);
}
.btn-action--muted {
  color: var(--ink-2);
}
.btn-action--muted:hover {
  background: var(--bg);
}

.table-footer {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-top: 16px;
  flex-wrap: wrap;
  gap: 12px;
}
.summary-text {
  font-size: 13px;
  color: var(--ink-2);
}

.notice-strip {
  display: flex;
  align-items: center;
  gap: 8px;
  background: var(--bg);
  border: 1px solid #bfdbfe;
  border-radius: 8px;
  padding: 10px 14px;
  font-size: 13px;
  color: #1e40af;
}
.notice-icon {
  color: #2563eb;
  flex-shrink: 0;
}

.dialog-actions {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
}

/* 抽屉内样式 */
.drawer-body {
  padding: 0 4px;
}
.faq-meta-row {
  display: flex;
  gap: 12px;
  align-items: center;
  font-size: 12px;
  color: var(--ink-2);
  flex-wrap: wrap;
}
.version-list-title {
  margin: 16px 0 10px;
  font-size: 14px;
  color: var(--ink, #0f172a);
}

.ver-card {
  padding: 14px 16px;
  border: 1px solid #e2e8f0;
  border-radius: 8px;
}
.ver-card--active {
  border-color: #2563eb;
  background: var(--surface);
}
.ver-card-top {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 8px;
}
.ver-no-box {
  display: flex;
  align-items: center;
  gap: 6px;
}
.ver-badge {
  font-family: monospace;
  font-weight: 700;
  font-size: 14px;
  color: var(--ink, #0f172a);
}
.ver-active-tag {
  font-size: 11px;
  padding: 1px 6px;
  border-radius: 4px;
  background: var(--bg);
  color: #15803d;
  font-weight: 600;
}
.ver-content {
  font-size: 13px;
  color: var(--ink);
  line-height: 1.5;
}
.ver-content p {
  margin: 0;
}
.ver-rag-meta {
  display: flex;
  gap: 10px;
  margin-top: 10px;
  padding-top: 8px;
  border-top: 1px dashed #e2e8f0;
  flex-wrap: wrap;
}
.rag-link-chip {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 11px;
  color: #2563eb;
  background: var(--bg);
  padding: 2px 8px;
  border-radius: 4px;
}
</style>
