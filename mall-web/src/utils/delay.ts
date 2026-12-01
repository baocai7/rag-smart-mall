/** 页面交互使用的普通延迟 Promise；没有 AbortSignal 支持，不表示真实任务执行进度。 */
export function delay(ms = 280) {
  return new Promise<void>((resolve) => {
    setTimeout(resolve, ms)
  })
}
