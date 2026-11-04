import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createApp, nextTick, type App } from 'vue'
import { createMemoryHistory, createRouter } from 'vue-router'
import ElementPlus, { ElMessage, ElMessageBox } from 'element-plus'
const api = vi.hoisted(() => ({ listSources: vi.fn(), listVersions: vi.fn(), getSource: vi.fn(), rollbackVersion: vi.fn(), publishVersion: vi.fn(), disableVersion: vi.fn(), verifyVersionAction: vi.fn() }))
vi.mock('@/api/admin-knowledge', async (original) => ({ ...await original<typeof import('@/api/admin-knowledge')>(), adminKnowledgeApi: api }))
vi.mock('@iconify/vue', () => ({ Icon: { render: () => null } }))
import KnowledgeVersions from '@/views/knowledge/KnowledgeVersions.vue'

let app: App | undefined
let host: HTMLDivElement | undefined
let source: { id: string; version: number; title: string; sourceType: string; status: string }
const rows = [
  { id: '12', sourceId: '101', versionNo: 2, status: 'ACTIVE', chunkCount: 2 },
  { id: '11', sourceId: '101', versionNo: 1, status: 'DISABLED', chunkCount: 1 },
  { id: '13', sourceId: '101', versionNo: 3, status: 'INDEXING', chunkCount: 3 },
].map((row) => ({ ...row, contentHash: 'ab'.repeat(32), parserVersion: 'synthetic-v1', pageCount: 1, charCount: 42, errorCode: null, errorMessage: null, publishedAt: null, createdAt: '2026-10-29T00:00:00', updatedAt: '2026-10-29T00:00:00' }))
function button(text: string): HTMLButtonElement { const found = Array.from(document.querySelectorAll('button')).find((node) => node.textContent?.trim() === text); expect(found).toBeDefined(); return found! }
async function input(id: string, value: string) { const node = document.getElementById(id) as HTMLInputElement | HTMLTextAreaElement; expect(node).toBeTruthy(); node.value = value; node.dispatchEvent(new Event('input', { bubbles: true })); await nextTick() }
async function open() {
  const router = createRouter({ history: createMemoryHistory(), routes: [{ path: '/knowledge/versions', component: { render: () => null } }] })
  await router.push('/knowledge/versions?sourceId=101'); await router.isReady()
  host = document.createElement('div'); document.body.append(host); app = createApp(KnowledgeVersions).use(router).use(ElementPlus); app.mount(host)
  await vi.waitFor(() => expect(button('回滚至此版本')).toBeTruthy())
  button('回滚至此版本').click(); await vi.waitFor(() => expect(document.getElementById('knowledge-rollback-reason')).toBeTruthy())
}
beforeEach(() => {
  vi.clearAllMocks(); source = { id: '101', version: 8, title: 'Synthetic knowledge', sourceType: 'MANUAL', status: 'ENABLED' }
  api.listSources.mockImplementation(async () => ({ items: [source], total: 1, page: 1, size: 100 }))
  api.listVersions.mockImplementation(async () => ({ items: rows.map((row) => ({ ...row })), total: 3, page: 1, size: 20 }))
  api.getSource.mockImplementation(async () => source); api.rollbackVersion.mockResolvedValue({ status: 'ACTIVE', sourceVersion: 9 })
  vi.stubGlobal('ResizeObserver', class { observe() {} unobserve() {} disconnect() {} })
})
afterEach(() => { app?.unmount(); app = undefined; host?.remove(); host = undefined; ElMessage.closeAll(); vi.unstubAllGlobals(); vi.restoreAllMocks() })

