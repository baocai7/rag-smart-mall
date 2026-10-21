<script setup lang="ts">
/**
 * B25 平台审计 —— 对照原型 audit.html。
 * 真实接入 /admin/platform/audit-logs 与 /admin/platform/audit-logs/export-requests。
 */
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  adminAuditApi,
  type AuditEntryItem,
} from '@/api/admin-audit'

const loading = ref(false)
const exporting = ref(false)
const showExportBox = ref(false)
const exportReason = ref('')
const confirmText = ref('')

const filterForm = ref({
  actorUserId: '',
  actionCode: '',
  targetType: '',
  resultCode: '',
  traceId: '',
  from: '',
  to: '',
})

const auditLogs = ref<AuditEntryItem[]>([])
const hasMore = ref(false)
const nextCursor = ref<string | null>(null)
const errorAlert = ref<string | null>(null)

// 详情查看弹窗
const detailVisible = ref(false)
const activeEntry = ref<AuditEntryItem | null>(null)
const asAudit = (row: unknown) => row as AuditEntryItem

async function loadAuditLogs(isLoadMore = false) {
  loading.value = true
  errorAlert.value = null
  try {
    const res = await adminAuditApi.list({
      actorUserId: filterForm.value.actorUserId.trim() || undefined,
      actionCode: filterForm.value.actionCode.trim() || undefined,
      targetType: filterForm.value.targetType.trim() || undefined,
      resultCode: filterForm.value.resultCode || undefined,
      traceId: filterForm.value.traceId.trim() || undefined,
      from: filterForm.value.from || undefined,
      to: filterForm.value.to || undefined,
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
  loadAuditLogs(false)
}

function handleReset() {
  filterForm.value = {
    actorUserId: '',
    actionCode: '',
    targetType: '',
    resultCode: '',
    traceId: '',
    from: '',
    to: '',
  }
  nextCursor.value = null
  loadAuditLogs(false)
}

async function submitExport() {
  const reason = exportReason.value.trim()
  if (reason.length < 20 || reason.length > 500) {
    ElMessage.error('导出理由需在 20 到 500 字之间')
    return
  }
  if (confirmText.value.trim() !== 'EXPORT AUDIT LOGS') {
    ElMessage.error('确认文本必须精确输入：EXPORT AUDIT LOGS')
    return
  }

  try {
    await ElMessageBox.confirm('导出申请将提交异步运维作业审核流，是否立即提交？', '提交导出申请', {
      confirmButtonText: '确定提交',
      cancelButtonText: '取消',
      type: 'warning',
    })
    exporting.value = true
    const result = await adminAuditApi.requestExport(
      {
        reason,
        confirmationText: 'EXPORT AUDIT LOGS',
      },
      {
        actorUserId: filterForm.value.actorUserId.trim() || undefined,
        actionCode: filterForm.value.actionCode.trim() || undefined,
        targetType: filterForm.value.targetType.trim() || undefined,
        resultCode: filterForm.value.resultCode || undefined,
        traceId: filterForm.value.traceId.trim() || undefined,
        from: filterForm.value.from || undefined,
        to: filterForm.value.to || undefined,
      },
    )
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

function formatJson(str: string | null): string {
  if (!str) return '（空）'
  try {
    return JSON.stringify(JSON.parse(str), null, 2)
  } catch {
    return str
  }
}

onMounted(() => {
  loadAuditLogs(false)
})
</script>

<template>
  <div class="gov-page">
    <header class="page-head">
      <div>
        <p class="micro">平台治理 · B25</p>
        <h1>审计日志</h1>
        <p class="caption">
          全量管理端操作留痕，支持 traceId 全链路追溯与敏感字段递归脱敏；按 keyset 游标高效检索。
        </p>
      </div>
      <div class="head-actions">
        <el-button
          type="danger"
          plain
          size="small"
          @click="showExportBox = !showExportBox"
        >
          {{ showExportBox ? '收起导出' : '导出申请（需确认）' }}
        </el-button>
        <el-button size="small" :loading="loading" @click="handleSearch">刷新</el-button>
      </div>
    </header>

    <el-alert
      v-if="errorAlert"
      type="error"
      :closable="false"
      show-icon
      class="mb-16"
      title="审计日志查询提示"
      :description="errorAlert"
    />

    <!-- 高风险导出申请弹层/区域 -->
    <el-card v-if="showExportBox" shadow="never" class="export-card mb-16">
      <template #header>
        <div class="card-head text-danger">
          <strong>高风险操作：申请导出审计日志</strong>
        </div>
      </template>
      <div class="grid-2">
        <div class="field-item">
          <label>导出理由 <span class="required">*（20-500 字）</span></label>
          <el-input
            v-model="exportReason"
            type="textarea"
            :rows="3"
            maxlength="500"
            show-word-limit
            placeholder="请详细说明导出理由，例如：毕业设计验收材料审查与合规归档"
          />
        </div>
        <div class="field-item">
          <label>防误触确认文本 <span class="required">*（请输入 EXPORT AUDIT LOGS）</span></label>
          <el-input
            v-model="confirmText"
            placeholder="精确输入：EXPORT AUDIT LOGS"
          />
          <p class="hint">申请将记录操作审计与运维作业流水，由具 audit:export 权限的管理员审批后方可生成 CSV 下载。</p>
        </div>
      </div>
      <div class="mt-12 flex-end">
        <el-button size="small" @click="showExportBox = false">取消</el-button>
        <el-button
          type="danger"
          size="small"
          :loading="exporting"
          :disabled="exportReason.trim().length < 20 || confirmText.trim() !== 'EXPORT AUDIT LOGS'"
          @click="submitExport"
        >
          提交导出申请
        </el-button>
      </div>
    </el-card>

    <!-- 筛选面板 -->
    <el-card shadow="never" class="filter-card mb-16">
      <div class="filter-row">
        <el-input
          v-model="filterForm.actorUserId"
          placeholder="操作者 UserID"
          clearable
          style="width: 140px"
        />
        <el-input
          v-model="filterForm.actionCode"
          placeholder="操作动作 (如 UPDATE)"
          clearable
          style="width: 160px"
        />
        <el-input
          v-model="filterForm.targetType"
          placeholder="目标类型 (如 PRODUCT)"
          clearable
          style="width: 150px"
        />
        <el-select
          v-model="filterForm.resultCode"
          placeholder="全部结果"
          clearable
          style="width: 120px"
        >
          <el-option label="SUCCESS" value="SUCCESS" />
          <el-option label="FAILURE" value="FAILURE" />
        </el-select>
        <el-input
          v-model="filterForm.traceId"
          placeholder="Trace ID"
          clearable
          style="width: 180px"
        />
        <el-button type="primary" size="small" :loading="loading" @click="handleSearch">
          查询
        </el-button>
        <el-button size="small" @click="handleReset">重置</el-button>
      </div>
    </el-card>

    <el-card shadow="never">
      <el-table
        v-loading="loading"
        :data="auditLogs"
        empty-text="暂无匹配的审计记录"
        stripe
      >
        <el-table-column label="ID" prop="id" width="80" />
        <el-table-column label="操作人" width="130">
          <template #default="{ row }">
            <div>
              <span>{{ row.actorUserId ? `UID #${row.actorUserId}` : '系统' }}</span>
              <el-tag v-if="row.actorRoleCode" size="small" type="info" class="role-tag">
                {{ row.actorRoleCode }}
              </el-tag>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="动作" prop="actionCode" width="150" />
        <el-table-column label="目标对象" min-width="160">
          <template #default="{ row }">
            <span>{{ row.targetType }}{{ row.targetId ? ` · #${row.targetId}` : '' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="结果" width="100">
          <template #default="{ row }">
            <el-tag :type="row.resultCode === 'SUCCESS' ? 'success' : 'danger'" size="small">
              {{ row.resultCode }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="Trace ID" min-width="170">
          <template #default="{ row }">
            <code>{{ row.traceId }}</code>
          </template>
        </el-table-column>
        <el-table-column label="时间" width="170">
          <template #default="{ row }">
            {{ new Date(row.createdAt).toLocaleString() }}
          </template>
        </el-table-column>
        <el-table-column label="变更快照" width="100" fixed="right">
          <template #default="{ row }">
            <el-button type="primary" link size="small" @click="viewDetail(asAudit(row))">
              查看
            </el-button>
          </template>
        </el-table-column>
      </el-table>

      <div v-if="hasMore" class="load-more-row mt-16">
        <el-button :loading="loading" size="small" @click="loadAuditLogs(true)">
          加载更多审计记录（游标分页）
        </el-button>
      </div>
    </el-card>

    <div class="retention-notice mt-16">
      <el-alert
        type="info"
        :closable="false"
        show-icon
        title="日志保留与安全脱敏规则"
        description="所有操作变更均通过后端递归脱敏（密码、Token、手机号、地址及 Cookie 遮蔽），CSV 导出对公式字符添加单引号防表格注入；单次导出上限 10 万行。"
      />
    </div>

    <!-- 变更快照弹窗 -->
    <el-dialog
      v-model="detailVisible"
      title="审计变更快照详情"
      width="700px"
      destroy-on-close
    >
      <div v-if="activeEntry" class="snapshot-content">
        <p class="caption mb-16">
          记录 #{{ activeEntry.id }} · 动作：{{ activeEntry.actionCode }} · Trace: <code>{{ activeEntry.traceId }}</code>
        </p>
        <div class="grid-2">
          <div>
            <strong>变更前（Before）：</strong>
            <pre class="json-box">{{ formatJson(activeEntry.before) }}</pre>
          </div>
          <div>
            <strong>变更后（After）：</strong>
            <pre class="json-box">{{ formatJson(activeEntry.after) }}</pre>
          </div>
        </div>
      </div>
      <template #footer>
        <el-button @click="detailVisible = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.gov-page {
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
.mb-16 {
  margin-bottom: 16px;
}
.mt-12 {
  margin-top: 12px;
}
.mt-16 {
  margin-top: 16px;
}
.text-danger {
  color: var(--el-color-danger);
}
.flex-end {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}
.export-card {
  border-left: 4px solid var(--el-color-danger);
}
.grid-2 {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
}
.field-item label {
  display: block;
  margin-bottom: 6px;
  font-size: 13px;
  font-weight: 500;
}
.required {
  color: var(--el-color-danger);
}
.hint {
  margin: 6px 0 0;
  font-size: 12px;
  color: #909399;
}
.filter-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}
.role-tag {
  margin-left: 4px;
}
.load-more-row {
  display: flex;
  justify-content: center;
}
.json-box {
  margin-top: 6px;
  padding: 10px;
  background: var(--el-fill-color-light);
  border-radius: 6px;
  font-size: 12px;
  max-height: 300px;
  overflow: auto;
}
@media (max-width: 900px) {
  .grid-2 {
    grid-template-columns: 1fr;
  }
}
</style>
