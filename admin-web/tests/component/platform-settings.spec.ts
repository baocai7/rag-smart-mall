import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createApp, nextTick, type App } from 'vue'
import { createRouter, createMemoryHistory } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
const api = vi.hoisted(() => ({ read: vi.fn(), publish: vi.fn() }))
vi.mock('@/api/admin-platform-settings', async original => ({
  ...await original<typeof import('@/api/admin-platform-settings')>(), adminPlatformSettingsApi: api,
}))
vi.mock('@/api/admin-model-budget', () => ({ adminModelBudgetApi: { getSnapshot: vi.fn().mockResolvedValue({ chatUsed: 1, chatLimit: 100, embeddingUsed: 2, embeddingLimit: 80, resetsAt: '2026-11-05' }) } }))
import Settings from '@/views/governance/SettingsSkeleton.vue'
import { PLATFORM_SETTINGS } from '@/api/admin-platform-settings'
import type { SettingDefinition } from '@/api/admin-platform-settings'
const confirmed = 'confirm' as unknown as Awaited<ReturnType<typeof ElMessageBox.confirm>>
let app: App | undefined
let host: HTMLDivElement
function card(key: string) { return host.querySelector('[data-setting="' + key + '"]')! }
async function open() {
  const router = createRouter({ history: createMemoryHistory(), routes: [{ path: '/', component: { render: () => null } }] })
  await router.push('/'); await router.isReady()
  host = document.createElement('div'); document.body.append(host)
  app = createApp(Settings).use(router); app.mount(host)
  await vi.waitFor(() => expect(api.read).toHaveBeenCalledTimes(7))
  await nextTick()
}
async function value(key: string, text: string) {
  const input = host.querySelector('#setting-' + key) as HTMLInputElement
  input.value = text; input.dispatchEvent(new Event('input', { bubbles: true })); await nextTick()
}
async function submit(key: string) { card(key).querySelector('form')!.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true })); await nextTick() }
beforeEach(() => {
  vi.clearAllMocks()
  api.read.mockImplementation(async (definition: SettingDefinition) => ({
    effective: { version: 4, source: 'DATABASE_ACTIVE', effectiveAt: '2026-11-04', values: Object.fromEntries(definition.fields.map(f => [f.key, f.boolean ? true : f.min!])) }, history: [],
  }))
  vi.spyOn(ElMessageBox, 'confirm').mockResolvedValue(confirmed)
  vi.spyOn(ElMessage, 'success').mockImplementation(() => ({ close: vi.fn() }))
})
afterEach(() => { app?.unmount(); host?.remove(); ElMessage.closeAll(); vi.restoreAllMocks() })
describe('platform setting publish and recovery', () => {
  it('renders seven real configuration groups without a fabricated common version', async () => {
    await open()
    expect(host.querySelectorAll('[data-setting]')).toHaveLength(7)
    expect(host.textContent).not.toContain('v23')
    expect(host.textContent).not.toContain('首页推荐位')
  })
  it('freezes the confirmed values and version before awaiting confirmation', async () => {
    await open()
    let confirm!: () => void
    vi.mocked(ElMessageBox.confirm).mockImplementation(() => new Promise(resolve => { confirm = () => resolve(confirmed) }))
    api.publish.mockResolvedValue({ version: 5, values: { maxCitations: 6 } })
    await value('maxCitations', '6'); await submit('citations')
    await vi.waitFor(() => expect(confirm).toBeTypeOf('function'))
    await value('maxCitations', '8')
    confirm()
    await vi.waitFor(() => expect(api.publish).toHaveBeenCalled())
    expect(api.publish).toHaveBeenCalledWith(expect.objectContaining({ key: 'citations' }), 4, { maxCitations: 6 })
  })
  it('blocks repeated publishing after an unconfirmed request until current values are read', async () => {
    await open()
    api.publish.mockRejectedValue(new Error('network interrupted'))
    await value('maxCitations', '6'); await submit('citations')
    await vi.waitFor(() => expect(card('citations').textContent).toContain('本次发布结果尚未确认'))
    await submit('citations')
    expect(api.publish).toHaveBeenCalledTimes(1)
    expect(ElMessage.success).not.toHaveBeenCalled()
    const refresh = Array.from(card('citations').querySelectorAll('button')).find(b => b.textContent === '重新读取')!
    refresh.click()
    await vi.waitFor(() => expect(card('citations').textContent).toContain('已重新读取当前生效配置'))
  })
  it('disables publishing when a configuration read fails', async () => {
    api.read.mockRejectedValue(new Error('not permitted'))
    await open()
    expect(card('entries').querySelector('form')).toBeNull()
    expect(card('entries').textContent).toContain('not permitted')
    expect(api.publish).not.toHaveBeenCalled()
  })
  it('never issues a write when confirmation is cancelled', async () => {
    await open()
    vi.mocked(ElMessageBox.confirm).mockRejectedValue('cancel')
    await value('maxCitations', '5'); await submit('citations'); await nextTick()
    expect(api.publish).not.toHaveBeenCalled()
    expect(PLATFORM_SETTINGS).toHaveLength(7)
  })
})
