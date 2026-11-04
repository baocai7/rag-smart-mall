/** This is the cited snapshot's version, never a statement about the currently active version. */
export function citationVersionLabel(version: number | undefined): string {
  return version !== undefined && Number.isSafeInteger(version) && version > 0
    ? ` · 来源版本 v${version}`
    : ''
}
