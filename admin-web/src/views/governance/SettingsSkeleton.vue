<script setup lang="ts">
/**
 * 服务端系统参数页：每张配置卡独立保存生效快照、编辑草稿、版本与提交结果。
 * 发布结果不确定时锁住重复发布入口，要求重新读取；模型预算另行读取，不与外观设置混用。
 */
import '@/styles/functional-pages.scss'
import { computed, onMounted, reactive } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useRouter } from 'vue-router'
import { adminPlatformSettingsApi, PLATFORM_SETTINGS, validateSetting } from '@/api/admin-platform-settings'
import type { SettingDefinition, SettingSnapshot, SettingValue } from '@/api/admin-platform-settings'
import { resolveApiErrorMessage } from '@/api/error-messages'
import { adminModelBudgetApi } from '@/api/admin-model-budget'
import type { ModelBudgetSnapshot } from '@/api/admin-model-budget'
import { ref } from 'vue'

interface SettingCard {
  definition: SettingDefinition
  snapshot: SettingSnapshot | null
  draft: Record<string, SettingValue>
  busy: boolean
  uncertain: boolean
  error: string
  notice: string
}
const router = useRouter()
const cards = reactive<SettingCard[]>(PLATFORM_SETTINGS.map(definition => ({
  definition, snapshot: null, draft: {}, busy: false, uncertain: false, error: '', notice: '',
})))
const budget = ref<ModelBudgetSnapshot | null>(null)
const budgetError = ref('')
const budgetLoading = ref(false)
const anyBusy = computed(() => cards.some(card => card.busy))

function dirty(card: SettingCard) {
  return card.snapshot && card.definition.fields.some(field => card.draft[field.key] !== card.snapshot!.effective.values[field.key])
}
// 读取成功用权威生效值重置草稿并解除不确定状态；失败移除快照，避免按旧版本继续发布。
async function loadCard(card: SettingCard) {
  if (card.busy) return
  card.busy = true
  card.error = ''
  try {
    const snapshot = await adminPlatformSettingsApi.read(card.definition)
    const wasUncertain = card.uncertain
    card.snapshot = snapshot
    card.draft = { ...snapshot.effective.values }
    card.uncertain = false
    if (wasUncertain) card.notice = '已重新读取当前生效配置，请核对版本和值后决定下一步。'
  } catch (error) {
    card.error = resolveApiErrorMessage(error, '读取配置失败，请重试')
    card.snapshot = null
  } finally {
    card.busy = false
  }
}
// 提交前捕获草稿与版本，确认后独立发布；已确认发布和随后回读失败分别记录。
async function publish(card: SettingCard) {
  if (card.busy || card.uncertain || !card.snapshot || !dirty(card)) return
  const values = { ...card.draft }
  const version = card.snapshot.effective.version
  const error = validateSetting(card.definition, values)
  if (error) { card.error = error; return }
  card.busy = true
  try {
    await ElMessageBox.confirm(
      card.definition.description + ' 本次仅发布此项配置，基于版本 v' + version + '，操作将记录于后端审计。',
      '确认发布' + card.definition.title,
      { confirmButtonText: '确认发布', cancelButtonText: '取消', type: card.definition.key === 'retention' ? 'warning' : 'info' },
    )
  } catch {
    card.busy = false
    return
  }
  card.error = ''
  card.notice = ''
  try {
    const effective = await adminPlatformSettingsApi.publish(card.definition, version, values)
    card.notice = '后端已确认发布 v' + effective.version + '。'
    card.draft = { ...effective.values }
    // 再次读取取得权威历史与生效值；并发发布可能使读到的版本比刚提交的版本更新。
    card.snapshot = null
    try {
      const snapshot = await adminPlatformSettingsApi.read(card.definition)
      card.snapshot = snapshot
      card.draft = { ...snapshot.effective.values }
      if (snapshot.effective.version !== effective.version) card.notice += ' 当前生效版本为 v' + snapshot.effective.version + '，已同步显示。'
    } catch (error) {
      card.error = resolveApiErrorMessage(error, '发布已确认，最新配置回读失败，请重新读取')
    }
    ElMessage.success(card.definition.title + '已发布')
  } catch (error) {
    card.error = resolveApiErrorMessage(error, '发布请求未确认，请重新读取当前配置')
    // 请求异常可能发生在服务端已提交后，保留结果未知状态，不能把异常当成确认失败。
    card.uncertain = true
    card.notice = '本次发布结果尚未确认。请先重新读取当前配置，核对后再操作。'
  } finally {
    card.busy = false
  }
}
async function loadBudget() {
  if (budgetLoading.value) return
  budgetLoading.value = true
  budgetError.value = ''
  try { budget.value = await adminModelBudgetApi.getSnapshot() }
  catch (error) { budget.value = null; budgetError.value = resolveApiErrorMessage(error, '配额用量暂不可用') }
  finally { budgetLoading.value = false }
}
// 并行读取各卡片和预算；各读取函数自行保存错误，使其他卡片仍可展示。
async function refreshAll() {
  await Promise.all([...cards.map(card => loadCard(card)), loadBudget()])
}
onMounted(refreshAll)
</script>

