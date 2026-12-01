/**
 * 购物车合并提示工具模块：
 * 在游客登录后将临时购物车合并到账号购物车时，生成并暂存提示横幅文案。
 */

/** sessionStorage 中存放购物车合并提示文案的键名 */
export const GUEST_MERGE_NOTE_KEY = 'zg_cart_merge_note_v1'

/**
 * 根据合并新增的商品标题列表生成提示文案。
 * @param titles 新增商品的标题数组
 * @returns 格式化后的合并提示语；无有效标题时返回空字符串
 */
export function guestMergeNoteCopy(titles: string[]) {
  const names = titles.filter((title) => title.trim().length > 0)
  if (!names.length) return ''
  if (names.length === 1) return `登录前的临时购物车已合并，新增 1 件「${names[0]}」。`
  return `登录前的临时购物车已合并，新增 ${names.length} 件商品。`
}

/**
 * 从 sessionStorage 读取游客购物车合并提示文案。
 * @returns 提示文案或 `null`
 */
export function readGuestMergeNote() {
  try {
    return sessionStorage.getItem(GUEST_MERGE_NOTE_KEY)
  } catch {
    return null
  }
}

/**
 * 将合并提示文案写入 sessionStorage；传入空字符串时清除该记录。
 * @param note 待存储的提示文案
 */
export function persistGuestMergeNote(note: string) {
  try {
    if (note) sessionStorage.setItem(GUEST_MERGE_NOTE_KEY, note)
    else sessionStorage.removeItem(GUEST_MERGE_NOTE_KEY)
  } catch {
    /* ignore quota / private mode */
  }
}
