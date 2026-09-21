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
