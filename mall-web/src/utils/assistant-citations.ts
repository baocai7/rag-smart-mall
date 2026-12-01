/**
 * 智能助手知识引用展示辅助模块：格式化引用快照的版本标签。
 */

/**
 * 生成知识引用快照的版本后缀文案（仅表示被引用快照自身的版本号，不代表当前线上生效版本）。
 * This is the cited snapshot's version, never a statement about the currently active version.
 *
 * @param version 引用快照版本号
 * @returns 格式化后的版本标签（如 ` · 来源版本 v2`），无效版本号返回空字符串
 */
export function citationVersionLabel(version: number | undefined): string {
  return version !== undefined && Number.isSafeInteger(version) && version > 0
    ? ` · 来源版本 v${version}`
    : ''
}
