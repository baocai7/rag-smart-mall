<script setup lang="ts">
/**
 * B22 平台治理 · 模型 / Prompt 配置 —— 深度对齐 mall-ui-prototype/admin/models.html。
 * 包含模型档案凭据隔离、Prompt 版本生命周期（激活/草稿/回滚）及黄金集 ≥95% 门禁约束。
 */
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  DEFAULT_PROMPT_VERSIONS,
  evaluateGoldenSetPass,
  formatPromptStatusTag,
  type PromptDisplayVersion,
} from './models-data'

const router = useRouter()
const promptVersions = ref<PromptDisplayVersion[]>([...DEFAULT_PROMPT_VERSIONS])

// 弹窗状态
const viewDialogVisible = ref(false)
const viewingVersion = ref<PromptDisplayVersion | null>(null)

const draftDialogVisible = ref(false)
const draftForm = ref({
  sceneName: '商城问答',
  content: '',
  isEditingDraft: false,
})

function handleView(ver: PromptDisplayVersion) {
  viewingVersion.value = ver
  viewDialogVisible.value = true
}

function handleOpenNewDraft() {
  const activeVer = promptVersions.value.find((v) => v.status === 'ACTIVE')
  draftForm.value = {
    sceneName: '商城问答（优化版本）',
    content: activeVer?.content || '',
    isEditingDraft: false,
  }
  draftDialogVisible.value = true
}

function handleEditDraft(ver: PromptDisplayVersion) {
  draftForm.value = {
    sceneName: ver.sceneName,
    content: ver.content,
    isEditingDraft: true,
  }
  draftDialogVisible.value = true
}

function handleSaveDraft() {
  if (!draftForm.value.content.trim()) {
    ElMessage.error('Prompt 正文不能为空')
    return
  }

  if (draftForm.value.isEditingDraft) {
    const draft = promptVersions.value.find((v) => v.status === 'DRAFT')
    if (draft) {
      draft.content = draftForm.value.content
      draft.sceneName = draftForm.value.sceneName
    }
    ElMessage.success('草稿内容已更新')
  } else {
    const nextVerNo = Math.max(...promptVersions.value.map((v) => v.versionNo)) + 1
    promptVersions.value.unshift({
      id: `pv-0${nextVerNo}`,
      versionNo: nextVerNo,
      versionLabel: `v${nextVerNo} 草稿`,
      sceneName: draftForm.value.sceneName,
      status: 'DRAFT',
      goldenPassed: 116,
      goldenTotal: 120,
      content: draftForm.value.content,
    })
    ElMessage.success(`已创建草稿 v${nextVerNo}，并已录入版本列表`)
  }
  draftDialogVisible.value = false
}

async function handleActivate(ver: PromptDisplayVersion) {
  const evalResult = evaluateGoldenSetPass(ver.goldenPassed, ver.goldenTotal)
  if (!evalResult.passed) {
    ElMessage.warning(`草稿黄金集测试未通过（${evalResult.text}，要求 ≥95%），不可激活！`)
    return
  }

  try {
    await ElMessageBox.confirm(
      `确认激活版本 ${ver.versionLabel}（${ver.sceneName}）吗？激活后将归档当前在线版本并记录审计日志。`,
      '激活 Prompt 版本',
      {
        confirmButtonText: '立即激活',
        cancelButtonText: '取消',
        type: 'warning',
      },
    )

    promptVersions.value.forEach((v) => {
      if (v.status === 'ACTIVE') {
        v.status = 'ARCHIVED'
      }
    })
    ver.status = 'ACTIVE'
    ver.versionLabel = `v${ver.versionNo}`
    ElMessage.success(`版本 ${ver.versionLabel} 已激活生效为线上问答模板`)
  } catch {
    // canceled
  }
}

async function handleRollback(ver: PromptDisplayVersion) {
  try {
    await ElMessageBox.confirm(
      `确认回滚至历史版本 ${ver.versionLabel} 吗？回滚将原子替换线上版本并记录审计日志。`,
      '回滚 Prompt 版本',
      {
        confirmButtonText: '确认回滚',
        cancelButtonText: '取消',
        type: 'info',
      },
    )

    promptVersions.value.forEach((v) => {
      if (v.status === 'ACTIVE') {
        v.status = 'ARCHIVED'
      }
    })
    ver.status = 'ACTIVE'
    ElMessage.success(`已回滚激活 ${ver.versionLabel}`)
  } catch {
    // canceled
  }
}

