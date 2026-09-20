#!/usr/bin/env node
const target = process.env.DEV_PROXY_TARGET || 'http://127.0.0.1:8080'
const url = `${target.replace(/\/$/, '')}/actuator/health`

try {
  const response = await fetch(url, { headers: { Accept: 'application/json' } })
  const body = await response.text()
  if (!response.ok) {
    console.error(`[check:backend] ${url} -> HTTP ${response.status}`)
    console.error(body)
    process.exit(1)
  }
  console.log(`[check:backend] ${url} -> ${body}`)
} catch (error) {
  console.error(`[check:backend] cannot reach ${url}`)
  console.error(error instanceof Error ? error.message : error)
  process.exit(1)
}
