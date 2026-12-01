<script setup lang="ts">
/**
 * 静态图标目录预览页：按关键词过滤图标分类，并提供图标名称复制。
 * 分类数据来自本地 iconList；复制反馈当前未等待剪贴板 Promise 确认成功。
 */
import '@/styles/functional-pages.scss'
import { ref, computed } from 'vue'
import { Icon } from '@iconify/vue'
import { searchIcons, iconCategories } from '@/data/iconList'
import type { IconCategory } from '@/data/iconList'

const searchText = ref<string>('')

// 搜索结果重新按原分类聚合，空关键词直接展示完整本地分类。
const filteredCategories = computed<IconCategory[]>(() => {
  if (!searchText.value.trim()) return iconCategories
  const results = searchIcons(searchText.value)
  const catMap: Record<string, string[]> = {}
  results.forEach(r => {
    if (!catMap[r.category]) catMap[r.category] = []
    catMap[r.category].push(r.name)
  })
  return Object.entries(catMap).map(([name, icons]) => ({ name, icons }))
})

const copiedIcon = ref<string>('')

function copyIconName(name: string): void {
  navigator.clipboard.writeText(name)
  copiedIcon.value = name
  setTimeout(() => { copiedIcon.value = '' }, 2000)
}
</script>

<template>
  <div data-functional-page="IconsView" class="icons-view">
    <div class="iv-header">
      <h2>图标库</h2>
      <p class="iv-subtitle">
        基于
        <a href="https://icon-sets.iconify.design" target="_blank">Iconify</a>
        的 200,000+ 免费开源图标，覆盖 150+ 图标集
      </p>

      <div class="iv-search">
        <Icon icon="mdi:magnify" width="20" />
        <input
          v-model="searchText"
          type="text"
          placeholder="搜索图标（如 home、user、chart）..."
          class="iv-search-input"
        />
      </div>
    </div>

    <div class="iv-body">
      <div v-for="cat in filteredCategories" :key="cat.name" class="iv-category">
        <div class="iv-cat-name">{{ cat.name }}</div>
        <div class="iv-cat-grid">
          <div
            v-for="iconName in cat.icons"
            :key="iconName"
            class="iv-item"
            :class="{ copied: copiedIcon === iconName }"
            @click="copyIconName(iconName)"
          >
            <div class="iv-preview">
              <Icon :icon="iconName" width="28" />
            </div>
            <span class="iv-label">{{ iconName.split(':')[1] || iconName }}</span>
            <span v-if="copiedIcon === iconName" class="iv-copied-tip">已复制!</span>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.icons-view {
  padding: 24px;
  max-width: 1200px;
  margin: 0 auto;
}

.iv-header {
  text-align: center;
  margin-bottom: 24px;
}

.iv-header h2 {
  font-size: 22px;
  font-weight: 700;
  color: var(--ink);
  margin: 0 0 8px;
}

html.dark .iv-header h2 {
  color: var(--ink-2);
}

.iv-subtitle {
  font-size: 13px;
  color: var(--ink-2);
  margin: 0 0 20px;
}

.iv-subtitle a {
  color: var(--el-color-primary);
  text-decoration: none;
}

.iv-search {
  display: flex;
  align-items: center;
  gap: 8px;
  max-width: 400px;
  margin: 0 auto;
  padding: 8px 14px;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  background: var(--surface);
  color: var(--ink-2);
}

html.dark .iv-search {
  background: var(--primary);
  border-color: var(--line);
}

.iv-search-input {
  flex: 1;
  border: none;
  outline: none;
  font-size: 14px;
  color: var(--ink);
  background: transparent;
}

html.dark .iv-search-input {
  color: var(--ink-2);
}

.iv-body {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.iv-category {
  margin: 0;
}

.iv-cat-name {
  font-size: 13px;
  font-weight: 600;
  color: var(--ink-2);
  margin-bottom: 10px;
  text-transform: uppercase;
  letter-spacing: 0.5px;
}

html.dark .iv-cat-name {
  color: var(--ink-2);
}

.iv-cat-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(90px, 1fr));
  gap: 8px;
}

.iv-item {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
  padding: 12px 8px;
  border-radius: 8px;
  cursor: pointer;
  border: 1px solid #f3f4f6;
  background: var(--bg);
  transition: all 0.15s;
  position: relative;
}

html.dark .iv-item {
  background: var(--primary);
  border-color: var(--line);
}

.iv-item:hover {
  border-color: var(--el-color-primary);
  background: rgba(var(--el-color-primary-rgb), 0.04);
}

.iv-item.copied {
  border-color: #10b981;
  background: rgba(16, 185, 129, 0.06);
}

.iv-preview {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 44px;
  height: 44px;
  color: var(--ink);
}

html.dark .iv-preview {
  color: var(--ink-2);
}

.iv-label {
  font-size: 11px;
  color: var(--ink-2);
  text-align: center;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  max-width: 100%;
}

.iv-copied-tip {
  position: absolute;
  top: -8px;
  right: -4px;
  font-size: 10px;
  background: #10b981;
  color: var(--on-accent-ink);
  padding: 1px 6px;
  border-radius: 4px;
}
</style>
