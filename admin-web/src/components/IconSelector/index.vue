<script setup lang="ts">
/**
 * 图标选择弹窗组件。
 * 通过 Teleport 挂载到 body，提供图标关键词检索、分类展示、选中预览，并通过 defineExpose 暴露 open/close 方法。
 */
import { ref, computed } from 'vue'
import { Icon } from '@iconify/vue'
import { iconCategories, searchIcons } from '@/data/iconList'
import type { IconCategory } from '@/data/iconList'

type ConfirmCallback = (iconName: string) => void

const visible = ref<boolean>(false)
const searchText = ref<string>('')
const selectedIcon = ref<string>('')
const onConfirm = ref<ConfirmCallback | null>(null)

/**
 * 根据搜索关键词过滤后的图标分类列表；关键词为空时返回全部分类。
 */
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

/**
 * 打开图标选择弹窗，初始化当前选中图标与搜索条件并记录确认回调。
 * @param current 当前已选图标名称
 * @param callback 点击确定后触发的回调函数
 */
function open(current: string, callback: ConfirmCallback) {
  selectedIcon.value = current || ''
  searchText.value = ''
  onConfirm.value = callback
  visible.value = true
}

/**
 * 选中某个图标项，更新弹窗内高亮预览状态。
 * @param name 图标名称
 */
function selectIcon(name: string) {
  selectedIcon.value = name
}

/**
 * 确认选择：执行外部传入的回调并关闭弹窗。
 */
function confirm() {
  if (onConfirm.value) {
    onConfirm.value(selectedIcon.value)
  }
  visible.value = false
}

/**
 * 关闭图标选择弹窗（点击遮罩、关闭按钮或取消按钮时触发）。
 */
function close() {
  visible.value = false
}

defineExpose({ open, close })
</script>

<template>
  <Teleport to="body">
    <Transition name="dialog-fade">
      <div v-if="visible" class="icon-selector-overlay" @click.self="close">
        <div class="icon-selector-dialog">
          <div class="is-header">
            <h3>选择图标</h3>
            <button class="is-close-btn" @click="close">
              <Icon icon="mdi:close" width="20" />
            </button>
          </div>

          <div class="is-search">
            <Icon icon="mdi:magnify" width="18" />
            <input
              v-model="searchText"
              type="text"
              placeholder="搜索图标名称..."
              class="is-search-input"
            />
          </div>

          <div class="is-body">
            <div v-for="cat in filteredCategories" :key="cat.name" class="is-category">
              <div class="is-cat-name">{{ cat.name }}</div>
              <div class="is-cat-grid">
                <div
                  v-for="iconName in cat.icons"
                  :key="iconName"
                  class="is-icon-item"
                  :class="{ active: selectedIcon === iconName }"
                  @click="selectIcon(iconName)"
                >
                  <div class="is-icon-preview">
                    <Icon :icon="iconName" width="24" />
                  </div>
                  <span class="is-icon-label">{{ iconName.split(':')[1] || iconName }}</span>
                </div>
              </div>
            </div>

            <div v-if="filteredCategories.length === 0" class="is-empty">
              <Icon icon="mdi:emoticon-sad-outline" width="48" />
              <p>没有找到匹配的图标</p>
            </div>
          </div>

          <div class="is-footer">
            <div class="is-selected-info">
              <span>已选：</span>
              <template v-if="selectedIcon">
                <Icon :icon="selectedIcon" width="20" class="is-selected-icon" />
                <code class="is-selected-name">{{ selectedIcon }}</code>
              </template>
              <span v-else class="is-no-select">未选择</span>
            </div>
            <div class="is-actions">
              <button class="is-btn is-btn-cancel" @click="close">取消</button>
              <button class="is-btn is-btn-confirm" @click="confirm">确定</button>
            </div>
          </div>
        </div>
      </div>
    </Transition>
  </Teleport>
</template>

<style scoped>
.icon-selector-overlay {
  position: fixed;
  inset: 0;
  z-index: 3000;
  background: rgba(0, 0, 0, 0.4);
  display: flex;
  align-items: center;
  justify-content: center;
}

.icon-selector-dialog {
  width: 760px;
  max-height: 80vh;
  background: #fff;
  border-radius: 12px;
  display: flex;
  flex-direction: column;
  box-shadow: 0 20px 60px rgba(0, 0, 0, 0.15);
}

html.dark .icon-selector-dialog {
  background: #1e1e1e;
}

