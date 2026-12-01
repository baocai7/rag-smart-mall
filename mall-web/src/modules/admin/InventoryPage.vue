<script setup lang="ts">
/** 库存调整演示页，当前 fulfillment API 指向本地库存库；页面预览与返回结果都不代表真实仓库库存。 */
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import AdminPageHeader from '@/components/admin/AdminPageHeader.vue'
import PageLoading from '@/components/common/PageLoading.vue'
import EmptyState from '@/components/common/EmptyState.vue'
import { adjustInventory, listInventory } from '@/api/fulfillment'
import type { InventoryRow } from '@/types/fulfillment'

const loading = ref(true)
const q = ref('')
const rows = ref<InventoryRow[]>([])

const dialogOpen = ref(false)
const saving = ref(false)
const target = ref<InventoryRow | null>(null)
const form = reactive({
  delta: 1,
  reason: '',
})
const preview = ref<{ before: InventoryRow; afterOnHand: number; afterAvailable: number } | null>(
  null,
)

async function load() {
  loading.value = true
  try {
    rows.value = await listInventory(q.value)
  } finally {
    loading.value = false
  }
}

function openAdjust(row: InventoryRow | Record<string, unknown>) {
  const item = row as InventoryRow
  target.value = item
  form.delta = 1
  form.reason = ''
  updatePreview()
  dialogOpen.value = true
}

/** 依据所选行与输入增量估算现存和可售；是否允许低于预占由调整接口再次校验。 */
function updatePreview() {
  if (!target.value) {
    preview.value = null
    return
  }
  const afterOnHand = target.value.onHand + Number(form.delta || 0)
  preview.value = {
    before: target.value,
    afterOnHand,
    afterAvailable: Math.max(0, afterOnHand - target.value.reserved),
  }
}

/** 要求填写原因，再提交 SKU 与增量；展示接口返回的调整前后数值，成功后刷新列表。 */
async function submit() {
  if (!target.value) return
  if (!form.reason.trim()) {
    ElMessage.warning('请填写调整原因')
    return
  }
  saving.value = true
  try {
    const res = await adjustInventory({
      skuId: target.value.skuId,
      delta: Number(form.delta),
      reason: form.reason,
    })
    ElMessage.success(
      `已调整：现存 ${res.before.onHand} → ${res.after.onHand}（可售 ${res.after.available}）`,
    )
    dialogOpen.value = false
    await load()
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '调整失败')
  } finally {
    saving.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="page">
    <AdminPageHeader
      page-id="B11"
      title="库存盘点"
      description="展示现存 / 预占 / 可售。调整需填写原因；前端不直接认定最终库存，以服务端回写为准（演示 mock）。"
    >
      <template #actions>
        <el-button @click="load">刷新</el-button>
      </template>
    </AdminPageHeader>

    <div class="filters">
      <el-input
        v-model="q"
        clearable
        placeholder="SKU / 商品 / 编码"
        style="width: 240px"
        @keyup.enter="load"
      />
      <el-button class="btn-brand" @click="load">查询</el-button>
    </div>

    <PageLoading v-if="loading" text="加载库存…" />
    <EmptyState v-else-if="!rows.length" title="无库存记录" action-text="刷新" @action="load" />
    <div v-else class="panel">
      <el-table :data="rows">
        <el-table-column label="商品 / SKU" min-width="220">
          <template #default="{ row }">
            <strong>{{ row.productTitle }}</strong>
            <p class="mono">{{ row.skuCode }} · {{ row.skuId }}</p>
            <p class="typo-caption">{{ row.specsText }}</p>
          </template>
        </el-table-column>
        <el-table-column prop="warehouse" label="仓库" width="110" />
        <el-table-column label="现存" width="90">
          <template #default="{ row }">
            <span class="mono">{{ row.onHand }}</span>
          </template>
        </el-table-column>
        <el-table-column label="预占" width="90">
          <template #default="{ row }">
            <span class="mono">{{ row.reserved }}</span>
          </template>
        </el-table-column>
        <el-table-column label="可售" width="90">
          <template #default="{ row }">
            <span class="mono" :class="{ warn: row.available <= 0 }">{{ row.available }}</span>
          </template>
        </el-table-column>
        <el-table-column label="更新时间" width="160">
          <template #default="{ row }">
            <span class="mono">{{ new Date(row.updatedAt).toLocaleString('zh-CN') }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="100" fixed="right">
          <template #default="{ row }">
            <el-button text type="primary" @click="openAdjust(row)">调整</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="dialogOpen" title="库存调整" width="480px" destroy-on-close>
      <template v-if="target && preview">
        <p class="typo-caption">
          {{ target.productTitle }} · {{ target.skuCode }}
        </p>
        <el-form label-position="top" class="form" @submit.prevent>
          <el-form-item label="调整量（可正可负）" required>
            <el-input-number v-model="form.delta" :step="1" @change="updatePreview" />
          </el-form-item>
          <el-form-item label="原因（必填）" required>
            <el-input
              v-model="form.reason"
              type="textarea"
              :autosize="{ minRows: 2, maxRows: 4 }"
              maxlength="120"
              show-word-limit
              placeholder="如：盘点差异 / 破损出库 / 采收入库"
            />
          </el-form-item>
        </el-form>
        <div class="compare">
          <div>
            <p class="typo-micro">调整前</p>
            <p>现存 {{ preview.before.onHand }}</p>
            <p>预占 {{ preview.before.reserved }}</p>
            <p>可售 {{ preview.before.available }}</p>
          </div>
          <div>
            <p class="typo-micro">调整后（预览）</p>
            <p>现存 {{ preview.afterOnHand }}</p>
            <p>预占 {{ preview.before.reserved }}</p>
            <p>可售 {{ preview.afterAvailable }}</p>
          </div>
        </div>
        <p class="typo-caption audit">调整将写入审计轨迹（演示环境仅本地记录结果）。</p>
      </template>
      <template #footer>
        <el-button @click="dialogOpen = false">取消</el-button>
        <el-button class="btn-brand" :loading="saving" @click="submit">确认调整</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.filters {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-bottom: 14px;
  padding: 14px;
  background: var(--bg-surface);
  border: 1px solid var(--border);
  border-radius: 10px;
}

.panel {
  background: var(--bg-surface);
  border: 1px solid var(--border);
  border-radius: 10px;
  padding: 8px;
}

.mono {
  font-family: var(--font-mono);
  font-size: 12px;
  color: var(--ink-secondary);
}

.mono.warn {
  color: var(--danger);
  font-weight: 700;
}

p {
  margin: 2px 0 0;
}

.compare {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
  padding: 12px;
  border: 1px solid var(--border);
  border-radius: 8px;
  background: var(--bg-muted);
}

.compare .typo-micro {
  margin: 0 0 6px;
  color: var(--brand);
  font-family: var(--font-mono);
}

.compare p {
  margin: 0 0 4px;
  font-family: var(--font-mono);
  font-size: 13px;
}

.audit {
  margin: 10px 0 0;
}

.form {
  margin-top: 10px;
}
</style>
