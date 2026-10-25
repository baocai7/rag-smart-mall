<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'
import {
  adminKnowledgeApi,
  canEditKnowledgeSourceMeta,
  KNOWLEDGE_SOURCE_STATUSES,
  KNOWLEDGE_SOURCE_TYPES,
  type KnowledgeSourceItem,
} from '@/api/admin-knowledge'
import { resolveApiErrorMessage } from '@/api/error-messages'

/**
 * 知识来源 B06（Day36A–F）。
 * 列表 + 创建 + 无版本时改元数据/改绑商品 + 启停；发布/回滚仍未开放。
 */

const PAGE_SIZE = 20
const router = useRouter()
const route = useRoute()

const loading = ref(false)
const submitting = ref(false)
const items = ref<KnowledgeSourceItem[]>([])
const total = ref(0)
const page = ref(1)
const status = ref('')
const productId = ref('')

const dialogVisible = ref(false)
const isEdit = ref(false)
const editing = ref<KnowledgeSourceItem | null>(null)

const bindVisible = ref(false)
const bindTarget = ref<KnowledgeSourceItem | null>(null)
const bindProductId = ref('')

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
      size: PAGE_SIZE,
    })
    items.value = data.items || []
    total.value = data.total || 0
  } catch (error) {
    items.value = []
    total.value = 0
    notifyError(error, '加载知识来源失败')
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
  const label = next === 'ENABLED' ? '启用' : '停用'
  try {
    await ElMessageBox.confirm(`确定${label}「${row.title}」吗？`, `${label}确认`, {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning',
    })
  } catch {
    return
  }
  try {
    await adminKnowledgeApi.updateSourceStatus(row.id, {
      status: next,
      version: row.version,
    })
    ElMessage.success(`已${label}`)
    await load()
  } catch (error) {
    notifyError(error, '状态更新失败')
  }
}

onMounted(() => {
  if (typeof route.query.productId === 'string' && route.query.productId.trim()) {
    productId.value = route.query.productId.trim()
  }
  void load()
})
</script>

<template>
  <div class="knowledge-sources">
    <header class="page-head">
      <div>
        <p class="micro">知识库 · B06</p>
        <h1>知识来源</h1>
        <p class="caption">
          Day36A–F：列表 / 创建 / 详情字段 / 无版本时改元数据与商品绑定 / 启停（需 `knowledge:manage`）。
          版本发布与回滚仍未开放；上传后在「上传解析任务」查看登记状态。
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
        <el-button @click="router.push('/index-sync')">重建索引</el-button>
        <el-button type="success" @click="openCreate">新建来源</el-button>
      </div>
    </header>

    <el-alert
      type="info"
      :closable="false"
      show-icon
      class="mb-16"
      title="已有知识版本的来源不可改元数据或改绑商品（服务端 422）。启停不代替版本发布。"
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
      <el-table-column label="乐观锁" width="80" align="right">
        <template #default="{ row }">{{ asSource(row).version }}</template>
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
      <el-table-column label="操作" width="280" fixed="right">
        <template #default="{ row }">
          <el-button
            type="primary"
            link
            size="small"
            :disabled="!canEditKnowledgeSourceMeta(asSource(row))"
            @click="openEdit(asSource(row))"
          >
            编辑
          </el-button>
          <el-button
            type="primary"
            link
            size="small"
            :disabled="!canEditKnowledgeSourceMeta(asSource(row))"
            @click="openBind(asSource(row))"
          >
            绑商品
          </el-button>
          <el-button type="primary" link size="small" @click="handleToggleStatus(asSource(row))">
            {{ asSource(row).status === 'ENABLED' ? '停用' : '启用' }}
          </el-button>
          <el-button
            type="primary"
            link
            size="small"
            @click="openSourcePreview(asSource(row))"
          >
            预览
          </el-button>
          <el-button type="primary" link size="small" @click="openVersions(asSource(row))">版本</el-button>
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

    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="560px" destroy-on-close>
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
            <el-option v-for="item in KNOWLEDGE_SOURCE_TYPES" :key="item" :label="item" :value="item" />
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

    <el-dialog v-model="bindVisible" title="绑定商品" width="420px" destroy-on-close>
      <p class="caption mb-16">
        来源「{{ bindTarget?.title }}」· 乐观锁 v{{ bindTarget?.version }}。留空表示解绑。
      </p>
      <el-input v-model="bindProductId" clearable placeholder="商品 ID（十进制）" />
      <template #footer>
        <el-button @click="bindVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="handleBind">确认</el-button>
      </template>
    </el-dialog>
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
