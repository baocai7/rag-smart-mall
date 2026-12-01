export type SseFrame = {
  event: string
  data: string
  id?: string
}

/** 增量拆分 SSE 文本帧，缓存跨块内容；UTF-8 字节解码由调用方 TextDecoder 负责。 */
export function createSseParser() {
  let buffer = ''

  /** 忽略冒号开头的协议心跳，拼接多行 data；无数据的默认 message 块不产生帧。 */
  function consumeBlock(block: string): SseFrame | null {
    const lines = block.split(/\r?\n/)
    let event = 'message'
    let id: string | undefined
    const dataLines: string[] = []

    for (const line of lines) {
      if (!line || line.startsWith(':')) continue
      const colon = line.indexOf(':')
      const field = colon === -1 ? line : line.slice(0, colon)
      let value = colon === -1 ? '' : line.slice(colon + 1)
      if (value.startsWith(' ')) value = value.slice(1)

      if (field === 'event') event = value
      else if (field === 'data') dataLines.push(value)
      else if (field === 'id') id = value
    }

    if (!dataLines.length && event === 'message') return null
    return { event, data: dataLines.join('\n'), id }
  }

  return {
    push(chunk: string): SseFrame[] {
      buffer += chunk
      const frames: SseFrame[] = []
      buffer = buffer.replace(/\r\n/g, '\n')
      let idx: number
      while ((idx = buffer.indexOf('\n\n')) !== -1) {
        const block = buffer.slice(0, idx)
        buffer = buffer.slice(idx + 2)
        const frame = consumeBlock(block)
        if (frame) frames.push(frame)
      }
      return frames
    },
    // 流结束时尝试消费残留块，即使它没有以空行结尾；残留内容消费后清空。
    flush(): SseFrame[] {
      if (!buffer.trim()) {
        buffer = ''
        return []
      }
      const frame = consumeBlock(buffer)
      buffer = ''
      return frame ? [frame] : []
    },
  }
}