.is-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 16px 20px;
  border-bottom: 1px solid #e5e7eb;
}

html.dark .is-header {
  border-color: #333;
}

.is-header h3 {
  margin: 0;
  font-size: 16px;
  font-weight: 600;
  color: #1f2937;
}

html.dark .is-header h3 {
  color: #e5e5e5;
}

.is-close-btn {
  border: none;
  background: none;
  cursor: pointer;
  color: #6b7280;
  padding: 4px;
  border-radius: 4px;
  display: flex;
}

.is-close-btn:hover {
  background: #f3f4f6;
}

html.dark .is-close-btn:hover {
  background: #2a2a2a;
}

.is-search {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 20px;
  border-bottom: 1px solid #e5e7eb;
  color: #9ca3af;
}

html.dark .is-search {
  border-color: #333;
}

.is-search-input {
  flex: 1;
  border: none;
  outline: none;
  font-size: 14px;
  color: #374151;
  background: transparent;
}

html.dark .is-search-input {
  color: #e5e5e5;
}

.is-body {
  flex: 1;
  overflow-y: auto;
  padding: 16px 20px;
}

.is-category {
  margin-bottom: 16px;
}

.is-cat-name {
  font-size: 13px;
  font-weight: 600;
  color: #6b7280;
  margin-bottom: 8px;
  text-transform: uppercase;
  letter-spacing: 0.5px;
}

html.dark .is-cat-name {
  color: #9ca3af;
}

.is-cat-grid {
  display: grid;
  grid-template-columns: repeat(10, 1fr);
  gap: 6px;
}

.is-icon-item {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
  padding: 8px 4px;
  border-radius: 8px;
  cursor: pointer;
  border: 2px solid transparent;
  transition: all 0.15s;
}

.is-icon-item:hover {
  background: #f3f4f6;
  border-color: #e5e7eb;
}

html.dark .is-icon-item:hover {
  background: #2a2a2a;
  border-color: #374151;
}

.is-icon-item.active {
  background: rgba(var(--el-color-primary-rgb), 0.08);
  border-color: var(--el-color-primary);
}

.is-icon-preview {
  width: 36px;
  height: 36px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #4b5563;
}

html.dark .is-icon-preview {
  color: #d1d5db;
}

.is-icon-label {
  font-size: 10px;
  color: #9ca3af;
  text-align: center;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  max-width: 100%;
}

.is-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 40px 0;
  color: #9ca3af;
}

.is-empty p {
  margin: 12px 0 0;
  font-size: 14px;
}

.is-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 20px;
  border-top: 1px solid #e5e7eb;
}

html.dark .is-footer {
  border-color: #333;
}

.is-selected-info {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  color: #6b7280;
}

.is-selected-icon {
  color: var(--el-color-primary);
}

.is-selected-name {
  font-size: 12px;
  background: #f3f4f6;
  padding: 2px 8px;
  border-radius: 4px;
  color: #374151;
}

html.dark .is-selected-name {
  background: #2a2a2a;
  color: #e5e5e5;
}

.is-no-select {
  color: #9ca3af;
}

.is-actions {
  display: flex;
  gap: 8px;
}

.is-btn {
  height: 32px;
  padding: 0 16px;
  border-radius: 6px;
  font-size: 13px;
  cursor: pointer;
  border: none;
  transition: all 0.2s;
}

.is-btn-cancel {
  background: #f3f4f6;
  color: #374151;
}

.is-btn-cancel:hover {
  background: #e5e7eb;
}

html.dark .is-btn-cancel {
  background: #2a2a2a;
  color: #e5e5e5;
}

html.dark .is-btn-cancel:hover {
  background: #333;
}

.is-btn-confirm {
  background: var(--el-color-primary);
  color: #fff;
}

.is-btn-confirm:hover {
  opacity: 0.9;
}

.dialog-fade-enter-active,
.dialog-fade-leave-active {
  transition: opacity 0.2s ease;
}

.dialog-fade-enter-active .icon-selector-dialog,
.dialog-fade-leave-active .icon-selector-dialog {
  transition: transform 0.2s ease;
}

.dialog-fade-enter-from,
.dialog-fade-leave-to {
  opacity: 0;
}

.dialog-fade-enter-from .icon-selector-dialog {
  transform: scale(0.95);
}

.dialog-fade-leave-to .icon-selector-dialog {
  transform: scale(0.95);
}
</style>
