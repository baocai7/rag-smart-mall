<script setup lang="ts">
/**
 * B20/B22 模型与 Prompt 配置 —— 对照原型 models.html。
 * 真实接入 /admin/ai/models 与 /admin/ai/prompt-templates 系列接口。
 */
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  adminAiApi,
  type ModelProfileItem,
  type PromptTemplateItem,
  type PromptVersionItem,
} from '@/api/admin-ai'

const loadingModels = ref(false)
const loadingTemplates = ref(false)
const loadingVersions = ref(false)
const errorAlert = ref<string | null>(null)

// 模型档案
const models = ref<ModelProfileItem[]>([])
const capabilityFilter = ref<string>('ALL')

// Prompt 模板与版本
const templates = ref<PromptTemplateItem[]>([])
const activeTemplate = ref<PromptTemplateItem | null>(null)
const versions = ref<PromptVersionItem[]>([])

// 查看完整 Prompt 弹窗
const contentDialogVisible = ref(false)
const viewingVersion = ref<PromptVersionItem | null>(null)

// 新建草稿弹窗
const draftDialogVisible = ref(false)
const draftContent = ref('')
const savingDraft = ref(false)
const activatingVersionId = ref<string | null>(null)

const asVersion = (row: unknown) => row as PromptVersionItem

async function loadModels() {
  loadingModels.value = true
  try {
    const list = await adminAiApi.listModels({
      capability: capabilityFilter.value === 'ALL' ? undefined : capabilityFilter.value,
    })
    models.value = list
  } catch (err: unknown) {
    errorAlert.value = err instanceof Error ? err.message : '加载模型档案失败'
  } finally {
    loadingModels.value = false
  }
}

async function loadTemplates() {
  loadingTemplates.value = true
  try {
    const list = await adminAiApi.listTemplates()
    templates.value = list
    if (list.length > 0 && !activeTemplate.value) {
      selectTemplate(list[0])
    }
  } catch (err: unknown) {
    errorAlert.value = err instanceof Error ? err.message : '加载 Prompt 模板失败'
  } finally {
    loadingTemplates.value = false
  }
}

async function selectTemplate(tmpl: PromptTemplateItem) {
  activeTemplate.value = tmpl
  loadingVersions.value = true
  try {
    const list = await adminAiApi.listVersions(tmpl.templateCode)
    versions.value = list
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '加载版本历史失败')
  } finally {
    loadingVersions.value = false
  }
}

function openViewContent(ver: PromptVersionItem) {
  viewingVersion.value = ver
  contentDialogVisible.value = true
}

function openCreateDraft() {
  if (!activeTemplate.value) return
  const activeVer = versions.value.find((v) => v.status === 'ACTIVE')
  draftContent.value = activeVer?.content || ''
  draftDialogVisible.value = true
}

async function handleSaveDraft() {
  if (!activeTemplate.value) return
  const content = draftContent.value.trim()
  if (!content) {
    ElMessage.error('Prompt 正文不能为空')
    return
  }
  savingDraft.value = true
  try {
    await adminAiApi.createDraft(activeTemplate.value.templateCode, {
      content,
      variablesSchema: {},
    })
    ElMessage.success('草稿版本创建成功')
    draftDialogVisible.value = false
    draftContent.value = ''
    await selectTemplate(activeTemplate.value)
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '创建草稿失败')
  } finally {
    savingDraft.value = false
  }
}

async function handleActivate(ver: PromptVersionItem) {
  try {
    await ElMessageBox.confirm(
      `确定激活版本 v${ver.versionNo} 吗？激活后将记录审计日志，并原子替换线上生效版本。`,
      '激活 Prompt 版本',
      {
        confirmButtonText: '确定激活',
        cancelButtonText: '取消',
        type: 'warning',
      },
    )
    activatingVersionId.value = ver.id
    await adminAiApi.activateVersion(ver.id)
    ElMessage.success(`版本 v${ver.versionNo} 已成功激活为线上版本`)
    if (activeTemplate.value) {
      await loadTemplates()
      await selectTemplate(activeTemplate.value)
    }
  } catch {
    // canceled
  } finally {
    activatingVersionId.value = null
  }
}

