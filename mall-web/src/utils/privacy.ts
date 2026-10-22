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
