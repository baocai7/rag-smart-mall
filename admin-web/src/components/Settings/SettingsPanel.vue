<script setup lang="ts">
/**
 * 界面偏好抽屉：通过 settings Store 修改主题、布局和水印选项，不发布服务端系统参数。
 * 父布局通过暴露的 open/close 控制显隐；自定义颜色输入随 Store 中的主题色同步。
 */
import { ref, watch } from 'vue'
import { useSettingsStore } from '@/stores/settings'

const settingsStore = useSettingsStore()
const visible = ref<boolean>(false)

const customColor = ref<string>(settingsStore.themeColor)
const radiusOptions = [4, 6, 8, 12, 16, 20]

watch(
  () => settingsStore.themeColor,
  (val) => {
    customColor.value = val
  }
)

function open() {
  visible.value = true
}

function close() {
  visible.value = false
}

// 预设色直接写入 Store，并同步输入框，避免两处颜色展示不同步。
function handleColorChange(color: string) {
  settingsStore.setThemeColor(color)
  customColor.value = color
}

function handleCustomColorChange() {
  settingsStore.setThemeColor(customColor.value)
}

// 只向父组件暴露显隐操作，主题值仍由现有 Store 管理。
defineExpose({ open, close })
</script>

<template>
  <Teleport to="body">
    <Transition name="drawer-fade">
      <div v-if="visible" class="settings-overlay" @click.self="close">
        <div class="settings-panel">
          <div class="settings-header">
            <h3>主题设置</h3>
            <button class="close-btn" @click="close">
              <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="2">
                <path d="M18 6L6 18M6 6l12 12" />
              </svg>
            </button>
          </div>

          <div class="settings-body">
            <div class="setting-group">
              <div class="setting-label">整体模式</div>
              <div class="mode-switcher">
                <div
                  class="mode-item"
                  :class="{ active: settingsStore.themeMode === 'light' }"
                  @click="settingsStore.setThemeMode('light')"
                >
                  <svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="12" r="5"/><path d="M12 1v2M12 21v2M4.22 4.22l1.42 1.42M18.36 18.36l1.42 1.42M1 12h2M21 12h2M4.22 19.78l1.42-1.42M18.36 5.64l1.42-1.42"/></svg>
                  <span>浅色</span>
                </div>
                <div
                  class="mode-item"
                  :class="{ active: settingsStore.themeMode === 'dark' }"
                  @click="settingsStore.setThemeMode('dark')"
                >
                  <svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" stroke-width="2"><path d="M21 12.79A9 9 0 1111.21 3 7 7 0 0021 12.79z"/></svg>
                  <span>暗黑</span>
                </div>
              </div>
            </div>

            <div class="setting-group">
              <div class="setting-label">菜单风格</div>
              <div class="mode-switcher mode-switcher--three">
                <div
                  class="mode-item"
                  :class="{ active: settingsStore.menuStyle === 'auto' }"
                  @click="settingsStore.setMenuStyle('auto')"
                >
                  <span>跟随主题</span>
                </div>
                <div
                  class="mode-item"
                  :class="{ active: settingsStore.menuStyle === 'light' }"
                  @click="settingsStore.setMenuStyle('light')"
                >
                  <span>亮色</span>
                </div>
                <div
                  class="mode-item"
                  :class="{ active: settingsStore.menuStyle === 'dark' }"
                  @click="settingsStore.setMenuStyle('dark')"
                >
                  <span>暗色</span>
                </div>
              </div>
            </div>

            <div class="setting-group">
              <div class="setting-label">主题色</div>
              <div class="color-grid">
                <div
                  v-for="color in settingsStore.presetColors"
                  :key="color"
                  class="color-item"
                  :class="{ active: settingsStore.themeColor === color }"
                  :style="{ background: color }"
                  @click="handleColorChange(color)"
                >
                  <svg v-if="settingsStore.themeColor === color" viewBox="0 0 24 24" width="14" height="14" fill="none" stroke="#fff" stroke-width="3"><path d="M20 6L9 17l-5-5"/></svg>
                </div>
              </div>
              <div class="custom-color-row">
                <span class="custom-label">自定义</span>
                <input
                  type="color"
                  v-model="customColor"
                  class="custom-color-picker"
                  @change="handleCustomColorChange"
                />
              </div>
            </div>

            <div class="setting-group">
              <div class="setting-label">布局风格</div>
              <div class="mode-switcher">
                <div class="mode-item" :class="{ active: settingsStore.layoutMode === 'side' }" @click="settingsStore.setLayoutMode('side')">侧边栏</div>
                <div class="mode-item" :class="{ active: settingsStore.layoutMode === 'top' }" @click="settingsStore.setLayoutMode('top')">顶部菜单</div>
                <div class="mode-item" :class="{ active: settingsStore.layoutMode === 'mix' }" @click="settingsStore.setLayoutMode('mix')">混合</div>
              </div>
            </div>

            <div class="setting-group">
              <div class="setting-label">圆角大小</div>
              <div class="radius-options">
                <div
                  v-for="r in radiusOptions"
                  :key="r"
                  class="radius-item"
                  :class="{ active: settingsStore.borderRadius === r }"
                  @click="settingsStore.setBorderRadius(r)"
                >{{ r }}px</div>
              </div>
            </div>

            <div class="setting-divider"></div>

            <div class="setting-group">
              <div class="setting-label">界面显示</div>
              <div class="switch-list">
                <div class="switch-row">
                  <span>显示标签页</span>
                  <button
                    class="toggle-btn"
                    :class="{ on: settingsStore.showTagsView }"
                    @click="settingsStore.showTagsView = !settingsStore.showTagsView"
                  >
                    <span class="toggle-knob"></span>
                  </button>
                </div>
                <div class="switch-row">
                  <span>显示面包屑</span>
                  <button
                    class="toggle-btn"
                    :class="{ on: settingsStore.showBreadcrumb }"
                    @click="settingsStore.showBreadcrumb = !settingsStore.showBreadcrumb"
                  >
                    <span class="toggle-knob"></span>
                  </button>
                </div>
                <div class="switch-row">
                  <span>显示页脚</span>
                  <button
                    class="toggle-btn"
                    :class="{ on: settingsStore.showFooter }"
                    @click="settingsStore.showFooter = !settingsStore.showFooter"
                  >
                    <span class="toggle-knob"></span>
                  </button>
                </div>
                <div class="switch-row">
                  <span>显示水印</span>
                  <button
                    class="toggle-btn"
                    :class="{ on: settingsStore.showWatermark }"
                    @click="settingsStore.showWatermark = !settingsStore.showWatermark"
                  >
                    <span class="toggle-knob"></span>
                  </button>
                </div>
                <div class="switch-row">
                  <span>页面过渡动画</span>
                  <button
                    class="toggle-btn"
                    :class="{ on: settingsStore.enableTransition }"
                    @click="settingsStore.enableTransition = !settingsStore.enableTransition"
                  >
                    <span class="toggle-knob"></span>
                  </button>
                </div>
              </div>
            </div>

            <template v-if="settingsStore.showWatermark">
              <div class="setting-divider"></div>
              <div class="setting-group">
                <div class="setting-label">水印设置</div>

                <div class="setting-sub-row">
                  <span>水印文字</span>
                  <input
                    type="text"
                    class="text-input"
                    :value="settingsStore.watermarkText"
                    :placeholder="'留空默认使用用户名'"
                    @input="e => settingsStore.setWatermarkConfig({ text: (e.target as HTMLInputElement).value || '' })"
                  />
                </div>

                <div class="setting-sub-row">
                  <span>文字颜色</span>
                  <input
                    type="color"
                    class="compact-color-picker"
                    :value="settingsStore.watermarkColor"
                    @input="e => settingsStore.setWatermarkConfig({ color: (e.target as HTMLInputElement).value })"
                  />
                </div>

                <div class="setting-sub-row">
                  <span>透明度</span>
                  <div class="slider-row">
                    <input
                      type="range"
                      class="compact-slider"
                      min="0.03"
                      max="0.4"
                      step="0.01"
                      :value="settingsStore.watermarkOpacity"
                      @input="e => settingsStore.setWatermarkConfig({ opacity: Number((e.target as HTMLInputElement).value) })"
                    />
                    <span class="slider-val">{{ Math.round(settingsStore.watermarkOpacity * 100) }}%</span>
                  </div>
                </div>

                <div class="setting-sub-row">
                  <span>字体大小</span>
                  <div class="slider-row">
                    <input
                      type="range"
                      class="compact-slider"
                      min="10"
                      max="30"
                      step="1"
                      :value="settingsStore.watermarkFontSize"
                      @input="e => settingsStore.setWatermarkConfig({ fontSize: Number((e.target as HTMLInputElement).value) })"
                    />
                    <span class="slider-val">{{ settingsStore.watermarkFontSize }}px</span>
                  </div>
                </div>

                <div class="setting-sub-row">
                  <span>旋转角度</span>
                  <div class="slider-row">
                    <input
                      type="range"
                      class="compact-slider"
                      min="-45"
                      max="45"
                      step="1"
                      :value="settingsStore.watermarkRotate"
                      @input="e => settingsStore.setWatermarkConfig({ rotate: Number((e.target as HTMLInputElement).value) })"
                    />
                    <span class="slider-val">{{ settingsStore.watermarkRotate }}°</span>
                  </div>
                </div>

                <div class="setting-sub-row">
                  <span>水平间距</span>
                  <div class="slider-row">
                    <input
                      type="range"
                      class="compact-slider"
                      min="100"
                      max="400"
                      step="10"
                      :value="settingsStore.watermarkGapX"
                      @input="e => settingsStore.setWatermarkConfig({ gapX: Number((e.target as HTMLInputElement).value) })"
                    />
                    <span class="slider-val">{{ settingsStore.watermarkGapX }}px</span>
                  </div>
                </div>

                <div class="setting-sub-row">
                  <span>垂直间距</span>
                  <div class="slider-row">
                    <input
                      type="range"
                      class="compact-slider"
                      min="60"
                      max="300"
                      step="10"
                      :value="settingsStore.watermarkGapY"
                      @input="e => settingsStore.setWatermarkConfig({ gapY: Number((e.target as HTMLInputElement).value) })"
                    />
                    <span class="slider-val">{{ settingsStore.watermarkGapY }}px</span>
                  </div>
                </div>
              </div>
            </template>
          </div>
        </div>
      </div>
    </Transition>
  </Teleport>
