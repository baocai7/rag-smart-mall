#!/usr/bin/env node
import { existsSync, readFileSync } from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..')
const required = [
  'VITE_APP_TITLE',
  'VITE_APP_ENV',
  'VITE_API_BASE_URL',
  'VITE_ENABLE_MOCK',
]

function parseEnv(file) {
  if (!existsSync(file)) return {}
  const values = {}
  for (const line of readFileSync(file, 'utf8').split('\n')) {
    const trimmed = line.trim()
    if (!trimmed || trimmed.startsWith('#')) continue
    const separator = trimmed.indexOf('=')
    if (separator < 0) continue
    values[trimmed.slice(0, separator)] = trimmed.slice(separator + 1).trim()
  }
  return values
}

const env = {
  ...parseEnv(path.join(root, '.env.example')),
  ...parseEnv(path.join(root, '.env')),
  ...process.env,
}

const missing = required.filter((key) => !env[key])
if (missing.length) {
  console.error(`[check-env] missing ${missing.join(', ')}`)
  process.exit(1)
}

if (env.VITE_ENABLE_MOCK === 'true' && ['staging', 'production'].includes(env.VITE_APP_ENV || '')) {
  console.error('VITE_ENABLE_MOCK must be false in staging and production')
  process.exit(1)
}