onMounted(() => {
  loadModels()
  loadTemplates()
})
</script>

<template>
  <div class="gov-page">
    <header class="page-head">
      <div>
        <p class="micro">平台治理 · B20/B22</p>
        <h1>模型档案与 Prompt 管理</h1>
        <p class="caption">
          统一维护外部大模型凭据与档案、管理 RAG 提示词模板版本，支持草稿创建与线上版本原子激活。
        </p>
      </div>
      <div class="head-actions">
        <el-tag type="success">运行时配置已接通</el-tag>
        <el-button size="small" :loading="loadingModels || loadingTemplates" @click="() => { loadModels(); loadTemplates(); }">
          刷新
        </el-button>
      </div>
    </header>

    <el-alert
      v-if="errorAlert"
      type="error"
      :closable="false"
      show-icon
      class="mb-16"
      title="配置服务提示"
      :description="errorAlert"
    />

    <div class="grid-2">
      <!-- 左栏：模型档案 -->
      <el-card shadow="never" class="model-card">
        <template #header>
          <div class="card-head flex-between">
            <strong>模型档案（/admin/ai/models）</strong>
            <el-radio-group v-model="capabilityFilter" size="small" @change="loadModels">
              <el-radio-button label="ALL">全部</el-radio-button>
              <el-radio-button label="CHAT">对话</el-radio-button>
              <el-radio-button label="EMBEDDING">向量</el-radio-button>
            </el-radio-group>
          </div>
        </template>

        <div v-loading="loadingModels" class="models-list">
          <div
            v-for="m in models"
            :key="m.id"
            class="model-item"
          >
            <div class="model-item__main">
              <div class="model-title-row">
                <strong>{{ m.modelName }}</strong>
                <el-tag
                  :type="m.capability === 'CHAT' ? 'primary' : 'warning'"
                  size="small"
                >
                  {{ m.capability === 'CHAT' ? '对话模型' : '向量模型' }}
                </el-tag>
                <el-tag
                  :type="m.status === 'ACTIVE' ? 'success' : 'info'"
                  size="small"
                >
                  {{ m.status }}
                </el-tag>
              </div>
              <p class="caption">
                供应商：{{ m.provider }} · 标识：<code>{{ m.profileCode }}</code>
              </p>
              <div class="spec-row caption">
                <span v-if="m.contextWindow">上下文窗口：{{ m.contextWindow }} tokens</span>
                <span v-if="m.embeddingDims">向量维度：{{ m.embeddingDims }} dims</span>
                <span>BaseURL 键名：<code>{{ m.baseUrlConfigKey }}</code></span>
              </div>
            </div>
          </div>
          <el-empty v-if="models.length === 0 && !loadingModels" description="暂无符合条件的模型档案" />
        </div>
      </el-card>

      <!-- 右栏：Prompt 模板与版本管理 -->
      <el-card shadow="never" class="prompt-card">
        <template #header>
          <div class="card-head flex-between">
            <strong>Prompt 模板与版本（/admin/ai/prompt-templates）</strong>
            <el-button
              type="primary"
              size="small"
              :disabled="!activeTemplate"
              @click="openCreateDraft"
            >
              ＋ 新建草稿版本
            </el-button>
          </div>
        </template>

        <!-- 模板选择标签 -->
        <div class="template-selector mb-12">
          <el-button
            v-for="t in templates"
            :key="t.templateCode"
            size="small"
            :type="activeTemplate?.templateCode === t.templateCode ? 'primary' : 'default'"
            @click="selectTemplate(t)"
          >
            {{ t.name }}（v{{ t.activeVersionNo || '无' }}）
          </el-button>
        </div>

        <div v-if="activeTemplate" class="active-template-info mb-12">
          <p class="caption">
            场景用途：<strong>{{ activeTemplate.purpose }}</strong> · 模板标识：<code>{{ activeTemplate.templateCode }}</code>
          </p>
        </div>

        <!-- 版本列表 -->
        <el-table
          v-loading="loadingVersions"
          :data="versions"
          size="small"
          stripe
          empty-text="暂无版本记录"
          max-height="380"
        >
          <el-table-column label="版本" width="80" align="center">
            <template #default="{ row }">
              <strong>v{{ row.versionNo }}</strong>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="100">
            <template #default="{ row }">
              <el-tag
                :type="row.status === 'ACTIVE' ? 'success' : row.status === 'DRAFT' ? 'warning' : 'info'"
                size="small"
              >
                {{ row.status === 'ACTIVE' ? '线上生效' : row.status === 'DRAFT' ? '草稿待发' : '已归档' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="正文预览" min-width="180">
            <template #default="{ row }">
              <span class="preview-text" @click="openViewContent(asVersion(row))">
                {{ row.content ? row.content.slice(0, 45) + '...' : '（空）' }}
              </span>
            </template>
          </el-table-column>
          <el-table-column label="创建时间" width="150">
            <template #default="{ row }">
              {{ new Date(row.createdAt).toLocaleDateString() }}
            </template>
          </el-table-column>
          <el-table-column label="操作" width="130" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" size="small" @click="openViewContent(asVersion(row))">
                查看
              </el-button>
              <el-button
                v-if="row.status === 'DRAFT'"
                link
                type="success"
                size="small"
                :loading="activatingVersionId === row.id"
                @click="handleActivate(asVersion(row))"
              >
                激活
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-card>
    </div>

    <!-- 查看完整 Prompt 弹窗 -->
    <el-dialog
      v-model="contentDialogVisible"
      :title="`Prompt 正文详情 (v${viewingVersion?.versionNo || ''} · ${viewingVersion?.status || ''})`"
      width="700px"
      destroy-on-close
    >
      <div v-if="viewingVersion">
        <p class="caption mb-12">
          模板代码：<code>{{ viewingVersion.templateCode }}</code> · 哈希：<code>{{ viewingVersion.contentHash }}</code>
        </p>
        <pre class="content-box">{{ viewingVersion.content }}</pre>
      </div>
      <template #footer>
        <el-button @click="contentDialogVisible = false">关闭</el-button>
      </template>
    </el-dialog>

    <!-- 新建草稿 Prompt 弹窗 -->
    <el-dialog
      v-model="draftDialogVisible"
      :title="`新建草稿版本（模板：${activeTemplate?.name || ''}）`"
      width="720px"
      destroy-on-close
    >
      <div>
        <p class="caption mb-12">
          编辑正文后将保存为 DRAFT 状态的新版本。在激活前不会影响线上 RAG 对话回答。
        </p>
        <el-input
          v-model="draftContent"
          type="textarea"
          :rows="12"
          placeholder="请输入 Prompt 正文..."
        />
      </div>
      <template #footer>
        <el-button @click="draftDialogVisible = false">取消</el-button>
        <el-button
          type="primary"
          :loading="savingDraft"
          :disabled="!draftContent.trim()"
          @click="handleSaveDraft"
        >
          保存草稿
        </el-button>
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
.mb-12 {
  margin-bottom: 12px;
}
.mb-16 {
  margin-bottom: 16px;
}
.flex-between {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.grid-2 {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
}
.model-item {
  padding: 12px;
  border-bottom: 1px solid var(--el-border-color-lighter);
}
.model-item:last-child {
  border-bottom: none;
}
.model-title-row {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 4px;
}
.spec-row {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  margin-top: 6px;
}
.template-selector {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.preview-text {
  cursor: pointer;
  color: var(--el-text-color-regular);
}
.preview-text:hover {
  color: var(--el-color-primary);
}
.content-box {
  padding: 12px;
  background: var(--el-fill-color-light);
  border-radius: 6px;
  font-size: 13px;
  line-height: 1.6;
  max-height: 420px;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-all;
}
@media (max-width: 900px) {
  .grid-2 {
    grid-template-columns: 1fr;
  }
}
</style>