</template>

<style scoped>
.settings-overlay {
  position: fixed;
  inset: 0;
  z-index: 2000;
  background: rgba(0, 0, 0, 0.3);
  display: flex;
  justify-content: flex-end;
}

.settings-panel {
  width: 300px;
  height: 100%;
  background: var(--surface);
  display: flex;
  flex-direction: column;
  box-shadow: -4px 0 20px rgba(0, 0, 0, 0.08);
}

html.dark .settings-panel {
  background: #1f1f1f;
}

.settings-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 16px 20px;
  border-bottom: 1px solid var(--line);
}

html.dark .settings-header {
  border-color: #333;
}

.settings-header h3 {
  margin: 0;
  font-size: 16px;
  font-weight: 600;
  color: var(--ink);
}

html.dark .settings-header h3 {
  color: #e5e5e5;
}

.close-btn {
  border: none;
  background: none;
  cursor: pointer;
  color: var(--muted);
  padding: 4px;
  border-radius: 4px;
}

.close-btn:hover {
  background: var(--primary-softer);
}

.settings-body {
  flex: 1;
  overflow-y: auto;
  padding: 16px 20px;
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.setting-group {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.setting-label {
  font-size: 13px;
  font-weight: 600;
  color: var(--ink-2);
}

html.dark .setting-label {
  color: #d1d5db;
}

.setting-divider {
  height: 1px;
  background: var(--line);
}

html.dark .setting-divider {
  background: #333;
}

.mode-switcher {
  display: flex;
  gap: 4px;
}

.mode-item {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 4px;
  height: 32px;
  border-radius: 6px;
  font-size: 12px;
  cursor: pointer;
  border: 1px solid var(--line);
  color: var(--muted);
  transition: all 0.2s;
}

html.dark .mode-item {
  border-color: #374151;
  color: #9ca3af;
}

.mode-item:hover {
  border-color: var(--el-color-primary);
  color: var(--el-color-primary);
}

.mode-item.active {
  background: var(--el-color-primary);
  border-color: var(--el-color-primary);
  color: #fff;
}

.color-grid {
  display: grid;
  grid-template-columns: repeat(8, 1fr);
  gap: 6px;
}

.color-item {
  width: 100%;
  aspect-ratio: 1;
  border-radius: 6px;
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  transition: transform 0.15s;
}

.color-item:hover {
  transform: scale(1.15);
}

.color-item.active {
  box-shadow: 0 0 0 2px #fff, 0 0 0 4px currentColor;
}

.custom-color-row {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 4px;
}

.custom-label {
  font-size: 12px;
  color: var(--muted);
}

.custom-color-picker {
  width: 32px;
  height: 24px;
  border: none;
  border-radius: 4px;
  cursor: pointer;
  padding: 0;
}

.radius-options {
  display: flex;
  gap: 4px;
}

.radius-item {
  flex: 1;
  height: 28px;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 4px;
  border: 1px solid var(--line);
  font-size: 11px;
  cursor: pointer;
  color: var(--muted);
  transition: all 0.2s;
}

html.dark .radius-item {
  border-color: #374151;
  color: #9ca3af;
}

.radius-item:hover {
  border-color: var(--el-color-primary);
  color: var(--el-color-primary);
}

.radius-item.active {
  background: var(--el-color-primary);
  border-color: var(--el-color-primary);
  color: #fff;
}

.switch-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.switch-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 13px;
  color: var(--ink-2);
}

html.dark .switch-row {
  color: #d1d5db;
}

.toggle-btn {
  width: 40px;
  height: 22px;
  border-radius: 11px;
  border: none;
  cursor: pointer;
  background: var(--line-strong);
  position: relative;
  transition: background 0.25s;
  padding: 0;
}

.toggle-btn.on {
  background: var(--el-color-primary);
}

.toggle-knob {
  position: absolute;
  top: 2px;
  left: 2px;
  width: 18px;
  height: 18px;
  border-radius: 50%;
  background: var(--surface);
  transition: transform 0.25s;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.2);
}

