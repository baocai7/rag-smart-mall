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

  function removeTag(tag: TagView) {
    const index = visitedTags.value.findIndex(t => t.path === tag.path)
    if (index === -1) return
    visitedTags.value.splice(index, 1)
    const cacheIndex = cachedViews.value.indexOf(tag.name)
    if (cacheIndex !== -1) {
      cachedViews.value.splice(cacheIndex, 1)
    }
  }

  function removeOtherTags(tag: TagView) {
    visitedTags.value = visitedTags.value.filter(t => t.path === tag.path || t.meta?.affix)
    cachedViews.value = cachedViews.value.filter(name =>
      visitedTags.value.some(t => t.name === name)
    )
  }

  function removeAllTags() {
    visitedTags.value = visitedTags.value.filter(t => t.meta?.affix)
    cachedViews.value = cachedViews.value.filter(name =>
      visitedTags.value.some(t => t.name === name)
    )
  }

  function closeRightTags(tag: TagView) {
    const index = visitedTags.value.findIndex(t => t.path === tag.path)
    if (index === -1) return
    const removed = visitedTags.value.splice(index + 1)
    removed.forEach(t => {
      const ci = cachedViews.value.indexOf(t.name)
      if (ci !== -1) cachedViews.value.splice(ci, 1)
    })
  }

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
