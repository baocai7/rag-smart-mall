<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  adminKnowledgeApi,
  KNOWLEDGE_SOURCE_STATUSES,
  type KnowledgeSourceItem,
} from '@/api/admin-knowledge'
import { resolveApiErrorMessage } from '@/api/error-messages'

/**
 * 知识来源 B05（只读列表 · Day36A）。
 * 创建知识源接口尚未开放；可跳转版本页查看/上传文件（Day36B/37）。
 */

const PAGE_SIZE = 20
const router = useRouter()

const loading = ref(false)
const items = ref<KnowledgeSourceItem[]>([])
const total = ref(0)
const page = ref(1)
const status = ref('')
const productId = ref('')

function asSource(row: unknown): KnowledgeSourceItem {
  return row as KnowledgeSourceItem
}

function formatTime(value: string | null | undefined) {
  if (!value) return '—'
  try {
    return new Date(value).toLocaleString('zh-CN', { hour12: false })
  } catch {
    return value
  }
}

async function load() {
  loading.value = true
  try {
    const data = await adminKnowledgeApi.listSources({
      productId: productId.value.trim() || undefined,
      status: status.value || undefined,
      page: page.value,
      size: PAGE_SIZE,
    })
    items.value = data.items || []
    total.value = data.total || 0
  } catch (error) {
    items.value = []
    total.value = 0
    ElMessage.error(resolveApiErrorMessage(error, '加载知识来源失败'))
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

onMounted(() => {
  void load()
})
</script>

<template>
  <div class="knowledge-sources">
    <header class="page-head">
      <div>
        <p class="micro">知识库 · B05</p>
        <h1>知识来源</h1>
        <p class="caption">
          对接 Day36A：`GET /admin/knowledge/sources`（需 `knowledge:manage`）。创建知识源、发布/回滚尚未开放；上传后可在
          「上传解析任务」查看登记任务（worker / Embedding / ES 未宣称完成）。
        </p>
      </div>
      <div class="page-head__actions">
        <el-input
          v-model="productId"
          clearable
          placeholder="商品 ID（可选）"
          style="width: 180px"
          @keyup.enter="search"
        />
        <el-select v-model="status" clearable placeholder="全部状态" style="width: 140px" @change="search">
          <el-option v-for="item in KNOWLEDGE_SOURCE_STATUSES" :key="item" :label="item" :value="item" />
        </el-select>
        <el-button type="primary" :loading="loading" @click="search">查询</el-button>
        <el-button :loading="loading" @click="load">刷新</el-button>
      </div>
    </header>

    <el-alert
      type="info"
      :closable="false"
      show-icon
      class="mb-16"
      title="列表只读。演示数据来自 DB seed；新建知识源待后端开放后再接表单。"
    />

    <el-table v-loading="loading" :data="items" stripe empty-text="没有知识来源">
      <el-table-column label="标题 / 编码" min-width="220">
        <template #default="{ row }">
          <strong>{{ asSource(row).title }}</strong>
          <div class="sub">{{ asSource(row).sourceCode }} · {{ asSource(row).sourceType }}</div>
        </template>
      </el-table-column>
      <el-table-column label="商品 ID" width="120">
        <template #default="{ row }">{{ asSource(row).productId || '—' }}</template>
      </el-table-column>
      <el-table-column label="状态" width="110">
        <template #default="{ row }">
          <el-tag :type="asSource(row).status === 'ENABLED' ? 'success' : 'info'" size="small">
            {{ asSource(row).status }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="版本数" width="90" align="right">
        <template #default="{ row }">{{ asSource(row).versionCount }}</template>
      </el-table-column>
      <el-table-column label="ACTIVE" width="90" align="right">
        <template #default="{ row }">
          {{ asSource(row).activeVersionNo != null ? `v${asSource(row).activeVersionNo}` : '—' }}
        </template>
      </el-table-column>
      <el-table-column label="更新时间" min-width="160">
        <template #default="{ row }">{{ formatTime(asSource(row).updatedAt) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="120" fixed="right">
        <template #default="{ row }">
          <el-button type="primary" size="small" @click="openVersions(asSource(row))">版本</el-button>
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
  </div>
</template>

<style scoped>
.knowledge-sources {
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
  gap: 10px;
  align-items: center;
  justify-content: flex-end;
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
.sub {
  color: #909399;
  font-size: 12px;
  margin-top: 2px;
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
</style>
