import { describe, expect, it } from 'vitest'
import {
  DEMO_DIFF_CHUNKS,
  DEMO_SOURCE,
  DEMO_VERSIONS,
  type KnowledgeVersionDisplayItem,
} from '@/views/knowledge/knowledge-versions-data'

describe('B08 KnowledgeVersions Contract & Prototype Fidelity', () => {
  it('DEMO_SOURCE matches prototype attributes', () => {
    expect(DEMO_SOURCE.id).toBe('src-demo-01')
    expect(DEMO_SOURCE.title).toBe('智听 Pro 说明书')
    expect(DEMO_SOURCE.sourceType).toBe('MANUAL')
    expect(DEMO_SOURCE.status).toBe('ENABLED')
    expect(DEMO_SOURCE.version).toBe(3)
  })

  it('DEMO_VERSIONS matches mall-ui-prototype/admin/knowledge-versions.html baseline', () => {
    expect(DEMO_VERSIONS).toHaveLength(4)

    const [v4, v3, v2, v1] = DEMO_VERSIONS

    // v4: 草稿 / 待审核
    expect(v4.versionNo).toBe(4)
    expect(v4.chunkCount).toBe(88)
    expect(v4.status).toBe('INDEXING')
    expect(v4.citedCount).toBe('—')

    // v3: 当前生效 ACTIVE
    expect(v3.versionNo).toBe(3)
    expect(v3.chunkCount).toBe(86)
    expect(v3.status).toBe('ACTIVE')
    expect(v3.citedCount).toBe('312 次')

    // v2: 已归档
    expect(v2.versionNo).toBe(2)
    expect(v2.chunkCount).toBe(80)
    expect(v2.status).toBe('DISABLED')
    expect(v2.citedCount).toBe('历史 1,204 次')

    // v1: 已归档
    expect(v1.versionNo).toBe(1)
    expect(v1.chunkCount).toBe(76)
    expect(v1.status).toBe('DISABLED')
    expect(v1.citedCount).toBe('历史 860 次')
  })

  it('DEMO_DIFF_CHUNKS provides structured delta comparison against active v3', () => {
    expect(DEMO_DIFF_CHUNKS.length).toBeGreaterThanOrEqual(3)

    const added = DEMO_DIFF_CHUNKS.filter((c) => c.type === 'ADDED')
    const modified = DEMO_DIFF_CHUNKS.filter((c) => c.type === 'MODIFIED')

    expect(added.length).toBe(2)
    expect(modified.length).toBe(1)

    expect(added[0].chunkNo).toBe(1087)
    expect(added[0].title).toContain('固件升级')
    expect(added[1].chunkNo).toBe(1088)
    expect(added[1].title).toContain('低延迟电竞模式')

    expect(modified[0].chunkNo).toBe(1042)
    expect(modified[0].title).toContain('保修政策')
  })

  it('simulates rollback state transition maintaining single ACTIVE version invariant', () => {
    const list: KnowledgeVersionDisplayItem[] = JSON.parse(JSON.stringify(DEMO_VERSIONS))
    const active = list.find((v) => v.status === 'ACTIVE')
    const targetRollback = list.find((v) => v.versionNo === 2)

    expect(active?.versionNo).toBe(3)
    expect(targetRollback?.status).toBe('DISABLED')

    // Execute simulated rollback
    list.forEach((v) => {
      if (v.status === 'ACTIVE') v.status = 'DISABLED'
      if (v.versionNo === 2) {
        v.status = 'ACTIVE'
        v.publishedAt = new Date().toISOString()
      }
    })

    const newActiveList = list.filter((v) => v.status === 'ACTIVE')
    expect(newActiveList).toHaveLength(1)
    expect(newActiveList[0].versionNo).toBe(2)

    const oldV3 = list.find((v) => v.versionNo === 3)
    expect(oldV3?.status).toBe('DISABLED')
  })

  it('simulates publish state transition promoting candidate to ACTIVE', () => {
    const list: KnowledgeVersionDisplayItem[] = JSON.parse(JSON.stringify(DEMO_VERSIONS))
    const targetPublish = list.find((v) => v.versionNo === 4)
    expect(targetPublish?.status).toBe('INDEXING')

    // Execute simulated publish
    list.forEach((v) => {
      if (v.status === 'ACTIVE') v.status = 'DISABLED'
      if (v.versionNo === 4) {
        v.status = 'ACTIVE'
        v.publishedAt = new Date().toISOString()
        v.citedCount = '0 次'
      }
    })

    const newActiveList = list.filter((v) => v.status === 'ACTIVE')
    expect(newActiveList).toHaveLength(1)
    expect(newActiveList[0].versionNo).toBe(4)
    expect(newActiveList[0].citedCount).toBe('0 次')
  })

  it('highlightChunkContent wraps query in mark tag safely with regex escape', () => {
    function highlightChunkContent(content: string, kw: string): string {
      if (!kw?.trim()) return content
      const escaped = kw.trim().replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
      return content.replace(
        new RegExp(`(${escaped})`, 'gi'),
        '<mark style="background: #ffe066; color: #1d1d1f; font-weight: 600; padding: 1px 3px; border-radius: 2px">$1</mark>',
      )
    }

    const text = '12 个月整机保修，人为损坏除外。'
    const highlighted = highlightChunkContent(text, '保修')
    expect(highlighted).toContain('<mark')
    expect(highlighted).toContain('保修</mark>')

    const noMatch = highlightChunkContent(text, '蓝牙')
    expect(noMatch).toBe(text)

    const empty = highlightChunkContent(text, '')
    expect(empty).toBe(text)

    const specialChars = highlightChunkContent('支持 2.4G (Hz) 模式', '(Hz)')
    expect(specialChars).toContain('<mark')
  })
})
