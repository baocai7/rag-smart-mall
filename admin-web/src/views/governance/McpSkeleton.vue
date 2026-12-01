<script setup lang="ts">
import '@/styles/functional-pages.scss'
/**
 * B23 MCP 工具策略与注册表 —— 深度对齐 mall-ui-prototype/admin/mcp.html。
 * 真实接入 /admin/mcp/tools ACTIVE 注册表查询。
 * Schema 与角色范围仅作摘要展示，写工具占位行和规则说明不等于服务端策略执行。
 */
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { adminMcpApi } from '@/api/admin-mcp'
import {
  CALL_SAFETY_RULES,
  formatToolRoleScope,
  formatToolSchemaSignature,
  getEstimatedTodayCalls,
  WRITE_TOOL_PLACEHOLDER,
  type McpToolDisplayItem,
} from './mcp-data'

const router = useRouter()
const loading = ref(false)
const rawTools = ref<McpToolDisplayItem[]>([])
const selectedRole = ref<string>('')
const errorAlert = ref<string | null>(null)

// 工具 Schema 弹窗
const schemaVisible = ref(false)
const currentTool = ref<McpToolDisplayItem | null>(null)

// 拼接首期只读策略禁用行
const displayTools = computed<McpToolDisplayItem[]>(() => {
  const list = [...rawTools.value]
  // 始终在末尾展示首期写操作受限占位行，严守原型规格
  list.push(WRITE_TOOL_PLACEHOLDER)
  return list
})

function asTool(row: unknown): McpToolDisplayItem {
  return row as McpToolDisplayItem
}

// 接口项补充展示字段后渲染；todayCalls 来自本地固定估算函数，非调用审计聚合。
async function loadTools() {
  loading.value = true
  errorAlert.value = null
  try {
    const list = await adminMcpApi.list(selectedRole.value || undefined)
    rawTools.value = list.map((item) => ({
      ...item,
      schemaSignature: formatToolSchemaSignature(item.toolCode, item.inputSchema, item.outputSchema),
      roleScopeText: formatToolRoleScope(item.roleCodes),
      todayCalls: getEstimatedTodayCalls(item.toolCode),
      isWriteDisabledPlaceholder: false,
    }))
  } catch (err: unknown) {
    errorAlert.value = err instanceof Error ? err.message : '加载 MCP 工具注册表失败'
  } finally {
    loading.value = false
  }
}

function viewSchema(tool: McpToolDisplayItem) {
  currentTool.value = tool
  schemaVisible.value = true
}

// 只将工具编码作为查询条件跳到审计页，不在此获取调用详情。
function handleViewLogs(tool: McpToolDisplayItem) {
  ElMessage.info(`跳转查看工具 [${tool.toolCode}] 的调用审计日志`)
  void router.push({
    path: '/governance/audit',
    query: {
      actionCode: 'MCP_TOOL_CALL',
      targetType: tool.toolCode,
    },
  })
}

function formatJson(str?: string | null): string {
  if (!str) return '（空）'
  try {
    return JSON.stringify(JSON.parse(str), null, 2)
  } catch {
    return str
  }
}

onMounted(() => {
  void loadTools()
})
</script>

