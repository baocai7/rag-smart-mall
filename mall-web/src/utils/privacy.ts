/** 本机隐私偏好与注销演示状态；按用户键分组，不调用账号注销、会话防护或偏好同步接口。 */
const STORAGE_KEY = 'zg_privacy_prefs_v1'

export type PrivacyPrefs = {
  loginProtect: boolean
  rememberGuide: boolean
}

type Store = Record<string, PrivacyPrefs>

function ownerKey(userId?: string | null) {
  return userId?.trim() || '_guest'
}

function readStore(): Store {
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    if (!raw) return {}
    const parsed = JSON.parse(raw) as Store
    return parsed && typeof parsed === 'object' ? parsed : {}
  } catch {
    return {}
  }
}

function writeStore(store: Store) {
  localStorage.setItem(STORAGE_KEY, JSON.stringify(store))
}

export function defaultPrivacyPrefs(): PrivacyPrefs {
  return { loginProtect: true, rememberGuide: true }
}

export function readPrivacyPrefs(userId?: string | null): PrivacyPrefs {
  return { ...defaultPrivacyPrefs(), ...readStore()[ownerKey(userId)] }
}

/** 写入当前浏览器分组，存储失败向调用方抛出；loginProtect 字段本身不执行登录保护。 */
export function writePrivacyPrefs(prefs: PrivacyPrefs, userId?: string | null) {
  const store = readStore()
  store[ownerKey(userId)] = prefs
  writeStore(store)
  return prefs
}

export function isGuideMemoryEnabled(userId?: string | null) {
  return readPrivacyPrefs(userId).rememberGuide
}

export interface DeregistrationState {
  active: boolean
  appliedAt: string | null
  cooldownUntil: string | null
}

const DEREGISTRATION_KEY = 'zg_account_deregistration_v1'

export function getDeregistrationState(userId?: string | null): DeregistrationState {
  try {
    const raw = localStorage.getItem(DEREGISTRATION_KEY)
    if (!raw) return { active: false, appliedAt: null, cooldownUntil: null }
    const store = JSON.parse(raw) as Record<string, DeregistrationState>
    return store[ownerKey(userId)] || { active: false, appliedAt: null, cooldownUntil: null }
  } catch {
    return { active: false, appliedAt: null, cooldownUntil: null }
  }
}

/** 本地记录申请与冷静期日期，不提交服务端注销；存储失败仍返回内存中构造的状态。 */
export function applyDeregistration(userId?: string | null, cooldownDays = 7): DeregistrationState {
  const now = new Date()
  const cooldown = new Date(now.getTime() + cooldownDays * 24 * 3600 * 1000)
  const state: DeregistrationState = {
    active: true,
    appliedAt: now.toISOString(),
    cooldownUntil: cooldown.toISOString().slice(0, 10),
  }
  try {
    const raw = localStorage.getItem(DEREGISTRATION_KEY)
    const store = raw ? (JSON.parse(raw) as Record<string, DeregistrationState>) : {}
    store[ownerKey(userId)] = state
    localStorage.setItem(DEREGISTRATION_KEY, JSON.stringify(store))
  } catch {
    // Ignore storage errors
  }
  return state
}

/** 只移除本地注销状态，不撤销任何服务端申请。 */
export function cancelDeregistration(userId?: string | null): void {
  try {
    const raw = localStorage.getItem(DEREGISTRATION_KEY)
    if (!raw) return
    const store = JSON.parse(raw) as Record<string, DeregistrationState>
    delete store[ownerKey(userId)]
    localStorage.setItem(DEREGISTRATION_KEY, JSON.stringify(store))
  } catch {
    // Ignore storage errors
  }
}

/** 下载调用方已收集的数据，未在此拉取全量个人数据；创建临时 Blob URL 后触发下载并释放 URL。 */
export function downloadUserDataExport(
  exportData: Record<string, unknown>,
  filename = 'zhigo-user-data-export.json',
): void {
  const jsonStr = JSON.stringify(exportData, null, 2)
  if (typeof Blob === 'undefined' || typeof document === 'undefined') return
  const blob = new Blob([jsonStr], { type: 'application/json;charset=utf-8' })
  const createUrl = typeof URL !== 'undefined' && typeof URL.createObjectURL === 'function' ? URL.createObjectURL : null
  if (!createUrl) return
  const url = createUrl(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)
  if (typeof URL.revokeObjectURL === 'function') {
    URL.revokeObjectURL(url)
  }
}
