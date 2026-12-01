<script setup lang="ts">
import '@/styles/functional-pages.scss'
/**
 * B25 平台审计 —— 对照原型 mall-ui-prototype/admin/audit.html。
 * 真实接入 /admin/platform/audit-logs 与 /admin/platform/audit-logs/export-requests。
 * 包含高风险申请导出卡片、多维脱敏策略、只读追加结构提示与变更快照审计。
 */
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  adminAuditApi,
  type AuditEntryItem,
} from '@/api/admin-audit'
import {
  AUDIT_ACTION_OPTIONS,
  EXPORT_CONFIRM_STRING,
  formatAuditAction,
  formatAuditActor,
  formatAuditTarget,
  formatAuditTime,
  MASKING_POLICIES,
  shortTraceId,
  validateExportRequest,
} from './audit-data'

const route = useRoute()
const router = useRouter()

const loading = ref(false)
const exporting = ref(false)
const showExportBox = ref(false)
const exportReason = ref('')
const confirmText = ref('')
const maskingPolicy = ref('PHONE_EMAIL')

const keyword = ref('')
const selectedAction = ref('')
const selectedResult = ref('')
const dateRange = ref<[string, string] | null>(null)

const isFocused = computed(() =>
  Boolean(route.query.traceId || route.query.kw || route.query.targetType || route.query.action || route.query.actionCode),
)

function handleClearFocus() {
  keyword.value = ''
  selectedAction.value = ''
  void router.replace({ query: {} })
  void loadAuditLogs(false)
}

const auditLogs = ref<AuditEntryItem[]>([])
const hasMore = ref(false)
const nextCursor = ref<string | null>(null)
const errorAlert = ref<string | null>(null)

// 详情查看弹窗
const detailVisible = ref(false)
const activeEntry = ref<AuditEntryItem | null>(null)
const asAudit = (row: unknown) => row as AuditEntryItem

// 最近一次导出任务状态
const lastExportJob = ref<{ jobNo: string; status: string } | null>(null)

