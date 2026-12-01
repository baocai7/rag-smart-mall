/**
 * 标签页访问记录与 KeepAlive 缓存名列表；标签按 path 标识、缓存按 name 标识，两者粒度不同。
 */
import { defineStore } from 'pinia'
import { ref } from 'vue'
import type { RouteMeta } from 'vue-router'

export interface TagView {
  path: string
  name: string
  title?: string
  query?: Record<string, unknown>
  meta?: RouteMeta
  cache?: boolean
}

export const useTagsViewStore = defineStore('tagsView', () => {
  const visitedTags = ref<TagView[]>([])
  const cachedViews = ref<string[]>([])

  /** 按 path 去重，query 不参与区分；缓存按 name 维护，已存在 path 时不会更新标题或参数。 */
  function addTag(tag: TagView) {
    if (visitedTags.value.some(t => t.path === tag.path)) return
    visitedTags.value.push({
      path: tag.path,
      name: tag.name,
      title: tag.title || tag.name,
      query: tag.query || {},
      meta: tag.meta || {}
    })
    if (tag.cache !== false && !cachedViews.value.includes(tag.name)) {
      cachedViews.value.push(tag.name)
    }
  }

  /** 删除匹配 path 的标签及其 name 缓存；本函数不检查 affix，是否允许关闭由调用方控制。 */
  function removeTag(tag: TagView) {
    const index = visitedTags.value.findIndex(t => t.path === tag.path)
    if (index === -1) return
    visitedTags.value.splice(index, 1)
    const cacheIndex = cachedViews.value.indexOf(tag.name)
    if (cacheIndex !== -1) {
      cachedViews.value.splice(cacheIndex, 1)
    }
  }

  /** 保留当前 path 与固定标签，并将缓存名收敛到保留的标签集合。 */
  function removeOtherTags(tag: TagView) {
    visitedTags.value = visitedTags.value.filter(t => t.path === tag.path || t.meta?.affix)
    cachedViews.value = cachedViews.value.filter(name =>
      visitedTags.value.some(t => t.name === name)
    )
  }

  /** 关闭非固定标签，保留 affix 标签及其缓存名。 */
  function removeAllTags() {
    visitedTags.value = visitedTags.value.filter(t => t.meta?.affix)
    cachedViews.value = cachedViews.value.filter(name =>
      visitedTags.value.some(t => t.name === name)
    )
  }

  /** 按当前数组顺序移除右侧标签及缓存；本函数不额外保护右侧 affix 标签。 */
  function closeRightTags(tag: TagView) {
    const index = visitedTags.value.findIndex(t => t.path === tag.path)
    if (index === -1) return
    const removed = visitedTags.value.splice(index + 1)
    removed.forEach(t => {
      const ci = cachedViews.value.indexOf(t.name)
      if (ci !== -1) cachedViews.value.splice(ci, 1)
    })
  }

  /** 先移除缓存名，100ms 后重新加入以触发视图重建；定时器未在标签关闭时取消。 */
  function refreshTag(tag: TagView) {
    const index = cachedViews.value.indexOf(tag.name)
    if (index !== -1) {
      cachedViews.value.splice(index, 1)
    }
    setTimeout(() => {
      if (!cachedViews.value.includes(tag.name)) {
        cachedViews.value.push(tag.name)
      }
    }, 100)
  }

  /** 清空内存标签与缓存列表，不更改当前路由，也不持久化到存储。 */
  function clearTags() {
    visitedTags.value = []
    cachedViews.value = []
  }

  return {
    visitedTags, cachedViews,
    addTag, removeTag, removeOtherTags, removeAllTags,
    closeRightTags, refreshTag, clearTags
  }
})
