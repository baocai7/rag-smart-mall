import { runtimeConfig } from '@/app/runtime-config'
import { getAuthProviderOrNull } from '@/api/http/auth-provider'
import { ApiError } from '@/api/http/error'
import type { AssistantSseEvent } from '@/types/assistant'
import { createSseParser } from './sse-parser'
import { frameToAssistantEvent } from './sse-schema'

/** 以 fetch POST 消费 SSE；不经过 Axios 的刷新/重试拦截器，重放由调用方另行决定。 */
export async function postSseStream(options: {
  url: string
  body: unknown
  signal?: AbortSignal
  onEvent: (event: AssistantSseEvent) => void
  headers?: Record<string, string>
}): Promise<void> {
  const timeout = new AbortController()
  const signal = options.signal
    ? AbortSignal.any([options.signal, timeout.signal])
    : timeout.signal

  // 首帧超时在解析到帧时解除；心跳超时按收到字节块计时，二者不等同于首个有效业务事件。
  const firstEventTimer = window.setTimeout(() => {
    timeout.abort()
  }, runtimeConfig.VITE_SSE_FIRST_EVENT_TIMEOUT_MS)

  let lastEventAt = Date.now()
  const heartbeatTimer = window.setInterval(() => {
    if (Date.now() - lastEventAt > runtimeConfig.VITE_SSE_HEARTBEAT_TIMEOUT_MS) {
      timeout.abort()
    }
  }, 1000)

  // 使用当前前台访问令牌并携带 Cookie；网络失败直接抛出，由上层区分用户取消与恢复策略。
  const headers: Record<string, string> = {
    'Content-Type': 'application/json',
    Accept: 'text/event-stream',
    'X-Request-Id': crypto.randomUUID(),
    ...options.headers,
  }

  const token = getAuthProviderOrNull()?.getAccessToken()
  if (token) headers.Authorization = `Bearer ${token}`

  try {
    const res = await fetch(options.url, {
      method: 'POST',
      headers,
      body: JSON.stringify(options.body),
      signal,
      credentials: 'include',
    })

    if (!res.ok || !res.body) {
      throw new ApiError(`SSE 连接失败 (${res.status})`, {
        code: `HTTP_${res.status || 'NETWORK'}`,
        status: res.status,
        kind: res.status ? 'http' : 'network',
      })
    }

    const reader = res.body.getReader()
    // TextDecoder 保留跨网络块的 UTF-8 解码状态；parser 再缓存尚未形成完整事件的文本。
    const decoder = new TextDecoder('utf-8')
    const parser = createSseParser()
    let firstEvent = true

    try {
      while (true) {
        if (signal.aborted) break
        const { done, value } = await reader.read()
        if (done) break
        lastEventAt = Date.now()
        const text = decoder.decode(value, { stream: true })
        for (const frame of parser.push(text)) {
          if (firstEvent) {
            window.clearTimeout(firstEventTimer)
            firstEvent = false
          }
          const event = frameToAssistantEvent(frame)
          if (event) options.onEvent(event)
        }
      }
      for (const frame of parser.flush()) {
        const event = frameToAssistantEvent(frame)
        if (event) options.onEvent(event)
      }
    } finally {
      // 释放读取锁；外层 finally 同时清理计时器，此处不负责自动重新连接。
      reader.releaseLock()
    }
  } finally {
    window.clearTimeout(firstEventTimer)
    window.clearInterval(heartbeatTimer)
  }
}

/** Day 48 / Day 65: 通过 GET 消费带 Last-Event-ID 的 SSE 断线重放流 */
export async function getSseStream(options: {
  url: string
  signal?: AbortSignal
  onEvent: (event: AssistantSseEvent) => void
  headers?: Record<string, string>
}): Promise<void> {
  const timeout = new AbortController()
  const signal = options.signal
    ? AbortSignal.any([options.signal, timeout.signal])
    : timeout.signal

  // 首帧超时在解析到帧时解除；心跳超时按收到字节块计时，二者不等同于首个有效业务事件。
  const firstEventTimer = window.setTimeout(() => {
    timeout.abort()
  }, runtimeConfig.VITE_SSE_FIRST_EVENT_TIMEOUT_MS)

  let lastEventAt = Date.now()
  const heartbeatTimer = window.setInterval(() => {
    if (Date.now() - lastEventAt > runtimeConfig.VITE_SSE_HEARTBEAT_TIMEOUT_MS) {
      timeout.abort()
    }
  }, 1000)

  // 使用当前前台访问令牌并携带 Cookie；网络失败直接抛出，由上层区分用户取消与恢复策略。
  const headers: Record<string, string> = {
    Accept: 'text/event-stream',
    'X-Request-Id': crypto.randomUUID(),
    ...options.headers,
  }

  const token = getAuthProviderOrNull()?.getAccessToken()
  if (token) headers.Authorization = `Bearer ${token}`

  try {
    const res = await fetch(options.url, {
      method: 'GET',
      headers,
      signal,
      credentials: 'include',
    })

    if (!res.ok || !res.body) {
      throw new ApiError(`SSE 重放连接失败 (${res.status})`, {
        code: `HTTP_${res.status || 'NETWORK'}`,
        status: res.status,
        kind: res.status ? 'http' : 'network',
      })
    }

    const reader = res.body.getReader()
    // TextDecoder 保留跨网络块的 UTF-8 解码状态；parser 再缓存尚未形成完整事件的文本。
    const decoder = new TextDecoder('utf-8')
    const parser = createSseParser()
    let firstEvent = true

    try {
      while (true) {
        if (signal.aborted) break
        const { done, value } = await reader.read()
        if (done) break
        lastEventAt = Date.now()
        const text = decoder.decode(value, { stream: true })
        for (const frame of parser.push(text)) {
          if (firstEvent) {
            window.clearTimeout(firstEventTimer)
            firstEvent = false
          }
          const event = frameToAssistantEvent(frame)
          if (event) options.onEvent(event)
        }
      }
      for (const frame of parser.flush()) {
        const event = frameToAssistantEvent(frame)
        if (event) options.onEvent(event)
      }
    } finally {
      // 释放读取锁；外层 finally 同时清理计时器，此处不负责自动重新连接。
      reader.releaseLock()
    }
  } finally {
    window.clearTimeout(firstEventTimer)
    window.clearInterval(heartbeatTimer)
  }
}
