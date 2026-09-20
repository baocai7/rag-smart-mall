#!/usr/bin/env node
import { existsSync } from 'node:fs'
import { spawnSync } from 'node:child_process'
import { fileURLToPath } from 'node:url'
import path from 'node:path'

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..')
const outFile = path.join(root, 'src/api/generated/schema.d.ts')
const candidates = [
  process.env.OPENAPI_SPEC,
  path.join(root, 'contracts/openapi.json'),
  path.join(root, 'contracts/openapi.yaml'),
  path.join(root, '../backend/openapi.json'),
  path.join(root, '../backend/openapi.yaml'),
  path.join(root, '../backend/docs/openapi.json'),
].filter(Boolean)

const spec = candidates.find((file) => existsSync(file))
if (!spec) {
  console.log('OpenAPI spec is not frozen yet. Skipping type generation.')
  process.exit(0)
}

const result = spawnSync(
  'npx',
  ['--yes', 'openapi-typescript', spec, '-o', outFile],
  { cwd: root, stdio: 'inherit' },
)
process.exit(result.status ?? 1)
