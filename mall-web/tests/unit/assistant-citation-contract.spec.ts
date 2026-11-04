import { describe, expect, it } from 'vitest'
import { frameToAssistantEvent } from '@/api/stream/sse-schema'
import { createSseParser } from '@/api/stream/sse-parser'

function citation(body: Record<string, unknown>) {
  const event = frameToAssistantEvent({ event: 'citation', data: JSON.stringify(body), id: 'synthetic-event' })
  expect(event?.type).toBe('citation')
  if (event?.type !== 'citation') throw new Error('Expected a citation event')
  return event.citation
}

describe('Java knowledge citation wire contract', () => {
  it('maps the actual title, version and page fields while preserving large string IDs', () => {
    const result = citation({ index: 1, sourceId: '9223372036854775806', sourceTitle: '合成旧版保修资料', versionId: '9223372036854775807', sourceVersion: 2, pageNo: 3, quote: '合成引用快照', productId: '9223372036854775805' })
    expect(result).toMatchObject({ sourceFile: '合成旧版保修资料', sourceId: '9223372036854775806', version: 2, page: '3', snippet: '合成引用快照', quote: '合成引用快照', productId: '9223372036854775805' })
  })
  it('prefers canonical snapshot fields when legacy aliases are also present', () => {
    expect(citation({ sourceTitle: 'Canonical title', sourceFile: 'Legacy title', sourceVersion: 2, version: 8, pageNo: 3, page: '9' }))
      .toMatchObject({ sourceFile: 'Canonical title', version: 2, page: '3' })
  })
  it('keeps legacy mock citation aliases working', () => {
    expect(citation({ sourceFile: 'Legacy manual.pdf', version: 4, page: '3–5', snippet: 'Synthetic legacy quote' }))
      .toMatchObject({ sourceFile: 'Legacy manual.pdf', version: 4, page: '3–5', snippet: 'Synthetic legacy quote' })
  })
  it('uses the same mapping for legacy citation batches', () => {
    const event = frameToAssistantEvent({ event: 'citations', data: JSON.stringify({ items: [{ sourceTitle: 'First source', sourceVersion: 1, pageNo: 2, quote: 'First quote' }, { sourceFile: 'Legacy source', version: 3, page: '4' }] }) })
    expect(event).toMatchObject({ type: 'citations', citations: [{ sourceFile: 'First source', version: 1, page: '2', snippet: 'First quote' }, { sourceFile: 'Legacy source', version: 3, page: '4' }] })
  })
  it.each([0, -1, 1.5, '2', null, Number.MAX_SAFE_INTEGER + 1])('does not invent a version from invalid or absent metadata [%s]', (sourceVersion) => {
    expect(citation({ sourceTitle: 'Synthetic source', sourceVersion }).version).toBeUndefined()
  })
  it('does not infer a version or page when the snapshot omits them', () => {
    expect(citation({ sourceId: '123', quote: 'Synthetic inline quote' })).toMatchObject({ sourceFile: '123', version: undefined, page: undefined, snippet: 'Synthetic inline quote' })
  })
  it('retains snapshot metadata through a split real wire frame', () => {
    const parser = createSseParser()
    const wire = 'id: synthetic-wire\nevent: citation\ndata: {"sourceTitle":"合成历史资料","sourceVersion":1,"pageNo":2,"quote":"旧证据"}\n\n'
    expect(parser.push(wire.slice(0, 50))).toHaveLength(0)
    const event = frameToAssistantEvent(parser.push(wire.slice(50))[0]!)
    expect(event).toMatchObject({ type: 'citation', eventId: 'synthetic-wire', citation: { sourceFile: '合成历史资料', version: 1, page: '2', snippet: '旧证据' } })
  })
})
