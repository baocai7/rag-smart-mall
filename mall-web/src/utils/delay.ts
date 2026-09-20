export function delay(ms = 280) {
  return new Promise<void>((resolve) => {
    setTimeout(resolve, ms)
  })
}
