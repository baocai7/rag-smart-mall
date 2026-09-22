export const GUEST_MERGE_NOTE_KEY = 'zg_cart_merge_note_v1'

export function guestMergeNoteCopy(titles: string[]) {
  const names = titles.filter((title) => title.trim().length > 0)
  if (!names.length) return ''
  if (names.length === 1) return `登录前的临时购物车已合并，新增 1 件「${names[0]}」。`
  return `登录前的临时购物车已合并，新增 ${names.length} 件商品。`
}

export function readGuestMergeNote() {
  try {
    return sessionStorage.getItem(GUEST_MERGE_NOTE_KEY)
  } catch {
    return null
  }
}

export function persistGuestMergeNote(note: string) {
  try {
    if (note) sessionStorage.setItem(GUEST_MERGE_NOTE_KEY, note)
    else sessionStorage.removeItem(GUEST_MERGE_NOTE_KEY)
  } catch {
    /* ignore quota / private mode */
  }
}