.toggle-btn.on .toggle-knob {
  transform: translateX(18px);
}

.setting-sub-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 12px;
  color: var(--muted);
}

html.dark .setting-sub-row {
  color: #9ca3af;
}

.text-input {
  width: 140px;
  height: 28px;
  padding: 0 8px;
  border: 1px solid var(--line);
  border-radius: 4px;
  font-size: 12px;
  color: var(--ink-2);
  background: var(--surface);
  outline: none;
  transition: border-color 0.2s;
}

.text-input:focus {
  border-color: var(--el-color-primary);
}

html.dark .text-input {
  background: #2a2a2a;
  border-color: #374151;
  color: #e5e5e5;
}

.compact-color-picker {
  width: 32px;
  height: 24px;
  border: 1px solid var(--line);
  border-radius: 4px;
  cursor: pointer;
  padding: 0;
}

.slider-row {
  display: flex;
  align-items: center;
  gap: 6px;
}

.compact-slider {
  width: 110px;
  height: 4px;
  -webkit-appearance: none;
  appearance: none;
  background: var(--line);
  border-radius: 2px;
  outline: none;
  cursor: pointer;
}

.compact-slider::-webkit-slider-thumb {
  -webkit-appearance: none;
  width: 14px;
  height: 14px;
  border-radius: 50%;
  background: var(--el-color-primary);
  cursor: pointer;
  border: none;
}

html.dark .compact-slider {
  background: #374151;
}

.slider-val {
  font-size: 11px;
  color: var(--muted);
  min-width: 36px;
}

.drawer-fade-enter-active,
.drawer-fade-leave-active {
  transition: opacity 0.25s ease;
}

.drawer-fade-enter-active .settings-panel,
.drawer-fade-leave-active .settings-panel {
  transition: transform 0.25s ease;
}

.drawer-fade-enter-from {
  opacity: 0;
}

.drawer-fade-enter-from .settings-panel {
  transform: translateX(100%);
}

.drawer-fade-leave-to {
  opacity: 0;
}

.drawer-fade-leave-to .settings-panel {
  transform: translateX(100%);
}
</style>