// 查询条件变更时从首批读取；加载更多以 nextCursor 续读并追加，游标不是页码。
async function loadAuditLogs(isLoadMore = false) {
  loading.value = true
  errorAlert.value = null
  const from = dateRange.value?.[0] ? `${dateRange.value[0]}T00:00:00` : undefined
  const to = dateRange.value?.[1] ? `${dateRange.value[1]}T23:59:59` : undefined

  // 智能分配 keyword 到 actorUserId 或 traceId 或 targetType
  const kw = keyword.value.trim()
  const isTrace = kw.startsWith('tr-') || kw.length > 20
  const isUid = /^\d+$/.test(kw)

  try {
    const res = await adminAuditApi.list({
      actorUserId: isUid ? kw : undefined,
      actionCode: selectedAction.value || undefined,
      targetType: !isTrace && !isUid && kw ? kw : undefined,
      resultCode: selectedResult.value || undefined,
      traceId: isTrace ? kw : undefined,
      from,
      to,
      cursor: isLoadMore && nextCursor.value ? nextCursor.value : undefined,
      limit: 50,
    })

    if (isLoadMore) {
      auditLogs.value = [...auditLogs.value, ...res.items]
    } else {
      auditLogs.value = res.items
    }
    hasMore.value = res.hasMore
    nextCursor.value = res.nextCursor
  } catch (err: unknown) {
    errorAlert.value = err instanceof Error ? err.message : '加载审计日志失败'
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  nextCursor.value = null
  void loadAuditLogs(false)
}

function handleReset() {
  keyword.value = ''
  selectedAction.value = ''
  selectedResult.value = ''
  dateRange.value = null
  nextCursor.value = null
  void loadAuditLogs(false)
}

// 验证理由与确认文本后申请异步导出；成功仅代表受理，未在此等待文件生成或下载。
async function submitExport() {
  const check = validateExportRequest(exportReason.value, confirmText.value)
  if (!check.valid) {
    ElMessage.error(check.error || '导出参数校验未通过')
    return
  }

  try {
    await ElMessageBox.confirm(
      '导出申请将提交异步运维作业审核流并脱敏（策略：' +
        (maskingPolicy.value === 'PHONE_EMAIL' ? '手机号/邮箱脱敏' : '全部脱敏') +
        '），是否立即提交？',
      '提交审计导出申请',
      {
        confirmButtonText: '确定提交',
        cancelButtonText: '取消',
        type: 'warning',
      },
    )
    exporting.value = true
    const result = await adminAuditApi.requestExport(
      {
        reason: exportReason.value.trim(),
        confirmationText: EXPORT_CONFIRM_STRING,
      },
      {
        actionCode: selectedAction.value || undefined,
        resultCode: selectedResult.value || undefined,
        from: dateRange.value?.[0],
        to: dateRange.value?.[1],
      },
    )
    lastExportJob.value = {
      jobNo: result.jobNo,
      status: result.status,
    }
    ElMessage.success(`导出申请已受理，任务编号：${result.jobNo}（状态：${result.status}）`)
    showExportBox.value = false
    exportReason.value = ''
    confirmText.value = ''
  } catch {
    // canceled or error
  } finally {
    exporting.value = false
  }
}

function viewDetail(row: AuditEntryItem) {
  activeEntry.value = row
  detailVisible.value = true
}

function copyTrace(traceId: string) {
  if (!traceId) return
  if (navigator?.clipboard?.writeText) {
    void navigator.clipboard.writeText(traceId)
    ElMessage.success(`已复制 Trace ID: ${traceId}`)
  } else {
    ElMessage.info(`Trace ID: ${traceId}`)
  }
}

// 只为详情展示格式化 JSON；解析失败保留原始文本，不改审计内容。
function formatJson(str: string | null): string {
  if (!str) return '（无内容 / 初始新增或已硬删除）'
  try {
    return JSON.stringify(JSON.parse(str), null, 2)
  } catch {
    return str
  }
}

onMounted(() => {
  const qTrace = typeof route.query.traceId === 'string' ? route.query.traceId : ''
  const qKw = typeof route.query.kw === 'string' ? route.query.kw : ''
  const qTarget = typeof route.query.targetType === 'string' ? route.query.targetType : ''
  const qAction =
    typeof route.query.action === 'string'
      ? route.query.action
      : typeof route.query.actionCode === 'string'
        ? route.query.actionCode
        : ''
  if (qTrace) keyword.value = qTrace
  else if (qTarget) keyword.value = qTarget
  else if (qKw) keyword.value = qKw
  if (qAction) selectedAction.value = qAction
  void loadAuditLogs(false)
})
</script>

<template>
  <div data-functional-page="AuditSkeleton" class="admin-page audit-page">
    <div class="admin-top">
      <div>
        <h1 class="h1">审计日志</h1>
        <p class="caption">
          全量管理端操作留痕，支持 traceId 全链路追溯与敏感字段递归脱敏；只读追加结构，保留期 3 年。
        </p>
      </div>
      <div class="admin-top__actions">
        <button
          type="button"
          class="btn btn--danger-ghost btn--sm"
          @click="showExportBox = !showExportBox"
        >
          {{ showExportBox ? '收起导出' : '导出（需理由）' }}
        </button>
        <button
          type="button"
          class="btn btn--ghost btn--sm"
          :disabled="loading"
          @click="handleSearch"
        >
          刷新
        </button>
      </div>
    </div>

    <!-- 高风险操作：导出审计日志卡片 (对齐原型 #exportBox) -->
    <div
      v-if="showExportBox"
      id="exportBox"
      class="card panel mb-16 export-box"
    >
      <h3 class="h3" style="color: var(--danger); margin-bottom: 8px">
        高风险操作：导出审计日志
      </h3>
      <div class="grid-2 mb-16">
        <div class="field">
          <label>导出理由 <b>*</b> <span class="caption">（≥20 字）</span></label>
          <el-input
            v-model="exportReason"
            type="textarea"
            :rows="2"
            maxlength="500"
            show-word-limit
            placeholder="如：毕设验收材料 / 安全合规归档审计"
          />
        </div>
        <div class="field">
          <label>脱敏策略</label>
          <el-select v-model="maskingPolicy" style="width: 100%">
            <el-option
              v-for="p in MASKING_POLICIES"
              :key="p.value"
              :label="p.label"
              :value="p.value"
            />
          </el-select>
          <div style="margin-top: 8px">
            <label style="font-size: 12px; color: var(--muted)">
              防误触输入：请输入 <code>EXPORT AUDIT LOGS</code>
            </label>
            <el-input
              v-model="confirmText"
              size="small"
              placeholder="精确输入：EXPORT AUDIT LOGS"
            />
          </div>
        </div>
      </div>
      <div style="display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; gap: 10px">
        <span class="caption">
          申请将记录异步运维作业流水，由特权管理员审批后方可生成 CSV 下载；文件对公式字符自动添加单引号防表格注入。
        </span>
        <div style="display: flex; gap: 8px">
          <button
            type="button"
            class="btn btn--ghost btn--sm"
            @click="showExportBox = false"
          >
            取消
          </button>
          <button
            type="button"
            class="btn btn--danger-ghost btn--sm"
            :disabled="exporting || exportReason.trim().length < 20 || confirmText.trim() !== 'EXPORT AUDIT LOGS'"
            @click="submitExport"
          >
            {{ exporting ? '提交中...' : '确认导出' }}
          </button>
        </div>
      </div>
    </div>

    <!-- 最近一次导出任务状态提示 -->
    <div v-if="lastExportJob" class="notice notice--info mb-16" style="display: flex; justify-content: space-between; align-items: center">
      <div>
        <strong>已受理导出任务：</strong>
        <code>{{ lastExportJob.jobNo }}</code> · 状态：
        <span class="tag tag--blue">{{ lastExportJob.status }}</span>
      </div>
      <button
        type="button"
        class="btn btn--ghost btn--sm"
        @click="lastExportJob = null"
      >
        知道了
      </button>
    </div>

    <!-- 外部深层联动聚焦提示 -->
    <div
      v-if="isFocused"
      class="notice notice--info mb-16"
      style="display: flex; justify-content: space-between; align-items: center"
    >
      <span>
        📌 <strong>当前聚焦查询：</strong>
        <code v-if="keyword">{{ keyword }}</code>
        <span v-if="selectedAction"> · 动作类型：<code>{{ formatAuditAction(selectedAction) }}</code></span>
      </span>
      <button
        type="button"
        class="btn btn--ghost btn--sm"
        @click="handleClearFocus"
      >
        清除聚焦 / 查看全部
      </button>
    </div>

    <!-- 筛选面板 (对齐原型 card panel 筛选) -->
    <div
      class="card panel mb-16 filter-bar"
      style="display: flex; gap: 12px; flex-wrap: wrap; align-items: center"
    >
      <el-input
        v-model="keyword"
        placeholder="操作人 / 资源 / traceId"
        clearable
        style="width: 240px"
        @keyup.enter="handleSearch"
      />
      <el-select
        v-model="selectedAction"
        style="width: 200px"
        clearable
        @change="handleSearch"
      >
        <el-option
          v-for="opt in AUDIT_ACTION_OPTIONS"
          :key="opt.value"
          :label="opt.label"
          :value="opt.value"
        />
      </el-select>
      <el-select
        v-model="selectedResult"
        placeholder="全部结果"
        clearable
        style="width: 130px"
        @change="handleSearch"
      >
        <el-option label="全部结果" value="" />
        <el-option label="成功 (SUCCESS)" value="SUCCESS" />
        <el-option label="失败 (FAILURE)" value="FAILURE" />
      </el-select>
      <el-date-picker
        v-model="dateRange"
        type="daterange"
        value-format="YYYY-MM-DD"
        range-separator="至"
        start-placeholder="开始日期"
        end-placeholder="结束日期"
        style="width: 250px"
        @change="handleSearch"
      />
      <button
        type="button"
        class="btn btn--ghost btn--sm"
        :disabled="loading"
        @click="handleSearch"
      >
        查询
      </button>
      <button
        type="button"
        class="btn btn--ghost btn--sm"
        @click="handleReset"
      >
        重置
      </button>
    </div>

    <!-- 审计日志数据表 (对齐原型 table.data) -->
    <div class="card table-card">
      <el-table
        v-loading="loading"
        :data="auditLogs"
        stripe
        empty-text="暂无匹配的审计记录"
      >
        <el-table-column label="时间" width="130">
          <template #default="{ row }">
            {{ formatAuditTime(asAudit(row).createdAt) }}
          </template>
        </el-table-column>
        <el-table-column label="操作人" width="150">
          <template #default="{ row }">
            <strong>{{ formatAuditActor(asAudit(row)) }}</strong>
            <p v-if="asAudit(row).actorUserId" class="caption">UID #{{ asAudit(row).actorUserId }}</p>
          </template>
        </el-table-column>
        <el-table-column label="操作" min-width="150">
          <template #default="{ row }">
            <strong>{{ formatAuditAction(asAudit(row).actionCode) }}</strong>
            <p class="caption">{{ asAudit(row).actionCode }}</p>
          </template>
        </el-table-column>
        <el-table-column label="资源" min-width="180">
          <template #default="{ row }">
            <code>{{ formatAuditTarget(asAudit(row).targetType, asAudit(row).targetId) }}</code>
          </template>
        </el-table-column>
        <el-table-column label="结果" width="110" align="center">
          <template #default="{ row }">
            <span
              class="tag"
              :class="asAudit(row).resultCode === 'SUCCESS' ? 'tag--green' : 'tag--red'"
            >
              {{ asAudit(row).resultCode === 'SUCCESS' ? '成功' : '失败' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="traceId" min-width="140">
          <template #default="{ row }">
            <span
              class="caption trace-link"
              :title="'点击复制完整 TraceID：' + asAudit(row).traceId"
              @click="copyTrace(asAudit(row).traceId)"
            >
              {{ shortTraceId(asAudit(row).traceId) }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="100" fixed="right" align="center">
          <template #default="{ row }">
            <button
              type="button"
              class="btn--text btn btn--sm"
              @click="viewDetail(asAudit(row))"
            >
              快照
            </button>
          </template>
        </el-table-column>
      </el-table>

      <!-- 游标分页加载更多 -->
      <div v-if="hasMore" style="display: flex; justify-content: center; padding: 14px">
        <button
          type="button"
          class="btn btn--ghost btn--sm"
          :disabled="loading"
          @click="loadAuditLogs(true)"
        >
          {{ loading ? '加载中...' : '加载更多审计记录' }}
        </button>
      </div>
    </div>

    <!-- 原型底部提示 (对齐原型 notice notice--info) -->
    <div class="notice notice--info" style="margin-top: 14px">
      审计日志为只读追加结构，任何人（含管理员）不可修改或删除；保留期 3 年。
      所有操作变更均通过后端递归脱敏（密码、Token、手机号、地址及 Cookie 遮蔽），导出文件对公式字符自动添加单引号防表格注入。
    </div>

    <!-- 变更快照查看弹窗 -->
    <el-dialog data-functional-overlay="AuditSkeleton"
      v-model="detailVisible"
      title="审计变更快照详情"
      width="720px"
      destroy-on-close
    >
      <div v-if="activeEntry" class="snapshot-content">
        <div style="display: flex; justify-content: space-between; margin-bottom: 12px; flex-wrap: wrap">
          <span>
            <strong>记录 #{{ activeEntry.id }}</strong> · 操作：
            <span class="tag tag--blue">{{ formatAuditAction(activeEntry.actionCode) }}</span>
          </span>
          <span class="caption">
            Trace: <code style="cursor: pointer" @click="copyTrace(activeEntry.traceId)">{{ activeEntry.traceId }}</code>
          </span>
        </div>
        <div class="grid-2" style="grid-template-columns: 1fr 1fr; gap: 14px">
          <div>
            <strong style="font-size: 13px">变更前（Before）：</strong>
            <pre class="json-box">{{ formatJson(activeEntry.before) }}</pre>
          </div>
          <div>
            <strong style="font-size: 13px">变更后（After）：</strong>
            <pre class="json-box">{{ formatJson(activeEntry.after) }}</pre>
          </div>
        </div>
      </div>
      <template #footer>
        <div style="display: flex; justify-content: flex-end">
          <button
            type="button"
            class="btn btn--primary btn--sm"
            @click="detailVisible = false"
          >
            关闭
          </button>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.audit-page {
  padding: 8px 4px 24px;
}
.mb-16 {
  margin-bottom: 16px;
}
.export-box {
  border-color: #fecaca;
  background: var(--surface);
  padding: 16px;
}
.field label {
  display: block;
  margin-bottom: 6px;
  font-size: 13px;
  font-weight: 500;
}
.trace-link {
  font-family: monospace;
  cursor: pointer;
  text-decoration: underline dotted;
  transition: color 0.15s;
}
.trace-link:hover {
  color: var(--primary);
}
.json-box {
  margin-top: 6px;
  padding: 10px;
  background: var(--bg);
  border: 1px solid var(--line);
  border-radius: 6px;
  font-size: 12px;
  max-height: 320px;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-all;
}
</style>