describe('rollback reason and typed confirmation', () => {
  it.each([
    { label: '发布生效', text: '发布 v3', id: '13', action: 'publishVersion' as const },
    { label: '停用版本', text: '停用 v2', id: '12', action: 'disableVersion' as const },
  ])('validates typed $label and freezes its source version before waiting', async ({ label, text, id, action }) => {
    let confirm!: () => void
    const prompt = vi.spyOn(ElMessageBox, 'prompt').mockImplementation(() => new Promise((resolve) => { confirm = () => resolve({ value: text, action: 'confirm' } as Awaited<ReturnType<typeof ElMessageBox.prompt>>) }))
    await open(); button('取消').click(); await nextTick(); button(label).click()
    await vi.waitFor(() => expect(prompt).toHaveBeenCalled())
    const options = prompt.mock.calls[0]![2] as { inputValidator: (value: string) => string | boolean }
    expect(options.inputValidator('wrong')).toContain(text); expect(options.inputValidator(text)).toBe(true)
    source.version = 9; confirm(); await vi.waitFor(() => expect(api[action]).toHaveBeenCalledWith(id, 8))
  })
  it('requires both fields and sends the source version captured when the dialog opened', async () => {
    await open(); expect(button('确认回滚').disabled).toBe(true)
    await input('knowledge-rollback-reason', '  合成回滚原因  '); expect(button('确认回滚').disabled).toBe(true)
    await input('knowledge-rollback-confirmation', '回滚 v2'); expect(button('确认回滚').disabled).toBe(true); expect(api.rollbackVersion).not.toHaveBeenCalled()
    await input('knowledge-rollback-confirmation', '回滚 v1'); expect(button('确认回滚').disabled).toBe(false)
    source.version = 9; button('确认回滚').click()
    await vi.waitFor(() => expect(api.rollbackVersion).toHaveBeenCalledWith('11', 8, '合成回滚原因'))
  })
  it('keeps the entered reason and dialog after a rejected backend mutation', async () => {
    const error = vi.spyOn(ElMessage, 'error'); api.rollbackVersion.mockRejectedValueOnce(new Error('Synthetic rollback rejected'))
    await open(); await input('knowledge-rollback-reason', '合成核对原因'); await input('knowledge-rollback-confirmation', '回滚 v1'); button('确认回滚').click()
    await vi.waitFor(() => expect(error).toHaveBeenCalled())
    expect((document.getElementById('knowledge-rollback-reason') as HTMLTextAreaElement).value).toBe('合成核对原因'); expect(document.querySelector('.rollback-dialog')).toBeTruthy()
  })
  it('cancel leaves the action unsubmitted', async () => {
    await open(); button('取消').click(); await nextTick(); expect(api.rollbackVersion).not.toHaveBeenCalled()
  })
  it('verifies the captured request after response loss without repeating the rollback', async () => {
    const success = vi.spyOn(ElMessage, 'success')
    api.rollbackVersion.mockRejectedValueOnce(new Error('Synthetic lost response'))
    api.verifyVersionAction.mockResolvedValueOnce({ observation: 'COMMITTED', receipt: { auditId: '901', recordedAt: '2026-10-30T00:00:00Z', result: { status: 'ACTIVE', sourceVersion: 9 } }, observedVersionStatus: 'DISABLED', observedSourceVersion: 10 })
    await open(); await input('knowledge-rollback-reason', '合成原始原因'); await input('knowledge-rollback-confirmation', '回滚 v1'); button('确认回滚').click()
    await vi.waitFor(() => expect(button('核实本次回滚结果')).toBeTruthy())
    expect(button('确认回滚').disabled).toBe(true)
    source.version = 10; await input('knowledge-rollback-reason', '界面后来修改的原因')
    button('核实本次回滚结果').click()
    await vi.waitFor(() => expect(api.verifyVersionAction).toHaveBeenCalledWith('11', 'rollback', 8, '合成原始原因'))
    await vi.waitFor(() => expect(success).toHaveBeenCalledWith(expect.stringContaining('当前观察状态 DISABLED')))
    expect(api.rollbackVersion).toHaveBeenCalledTimes(1)
    expect(document.body.textContent).not.toContain('上次操作结果待核实')
  })
  it('keeps an unconfirmed observation pending and never calls it a failed operation', async () => {
    const warning = vi.spyOn(ElMessage, 'warning'); const success = vi.spyOn(ElMessage, 'success')
    api.rollbackVersion.mockRejectedValueOnce(new Error('Synthetic unknown outcome'))
    api.verifyVersionAction.mockResolvedValueOnce({ observation: 'UNCONFIRMED', receipt: null, observedVersionStatus: 'DISABLED', observedSourceVersion: 8 })
    await open(); await input('knowledge-rollback-reason', '合成原因'); await input('knowledge-rollback-confirmation', '回滚 v1'); button('确认回滚').click()
    await vi.waitFor(() => expect(button('核实本次回滚结果')).toBeTruthy()); button('核实本次回滚结果').click()
    await vi.waitFor(() => expect(warning).toHaveBeenCalledWith(expect.stringContaining('暂未证实')))
    expect(success).not.toHaveBeenCalled(); expect(button('确认回滚').disabled).toBe(true)
    expect(document.body.textContent).toContain('上次操作结果待核实'); expect(api.rollbackVersion).toHaveBeenCalledTimes(1)
  })
  it('retains the original attempt when result verification is unavailable', async () => {
    const error = vi.spyOn(ElMessage, 'error'); api.rollbackVersion.mockRejectedValueOnce(new Error('Synthetic response failure'))
    api.verifyVersionAction.mockRejectedValueOnce(new Error('Synthetic verification unavailable'))
    await open(); await input('knowledge-rollback-reason', '合成原因'); await input('knowledge-rollback-confirmation', '回滚 v1'); button('确认回滚').click()
    await vi.waitFor(() => expect(button('核实本次回滚结果')).toBeTruthy()); button('核实本次回滚结果').click()
    await vi.waitFor(() => expect(error).toHaveBeenCalledTimes(2))
    expect(document.body.textContent).toContain('上次操作结果待核实'); expect(button('确认回滚').disabled).toBe(true); expect(api.rollbackVersion).toHaveBeenCalledTimes(1)
  })
  it.each([
    { label: '发布生效', text: '发布 v3', id: '13', action: 'publishVersion' as const, operation: 'publish' },
    { label: '停用版本', text: '停用 v2', id: '12', action: 'disableVersion' as const, operation: 'disable' },
  ])('offers a result check for $operation using the original source version', async ({ label, text, id, action, operation }) => {
    vi.spyOn(ElMessageBox, 'prompt').mockResolvedValue({ value: text, action: 'confirm' } as Awaited<ReturnType<typeof ElMessageBox.prompt>>)
    api[action].mockRejectedValueOnce(new Error('Synthetic lost action response'))
    api.verifyVersionAction.mockResolvedValueOnce({ observation: 'UNCONFIRMED', receipt: null, observedVersionStatus: 'ACTIVE', observedSourceVersion: 9 })
    await open(); button('取消').click(); await nextTick(); button(label).click()
    await vi.waitFor(() => expect(button('核实上次操作结果')).toBeTruthy()); source.version = 9; button('核实上次操作结果').click()
    await vi.waitFor(() => expect(api.verifyVersionAction).toHaveBeenCalledWith(id, operation, 8, undefined))
    expect(api[action]).toHaveBeenCalledTimes(1); expect(button(label).disabled).toBe(true)
  })
  it('requires an explicit decision to end an unconfirmed check before a new action', async () => {
    api.rollbackVersion.mockRejectedValueOnce(new Error('Synthetic lost response'))
    const confirm = vi.spyOn(ElMessageBox, 'confirm').mockResolvedValue('confirm' as Awaited<ReturnType<typeof ElMessageBox.confirm>>)
    await open(); await input('knowledge-rollback-reason', '合成原因'); await input('knowledge-rollback-confirmation', '回滚 v1'); button('确认回滚').click()
    await vi.waitFor(() => expect(button('核实上次操作结果')).toBeTruthy()); button('取消').click(); await nextTick()
    button('刷新状态并结束核实').click()
    await vi.waitFor(() => expect(confirm).toHaveBeenCalledWith(expect.stringContaining('不表示原操作失败'), expect.any(String), expect.any(Object)))
    await vi.waitFor(() => expect(document.body.textContent).not.toContain('上次操作结果待核实'))
    expect(api.verifyVersionAction).not.toHaveBeenCalled(); expect(api.rollbackVersion).toHaveBeenCalledTimes(1)
    expect(button('回滚至此版本').disabled).toBe(false)
  })
})
