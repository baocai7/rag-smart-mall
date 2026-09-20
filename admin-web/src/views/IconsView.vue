<script setup lang="ts">
import { ref, computed } from 'vue'
import { Icon } from '@iconify/vue'
import { searchIcons, iconCategories } from '@/data/iconList'
import type { IconCategory } from '@/data/iconList'

const searchText = ref<string>('')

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
  <div class="icons-view">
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
  color: #1f2937;
  margin: 0 0 8px;
}

html.dark .iv-header h2 {
  color: #e5e5e5;
}

.iv-subtitle {
  font-size: 13px;
  color: #9ca3af;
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
  background: #fff;
  color: #9ca3af;
}

html.dark .iv-search {
  background: #1e1e1e;
  border-color: #333;
}

.iv-search-input {
  flex: 1;
  border: none;
  outline: none;
  font-size: 14px;
  color: #374151;
  background: transparent;
}

html.dark .iv-search-input {
  color: #e5e5e5;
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
  color: #6b7280;
  margin-bottom: 10px;
  text-transform: uppercase;
  letter-spacing: 0.5px;
}

html.dark .iv-cat-name {
  color: #9ca3af;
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
  background: #fafafa;
  transition: all 0.15s;
  position: relative;
}

html.dark .iv-item {
  background: #1a1a1a;
  border-color: #2a2a2a;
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
  color: #4b5563;
}

html.dark .iv-preview {
  color: #d1d5db;
}

.iv-label {
  font-size: 11px;
  color: #9ca3af;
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
  color: #fff;
  padding: 1px 6px;
  border-radius: 4px;
}
</style>