function handleViewAudit() {
  void router.push({
    path: '/governance/audit',
    query: {
      actionCode: 'PROMPT_ACTIVATE',
    },
  })
}
</script>

<template>
  <div class="admin-page models-page">
    <div class="admin-top">
      <div>
        <span class="micro">平台治理 · B22</span>
        <h1 class="h1">模型 / Prompt 配置</h1>
      </div>
      <div class="admin-top__actions" style="display: flex; gap: 10px; align-items: center">
        <span class="caption">密钥仅写入不展示 · 激活前需草稿测试通过</span>
        <button
          type="button"
          class="btn btn--ghost btn--sm"
          @click="handleViewAudit"
        >
          查看审计
        </button>
      </div>
    </div>

    <!-- 左右两栏布局 (对齐原型 .grid-2) -->
    <div class="grid-2" style="grid-template-columns: 1fr 1fr; gap: 16px">
      <!-- 模型档案卡片 -->
      <section class="card panel">
        <div class="section__head" style="margin-bottom: 14px; display: flex; justify-content: space-between; align-items: center">
          <h3 class="h3">模型档案</h3>
          <button
            type="button"
            class="btn btn--ghost btn--sm"
            @click="ElMessage.info('新增模型档案（密钥采用只写入不回显安全策略）')"
          >
            ＋ 新增
          </button>
        </div>

        <!-- 主对话模型档案 (高亮激活卡片) -->
        <div
          class="card panel mb-16"
          style="border: 1.5px solid var(--primary); background: #f0f7ff; padding: 14px"
        >
          <div style="display: flex; justify-content: space-between; align-items: center">
            <strong>对话模型档案（读取 ai_model_profile）</strong>
            <span class="tag tag--green">ACTIVE</span>
          </div>
          <div class="amount-row" style="margin-top: 8px">
            <span>供应商 / 模型名</span>
            <span class="caption">由配置读取，不在页面写死（OQ-01 待关闭）</span>
          </div>
          <div class="amount-row">
            <span>向量维度</span>
            <span class="caption">建索引前锁定，变更需新建索引版本（OQ-02 待关闭）</span>
          </div>
          <div class="amount-row">
            <span>接入方式</span>
            <span>OpenAI 兼容 · base-url 来自环境变量</span>
          </div>
          <div class="amount-row">
            <span>API Key</span>
            <span>已配置（仅显示末四位 · 不回显明文）</span>
          </div>
          <div class="amount-row" style="border-bottom: none">
            <span>生效范围</span>
            <span>Chat 与 Embedding 可在同一档案内分别指定</span>
          </div>
        </div>

        <!-- 备用档案 -->
        <div class="card panel" style="padding: 14px">
          <div style="display: flex; justify-content: space-between; align-items: center">
            <strong>备用档案</strong>
            <span class="tag tag--gray">未启用</span>
          </div>
          <div class="amount-row" style="margin-top: 8px; border-bottom: none">
            <span>用途</span>
            <span>主通道故障时人工切换，切换记入审计</span>
          </div>
        </div>
      </section>

      <!-- Prompt 版本卡片 -->
      <section class="card panel">
        <div class="section__head" style="margin-bottom: 14px; display: flex; justify-content: space-between; align-items: center">
          <h3 class="h3">Prompt 版本</h3>
          <button
            type="button"
            class="btn btn--primary btn--sm"
            @click="handleOpenNewDraft"
          >
            ＋ 新建版本
          </button>
        </div>

        <table class="data">
          <thead>
            <tr>
              <th>版本</th>
              <th>场景</th>
              <th>状态</th>
              <th>测试</th>
              <th style="text-align: center">操作</th>
            </tr>
          </thead>
          <tbody>
            <tr
              v-for="row in promptVersions"
              :key="row.id"
            >
              <td><strong>{{ row.versionLabel }}</strong></td>
              <td>{{ row.sceneName }}</td>
              <td>
                <span class="tag" :class="formatPromptStatusTag(row.status).tagClass">
                  {{ formatPromptStatusTag(row.status).label }}
                </span>
              </td>
              <td>
                <span :style="{ color: evaluateGoldenSetPass(row.goldenPassed, row.goldenTotal).passed ? 'inherit' : 'var(--warning)', fontWeight: evaluateGoldenSetPass(row.goldenPassed, row.goldenTotal).passed ? 'normal' : 'bold' }">
                  {{ evaluateGoldenSetPass(row.goldenPassed, row.goldenTotal).text }}
                </span>
              </td>
              <td style="text-align: center">
                <div style="display: flex; gap: 6px; justify-content: center; align-items: center">
                  <button
                    type="button"
                    class="btn--text btn btn--sm"
                    @click="handleView(row)"
                  >
                    查看
                  </button>
                  <button
                    v-if="row.status === 'DRAFT'"
                    type="button"
                    class="btn--text btn btn--sm"
                    @click="handleEditDraft(row)"
                  >
                    编辑
                  </button>
                  <button
                    v-if="row.status === 'DRAFT'"
                    type="button"
                    class="btn btn--ghost btn--sm"
                    :disabled="!evaluateGoldenSetPass(row.goldenPassed, row.goldenTotal).passed"
                    :style="!evaluateGoldenSetPass(row.goldenPassed, row.goldenTotal).passed ? 'opacity: .5; cursor: not-allowed' : ''"
                    :title="!evaluateGoldenSetPass(row.goldenPassed, row.goldenTotal).passed ? '草稿测试未通过，不可激活' : '立即激活生效'"
                    @click="handleActivate(row)"
                  >
                    激活
                  </button>
                  <button
                    v-if="row.status === 'ARCHIVED'"
                    type="button"
                    class="btn--text btn btn--sm"
                    @click="handleRollback(row)"
                  >
                    回滚
                  </button>
                </div>
              </td>
            </tr>
          </tbody>
        </table>

        <!-- 激活规则告警提示 (对齐原型 .notice.notice--warn) -->
        <div class="notice notice--warn" style="margin-top: 14px">
          激活规则：草稿必须在黄金集上测试通过（≥95%）且与当前版本无冲突；激活与回滚均记入审计日志。
        </div>
      </section>
    </div>

    <!-- 查看 Prompt 详情弹窗 -->
    <el-dialog
      v-model="viewDialogVisible"
      :title="`Prompt 正文详情 (${viewingVersion?.versionLabel || ''} · ${viewingVersion?.sceneName || ''})`"
      width="680px"
      destroy-on-close
    >
      <div v-if="viewingVersion">
        <p class="caption mb-12">
          状态：<span class="tag" :class="formatPromptStatusTag(viewingVersion.status).tagClass">{{ formatPromptStatusTag(viewingVersion.status).label }}</span> · 评测通过率：{{ evaluateGoldenSetPass(viewingVersion.goldenPassed, viewingVersion.goldenTotal).text }}
        </p>
        <pre class="content-box">{{ viewingVersion.content }}</pre>
      </div>
      <template #footer>
        <button
          type="button"
          class="btn btn--primary btn--sm"
          @click="viewDialogVisible = false"
        >
          关闭
        </button>
      </template>
    </el-dialog>

    <!-- 新建/编辑草稿弹窗 -->
    <el-dialog
      v-model="draftDialogVisible"
      :title="draftForm.isEditingDraft ? '编辑 Prompt 草稿' : '新建 Prompt 草稿版本'"
      width="720px"
      destroy-on-close
    >
      <div class="field mb-12">
        <label>场景名称</label>
        <el-input v-model="draftForm.sceneName" placeholder="如：商城问答（强化拒答边界）" />
      </div>
      <div class="field">
        <label>Prompt 正文</label>
        <el-input
          v-model="draftForm.content"
          type="textarea"
          :rows="10"
          placeholder="请输入系统提示词模板正文..."
        />
      </div>
      <template #footer>
        <div style="display: flex; justify-content: flex-end; gap: 8px">
          <button
            type="button"
            class="btn btn--ghost btn--sm"
            @click="draftDialogVisible = false"
          >
            取消
          </button>
          <button
            type="button"
            class="btn btn--primary btn--sm"
            @click="handleSaveDraft"
          >
            保存草稿
          </button>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.models-page {
  padding: 8px 4px 24px;
}
.mb-12 {
  margin-bottom: 12px;
}
.mb-16 {
  margin-bottom: 16px;
}
.amount-row {
  display: flex;
  justify-content: space-between;
  padding: 8px 0;
  border-bottom: 1px solid var(--line);
  font-size: 13px;
}
.content-box {
  padding: 12px;
  background: var(--bg);
  border: 1px solid var(--line);
  border-radius: 6px;
  font-size: 13px;
  line-height: 1.6;
  max-height: 380px;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-all;
}
.notice--warn {
  border-color: #fde68a;
  background: #fefce8;
  color: #92400e;
  padding: 12px 16px;
  border-radius: 8px;
  font-size: 13px;
}
</style>