<template>
  <div data-functional-page="SettingsSkeleton" class="admin-page settings-page">
    <div class="admin-top">
      <div><h1 class="h1">系统参数</h1><p class="caption">各项配置独立读取、确认与发布，版本和生效值来自后端。</p></div>
      <div class="admin-top__actions">
        <button class="btn btn--ghost" :disabled="anyBusy" @click="refreshAll">重新读取全部配置</button>
        <button class="btn btn--ghost" @click="router.push('/governance/audit')">查看审计日志</button>
      </div>
    </div>
    <section class="card panel budget-card">
      <div class="section__head"><h2 class="h3">每日模型调用用量</h2><button class="btn btn--ghost btn--sm" :disabled="budgetLoading" @click="loadBudget">刷新用量</button></div>
      <div v-if="budget" class="usage-grid">
        <p>Chat <strong>{{ budget.chatUsed }} / {{ budget.chatLimit }}</strong> 次</p>
        <p>Embedding <strong>{{ budget.embeddingUsed }} / {{ budget.embeddingLimit }}</strong> 次</p>
        <p class="caption">重置时间 {{ budget.resetsAt }}</p>
      </div>
      <p v-else class="caption" role="status">{{ budgetError || '正在读取用量…' }}</p>
    </section>
    <div class="settings-workspace">
      <section v-for="card in cards" :key="card.definition.key" class="card panel config-card" :data-setting="card.definition.key" :aria-busy="card.busy">
        <div class="section__head">
          <h2 class="h3">{{ card.definition.title }}</h2>
          <span v-if="card.snapshot" class="tag">v{{ card.snapshot.effective.version }}</span>
        </div>
        <p class="caption setting-description">{{ card.definition.description }}</p>
        <p v-if="card.error" class="notice notice--error" role="alert">{{ card.error }}</p>
        <p v-if="card.notice" class="notice notice--info" role="status">{{ card.notice }}</p>
        <template v-if="card.snapshot">
          <p class="caption">生效来源 {{ card.snapshot.effective.source }} · {{ card.snapshot.effective.effectiveAt || '部署或兼容默认值' }}</p>
          <form @submit.prevent="publish(card)">
            <fieldset :disabled="card.busy || card.uncertain" class="setting-fields">
              <div v-for="field in card.definition.fields" :key="field.key" class="setting-field">
                <label :for="'setting-' + field.key">{{ field.label }}</label>
                <input v-if="field.boolean" :id="'setting-' + field.key" v-model="card.draft[field.key]" type="checkbox" />
                <input v-else :id="'setting-' + field.key" v-model.number="card.draft[field.key]" type="number" class="input-native" :min="field.min" :max="field.max" :step="field.decimal ? 0.000001 : 1" required />
              </div>
            </fieldset>
            <div class="config-actions">
              <button class="btn btn--primary" type="submit" :disabled="card.busy || card.uncertain || !dirty(card)">确认并发布此项</button>
              <button class="btn btn--ghost" type="button" :disabled="card.busy" @click="loadCard(card)">重新读取</button>
            </div>
          </form>
          <details v-if="card.snapshot.history.length" class="setting-history">
            <summary>后端配置历史（{{ card.snapshot.history.length }}）</summary>
            <ol><li v-for="entry in card.snapshot.history" :key="entry.version">
              <strong>v{{ entry.version }} · {{ entry.status }}</strong><span class="caption"> {{ entry.effectiveAt }}</span>
              <p v-for="field in card.definition.fields" :key="field.key">{{ field.label }} · {{ entry.values[field.key] }}</p>
            </li></ol>
          </details>
        </template>
        <button v-else class="btn btn--ghost" :disabled="card.busy" @click="loadCard(card)">{{ card.busy ? '读取中…' : '重新读取当前配置' }}</button>
      </section>
    </div>
  </div>
</template>

<style scoped>
.settings-workspace { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 20px; align-items: start; margin-top: 22px; }
.setting-description { margin-bottom: 16px; }
.setting-fields { border: 0; padding: 0; margin: 18px 0; min-width: 0; display: grid; gap: 16px; }
.setting-field { display: flex; align-items: center; justify-content: space-between; gap: 20px; }
.setting-field label { color: var(--ink-2); }
.setting-field input[type="number"] { width: min(180px, 50%); }
.setting-field input[type="checkbox"] { width: 20px; height: 20px; accent-color: var(--cta); }
.config-actions { display: flex; flex-wrap: wrap; gap: 10px; }
.setting-history { margin-top: 20px; padding-top: 16px; border-top: 1px solid var(--line); }
.setting-history summary { cursor: pointer; color: var(--cta-dark); }
.setting-history ol { padding-left: 20px; margin-top: 14px; }
.setting-history li { padding: 10px 0; overflow-wrap: anywhere; }
.usage-grid { display: flex; flex-wrap: wrap; gap: 20px; }
.config-card .notice { margin-block: 12px; }
@media (max-width: 900px) { .settings-workspace { grid-template-columns: minmax(0, 1fr); } }
</style>
