import type { CategoryNode } from '@/types/catalog'

export type CategoryHit = {
  node: CategoryNode
  parent: CategoryNode | null
  ancestors: CategoryNode[]
}

export function findCategory(
  tree: CategoryNode[],
  id: string,
  ancestors: CategoryNode[] = [],
): CategoryHit | null {
  for (const node of tree) {
    if (node.id === id) {
      return { node, parent: ancestors.at(-1) ?? null, ancestors }
    }
    if (node.children?.length) {
      const hit = findCategory(node.children, id, [...ancestors, node])
      if (hit) return hit
    }
  }
  return null
}

export function findCategoryByName(tree: CategoryNode[], name: string): CategoryNode | null {
  for (const node of tree) {
    if (node.name === name) return node
    if (node.children?.length) {
      const hit = findCategoryByName(node.children, name)
      if (hit) return hit
    }
  }
  return null
}

export function highlightParts(text: string, query: string): Array<{ text: string; hit: boolean }> {
  const q = query.trim()
  if (!q) return [{ text, hit: false }]
  const escaped = q.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
  const re = new RegExp(`(${escaped})`, 'ig')
  return text
    .split(re)
    .filter((part) => part.length > 0)
    .map((part) => ({ text: part, hit: part.toLowerCase() === q.toLowerCase() }))
}

export function displayPrice(value: string | number) {
  const n = typeof value === 'number' ? value : Number(value)
  if (Number.isNaN(n)) return '—'
  return Math.round(n).toLocaleString('en-US')
}
