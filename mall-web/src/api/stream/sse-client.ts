import { runtimeConfig } from '@/app/runtime-config'
import { getAuthProviderOrNull } from '@/api/http/auth-provider'
import { ApiError } from '@/api/http/error'
import type { AssistantSseEvent } from '@/types/assistant'
import { createSseParser } from './sse-parser'
import { frameToAssistantEvent } from './sse-schema'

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

  const firstEventTimer = window.setTimeout(() => {
    timeout.abort()
  }, runtimeConfig.VITE_SSE_FIRST_EVENT_TIMEOUT_MS)

  let lastEventAt = Date.now()
  const heartbeatTimer = window.setInterval(() => {
    if (Date.now() - lastEventAt > runtimeConfig.VITE_SSE_HEARTBEAT_TIMEOUT_MS) {
      timeout.abort()
    }
  }, 1000)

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

  const firstEventTimer = window.setTimeout(() => {
    timeout.abort()
  }, runtimeConfig.VITE_SSE_FIRST_EVENT_TIMEOUT_MS)

  let lastEventAt = Date.now()
  const heartbeatTimer = window.setInterval(() => {
    if (Date.now() - lastEventAt > runtimeConfig.VITE_SSE_HEARTBEAT_TIMEOUT_MS) {
      timeout.abort()
    }
  }, 1000)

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
      reader.releaseLock()
    }
  } finally {
    window.clearTimeout(firstEventTimer)
    window.clearInterval(heartbeatTimer)
  }
}