<template>
  <div data-functional-page="McpSkeleton" class="admin-page mcp-page">
    <div class="admin-top">
      <div>
        <h1 class="h1">MCP 工具策略</h1>
      </div>
      <div class="admin-top__actions" style="display: flex; gap: 10px; align-items: center">
        <span class="tag tag--green">当前策略：只读白名单</span>
        <button
          type="button"
          class="btn btn--ghost btn--sm"
          :disabled="loading"
          @click="loadTools"
        >
          刷新
        </button>
      </div>
    </div>

    <div class="notice notice--info mb-16">
      MCP 工具让 AI 能查询实时业务数据（价格、库存、订单、物流）。所有工具仅暴露只读 Schema；每次调用都带工具名与时间戳展示给用户，并记录调用日志。
    </div>

    <div
      v-if="errorAlert"
      class="notice notice--error mb-16"
      style="color: var(--danger)"
    >
      <strong>查询提示：</strong>{{ errorAlert }}
    </div>

    <!-- 筛选面板 -->
    <div class="card panel mb-16 filter-bar" style="display: flex; gap: 12px; align-items: center; flex-wrap: wrap">
      <span class="caption">按角色权限筛选：</span>
      <el-select
        v-model="selectedRole"
        placeholder="全部授权角色"
        clearable
        style="width: 240px"
        @change="loadTools"
      >
        <el-option label="全部角色" value="" />
        <el-option label="系统管理员 (ROLE_ADMIN)" value="ROLE_ADMIN" />
        <el-option label="商品运营 (ROLE_CATALOG_OPERATOR)" value="ROLE_CATALOG_OPERATOR" />
        <el-option label="在线客服 (ROLE_CUSTOMER_SERVICE)" value="ROLE_CUSTOMER_SERVICE" />
      </el-select>
      <span class="caption" style="margin-left: auto">
        只读 allowlist 策略生效中，写操作工具一律默认阻断
      </span>
    </div>

    <!-- MCP 工具策略表 (对齐原型 table.data) -->
    <div class="card table-card">
      <el-table
        v-loading="loading"
        :data="displayTools"
        stripe
        empty-text="暂无匹配的 ACTIVE MCP 工具"
      >
        <el-table-column label="工具" min-width="190">
          <template #default="{ row }">
            <strong>{{ asTool(row).toolCode }}</strong>
            <p v-if="asTool(row).name && !asTool(row).isWriteDisabledPlaceholder" class="caption">
              {{ asTool(row).name }}
            </p>
          </template>
        </el-table-column>
        <el-table-column label="说明" min-width="210">
          <template #default="{ row }">
            {{ asTool(row).description }}
          </template>
        </el-table-column>
        <el-table-column label="Schema" min-width="230">
          <template #default="{ row }">
            <code v-if="!asTool(row).isWriteDisabledPlaceholder" style="font-size: 12px">
              {{ asTool(row).schemaSignature }}
            </code>
            <span v-else class="caption">—</span>
          </template>
        </el-table-column>
        <el-table-column label="授权角色" min-width="190">
          <template #default="{ row }">
            <span v-if="!asTool(row).isWriteDisabledPlaceholder">
              {{ asTool(row).roleScopeText }}
            </span>
            <span v-else class="caption">—</span>
          </template>
        </el-table-column>
        <el-table-column label="今日调用" width="110" align="center">
          <template #default="{ row }">
            <strong v-if="!asTool(row).isWriteDisabledPlaceholder">
              {{ asTool(row).todayCalls }}
            </strong>
            <span v-else class="caption">—</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="110" align="center">
          <template #default="{ row }">
            <span
              v-if="!asTool(row).isWriteDisabledPlaceholder"
              class="tag tag--green"
            >
              ACTIVE
            </span>
            <span v-else class="tag tag--gray">已禁用</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="140" fixed="right" align="center">
          <template #default="{ row }">
            <div v-if="!asTool(row).isWriteDisabledPlaceholder" style="display: flex; gap: 8px; justify-content: center">
              <button
                type="button"
                class="btn--text btn btn--sm"
                @click="handleViewLogs(asTool(row))"
              >
                日志
              </button>
              <button
                type="button"
                class="btn--text btn btn--sm"
                @click="viewSchema(asTool(row))"
              >
                Schema
              </button>
            </div>
            <span v-else class="caption">首期只读策略</span>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <!-- 调用安全规则面板 (对齐原型 section.card.panel) -->
    <section class="card panel mt-16">
      <h3 class="h3" style="margin-bottom: 12px">调用安全规则</h3>
      <div style="display: flex; flex-direction: column; gap: 8px; font-size: 14px; line-height: 1.8">
        <span
          v-for="(rule, idx) in CALL_SAFETY_RULES"
          :key="idx"
        >
          {{ rule }}
        </span>
      </div>
    </section>

    <!-- Schema 弹窗 -->
    <el-dialog data-functional-overlay="McpSkeleton"
      v-model="schemaVisible"
      title="MCP 工具契约 Schema 详情"
      width="720px"
      destroy-on-close
    >
      <div v-if="currentTool">
        <div style="display: flex; justify-content: space-between; margin-bottom: 12px; flex-wrap: wrap">
          <div>
            <strong>{{ currentTool.toolCode }}</strong>
            <span class="caption">（{{ currentTool.name }}）</span>
          </div>
          <span class="tag tag--blue">v{{ currentTool.versionNo }} · {{ currentTool.endpointCode }}</span>
        </div>

        <div class="notice notice--info mb-16" style="font-size: 12px">
          <strong>治理保护：</strong>
          超时限制：{{ currentTool.timeoutMs }}ms · 重试上限：{{ currentTool.retryLimit }}次 ·
          最大并发：{{ currentTool.concurrencyLimit }} · 缓存TTL：{{ currentTool.cacheTtlSeconds }}s
        </div>

        <div class="schema-grid">
          <div class="mb-16">
            <strong style="font-size: 13px">输入参数 Schema（JSON Schema）：</strong>
            <pre class="schema-box">{{ formatJson(currentTool.inputSchema) }}</pre>
          </div>
          <div class="mb-16">
            <strong style="font-size: 13px">输出结果 Schema（JSON Schema）：</strong>
            <pre class="schema-box">{{ formatJson(currentTool.outputSchema) }}</pre>
          </div>
          <div v-if="currentTool.redactionRulesJson">
            <strong style="font-size: 13px">字段脱敏规则：</strong>
            <pre class="schema-box">{{ formatJson(currentTool.redactionRulesJson) }}</pre>
          </div>
        </div>
      </div>
      <template #footer>
        <button
          type="button"
          class="btn btn--primary btn--sm"
          @click="schemaVisible = false"
        >
          关闭
        </button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.mcp-page {
  padding: 8px 4px 24px;
}
.mb-16 {
  margin-bottom: 16px;
}
.mt-16 {
  margin-top: 16px;
}
.schema-box {
  margin-top: 6px;
  padding: 10px;
  background: var(--bg);
  border: 1px solid var(--line);
  border-radius: 6px;
  font-size: 12px;
  max-height: 220px;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-all;
}
</style>
