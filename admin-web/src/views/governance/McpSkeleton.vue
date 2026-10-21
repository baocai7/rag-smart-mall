<script setup lang="ts">
/**
 * B23 MCP 工具策略与注册表 —— 对照原型 mcp.html。
 * 真实接入 /admin/mcp/tools ACTIVE 注册表查询。
 */
import { onMounted, ref } from 'vue'
import { adminMcpApi, type McpToolItem } from '@/api/admin-mcp'

const loading = ref(false)
const tools = ref<McpToolItem[]>([])
const selectedRole = ref<string>('')
const errorAlert = ref<string | null>(null)

// 工具 Schema 弹窗
const schemaVisible = ref(false)
const currentTool = ref<McpToolItem | null>(null)
const asTool = (row: unknown) => row as McpToolItem

async function loadTools() {
  loading.value = true
  errorAlert.value = null
  try {
    const list = await adminMcpApi.list(selectedRole.value || undefined)
    tools.value = list
  } catch (err: unknown) {
    errorAlert.value = err instanceof Error ? err.message : '加载 MCP 工具注册表失败'
  } finally {
    loading.value = false
  }
}

function viewSchema(tool: McpToolItem) {
  currentTool.value = tool
  schemaVisible.value = true
}

function formatJson(str: string): string {
  if (!str) return '（空）'
  try {
    return JSON.stringify(JSON.parse(str), null, 2)
  } catch {
    return str
  }
}

onMounted(() => {
  loadTools()
})
</script>

<template>
  <div class="gov-page">
    <header class="page-head">
      <div>
        <p class="micro">平台治理 · B23</p>
        <h1>MCP 工具策略</h1>
        <p class="caption">
          读取数据库中处于 ENABLED 状态及 ACTIVE 版本的 MCP 工具注册表、调用治理参数与角色授权范围。
        </p>
      </div>
      <div class="head-actions">
        <el-tag type="success">ACTIVE 注册表已联通</el-tag>
        <el-button size="small" :loading="loading" @click="loadTools">刷新</el-button>
      </div>
    </header>

    <el-alert
      v-if="errorAlert"
      type="error"
      :closable="false"
      show-icon
      class="mb-16"
      title="MCP 工具查询受限"
      :description="errorAlert"
    />

    <el-card shadow="never" class="filter-card mb-16">
      <div class="filter-row">
        <span>按角色权限筛选：</span>
        <el-select
          v-model="selectedRole"
          placeholder="全部授权角色"
          clearable
          style="width: 220px"
          @change="loadTools"
        >
          <el-option label="全部角色" value="" />
          <el-option label="系统管理员 (ROLE_ADMIN)" value="ROLE_ADMIN" />
          <el-option label="商品运营 (ROLE_CATALOG_OPERATOR)" value="ROLE_CATALOG_OPERATOR" />
          <el-option label="在线客服 (ROLE_CUSTOMER_SERVICE)" value="ROLE_CUSTOMER_SERVICE" />
        </el-select>
        <span class="caption">只读 allowlist 策略生效中，写操作工具一律默认阻断</span>
      </div>
    </el-card>

    <el-card shadow="never">
      <el-table
        v-loading="loading"
        :data="tools"
        empty-text="暂无匹配的 ACTIVE MCP 工具"
        stripe
      >
        <el-table-column label="工具标识" min-width="190">
          <template #default="{ row }">
            <strong>{{ row.toolCode }}</strong>
            <p class="caption">{{ row.name }}</p>
          </template>
        </el-table-column>
        <el-table-column label="说明" min-width="200" prop="description" />
        <el-table-column label="模式" width="90">
          <template #default="{ row }">
            <el-tag :type="row.readonly ? 'info' : 'warning'" size="small">
              {{ row.readonly ? '只读' : '读写' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="版本" width="80" align="center">
          <template #default="{ row }">
            v{{ row.versionNo }}
          </template>
        </el-table-column>
        <el-table-column label="治理策略" min-width="180">
          <template #default="{ row }">
            <div class="caption">
              超时：{{ row.timeoutMs }}ms · 重试：{{ row.retryLimit }}次<br />
              并发：{{ row.concurrencyLimit }} · 缓存：{{ row.cacheTtlSeconds }}s
            </div>
          </template>
        </el-table-column>
        <el-table-column label="授权角色" min-width="160">
          <template #default="{ row }">
            <div v-if="row.roleCodes && row.roleCodes.length > 0">
              <el-tag
                v-for="code in row.roleCodes"
                :key="code"
                size="small"
                class="role-badge"
              >
                {{ code }}
              </el-tag>
            </div>
            <span v-else class="caption">（全部通行）</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="row.status === 'ENABLED' ? 'success' : 'info'" size="small">
              {{ row.status }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="契约 Schema" width="110" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="viewSchema(asTool(row))">
              查看 Schema
            </el-button>
          </template>
        </el-table-column>
      </el-table>
      <p class="hint">当前注册表由后端从 ai_mcp_tool 及 ai_mcp_tool_version 聚合读取，严格校验参数输入输出 Schema。</p>
    </el-card>

    <el-card shadow="never" class="mt-16">
      <template #header><strong>调用安全与合规治理规则</strong></template>
      <ul class="rules">
        <li><strong>身份与越权校验：</strong>订单与个人数据类工具强制绑定会话与登录身份，严禁横向越权。</li>
        <li><strong>时效与溯源：</strong>工具调用返回携带精确查询事实与时间戳，避免大模型把过期快照误判为实时事实。</li>
        <li><strong>熔断与降级：</strong>调用超时上限强制 3000ms；下游故障时无感降级为基础模型通用回答。</li>
      </ul>
    </el-card>

    <!-- Schema 弹窗 -->
    <el-dialog
      v-model="schemaVisible"
      title="MCP 工具契约 Schema 详情"
      width="700px"
      destroy-on-close
    >
      <div v-if="currentTool">
        <p class="caption mb-16">
          工具：<strong>{{ currentTool.toolCode }}</strong>（{{ currentTool.name }}） · Endpoint: <code>{{ currentTool.endpointCode }}</code>
        </p>
        <div class="schema-grid">
          <div>
            <strong>输入参数 Schema（JSON Schema）：</strong>
            <pre class="schema-box">{{ formatJson(currentTool.inputSchema) }}</pre>
          </div>
          <div class="mt-12">
            <strong>输出结果 Schema（JSON Schema）：</strong>
            <pre class="schema-box">{{ formatJson(currentTool.outputSchema) }}</pre>
          </div>
          <div v-if="currentTool.redactionRulesJson" class="mt-12">
            <strong>字段脱敏规则：</strong>
            <pre class="schema-box">{{ formatJson(currentTool.redactionRulesJson) }}</pre>
          </div>
        </div>
      </div>
      <template #footer>
        <el-button @click="schemaVisible = false">关闭</el-button>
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
  gap: 16px;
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
.filter-row {
  display: flex;
  align-items: center;
  gap: 12px;
}
.role-badge {
  margin-right: 4px;
  margin-bottom: 4px;
}
.hint {
  margin: 12px 0 0;
  font-size: 12px;
  color: #909399;
}
.rules {
  margin: 0;
  padding-left: 1.2em;
  font-size: 14px;
  line-height: 1.8;
  color: #606266;
}
.schema-box {
  margin-top: 6px;
  padding: 10px;
  background: var(--el-fill-color-light);
  border-radius: 6px;
  font-size: 12px;
  max-height: 200px;
  overflow: auto;
}
</style>
