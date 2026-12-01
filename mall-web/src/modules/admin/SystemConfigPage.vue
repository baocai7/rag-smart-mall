<script setup lang="ts">
/** 平台配置演示编辑页，当前 platform API 操作本地存储；敏感项不回填原值，页面不代表服务端配置中心。 */
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import AdminPageHeader from '@/components/admin/AdminPageHeader.vue'
import PageLoading from '@/components/common/PageLoading.vue'
import { listConfigs, updateConfig } from '@/api/platform'
import { useAuthStore } from '@/stores/auth'
import type { ConfigItem } from '@/types/platform'

const auth = useAuthStore()
const loading = ref(true)
const savingKey = ref('')
const items = ref<ConfigItem[]>([])
const drafts = reactive<Record<string, string | number | boolean>>({})

const groups = computed(() => {
  const map = new Map<string, ConfigItem[]>()
  for (const item of items.value) {
    const list = map.get(item.group) || []
    list.push(item)
    map.set(item.group, list)
  }
  return [...map.entries()]
})

function actor() {
  return auth.adminUser?.account || 'admin'
}

/** 取回配置后建立编辑草稿；secret 类型使用空字符串，避免将展示掩码作为新值回写。 */
async function load() {
  loading.value = true
  try {
    items.value = await listConfigs()
    for (const item of items.value) {
      drafts[item.key] = item.valueType === 'secret' ? '' : item.value
    }
  } finally {
    loading.value = false
  }
}

/** 普通配置比较草稿值；敏感项只有用户输入非空替换值时才视为待保存。 */
function dirty(item: ConfigItem) {
  if (item.valueType === 'secret') return String(drafts[item.key] || '').trim().length > 0
  return drafts[item.key] !== item.value
}

/** 携带当前版本作乐观校验；成功或失败均重载，可能覆盖其它配置尚未保存的页面草稿。 */
async function onSave(item: ConfigItem) {
  savingKey.value = item.key
  try {
    const next = await updateConfig(item.key, drafts[item.key]!, item.version, actor())
    ElMessage.success(`已保存 ${item.label}（v${next.version}）`)
    await load()
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '保存失败')
    await load()
  } finally {
    savingKey.value = ''
  }
}

onMounted(load)
</script>

<template>
  <div class="page">
    <AdminPageHeader
      page-id="B21"
      title="系统参数"
      description="分页、限流、RAG 阈值、SSE 超时与功能开关。敏感值掩码不回显；保存带乐观锁版本。"
    >
      <template #actions>
        <el-button @click="load">刷新</el-button>
      </template>
    </AdminPageHeader>

    <PageLoading v-if="loading" text="加载配置…" />
    <div v-else class="groups">
      <section v-for="[group, list] in groups" :key="group" class="panel">
        <h3>{{ group }}</h3>
        <div v-for="item in list" :key="item.key" class="row">
          <div class="meta">
            <strong>{{ item.label }}</strong>
            <p class="typo-caption">{{ item.description }}</p>
            <p class="mono">{{ item.key }} · v{{ item.version }}</p>
          </div>
          <div class="control">
            <el-switch
              v-if="item.valueType === 'boolean'"
              v-model="drafts[item.key] as boolean"
            />
            <el-input-number
              v-else-if="item.valueType === 'number'"
              v-model="drafts[item.key] as number"
              :min="item.min"
              :max="item.max"
              :step="item.key.includes('threshold') ? 0.01 : 1"
              :precision="item.key.includes('threshold') ? 2 : 0"
            />
            <el-input
              v-else-if="item.valueType === 'secret'"
              v-model="drafts[item.key] as string"
              type="password"
              show-password
              placeholder="已掩码 · 输入新值以覆盖"
              style="width: 240px"
            />
            <el-input v-else v-model="drafts[item.key] as string" style="width: 240px" />
            <el-button
              class="btn-brand"
              size="small"
              :disabled="!dirty(item)"
              :loading="savingKey === item.key"
              @click="onSave(item)"
            >
              保存
            </el-button>
          </div>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.groups {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.panel {
  background: var(--bg-surface);
  border: 1px solid var(--border);
  border-radius: 10px;
  padding: 16px 18px;
}

.panel h3 {
  margin: 0 0 12px;
  font-size: 15px;
  color: var(--ink);
}

.row {
  display: flex;
  flex-wrap: wrap;
  gap: 12px 24px;
  justify-content: space-between;
  align-items: flex-start;
  padding: 12px 0;
  border-top: 1px solid var(--border);
}

.row:first-of-type {
  border-top: none;
  padding-top: 0;
}

.meta {
  flex: 1;
  min-width: 200px;
}

.control {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}

.mono {
  font-family: var(--font-mono);
  font-size: 11px;
  color: var(--ink-secondary);
}

p {
  margin: 2px 0 0;
}
</style>
