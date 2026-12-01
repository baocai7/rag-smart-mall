/**
 * 管理端外观偏好 store：部分设置保存在 localStorage，并将主题令牌应用到当前文档。
 * 这里的布局、水印与颜色不同于 api/admin-platform-settings.ts 中的服务端业务配置。
 */
import { defineStore } from 'pinia'
import { ref } from 'vue'

/** 水印外观的可选更新项；只影响前端展示，不提供服务端审计能力。 */
export interface WatermarkConfig {
  text?: string
  fontSize?: number
  color?: string
  opacity?: number
  rotate?: number
  gapX?: number
  gapY?: number
}

export const useSettingsStore = defineStore('settings', () => {
  const systemName = ref('智购 · 管理端')
  const systemLogo = ref('')
  const copyright = ref('© 2026 智购商城')

  const themeMode = ref(localStorage.getItem('theme-mode') || 'light')
  const rawMenuStyle = localStorage.getItem('menu-style')
  const menuStyle = ref(rawMenuStyle === 'dark' || rawMenuStyle === 'light' || rawMenuStyle === 'auto' ? rawMenuStyle : 'auto')
  // 默认主题色 = 原型 CTA 蓝 --cta（#0071e3），使 el-button / el-tag 等默认即原型色
  const themeColor = ref(localStorage.getItem('theme-color') || '#0071e3')
  const layoutMode = ref(localStorage.getItem('layout-mode') || 'side')
  const borderRadius = ref(Number(localStorage.getItem('border-radius') || '8'))
  const sidebarCollapsed = ref(localStorage.getItem('sidebar-collapsed') === 'true')
  const showTagsView = ref(true)
  const showBreadcrumb = ref(true)
  const showFooter = ref(true)
  const showWatermark = ref(true)
  const watermarkText = ref(localStorage.getItem('watermark-text') || '')
  const watermarkFontSize = ref(Number(localStorage.getItem('watermark-fontSize') || '14'))
  const watermarkColor = ref(localStorage.getItem('watermark-color') || '#b4b4b4')
  const watermarkOpacity = ref(Number(localStorage.getItem('watermark-opacity') || '0.15'))
  const watermarkRotate = ref(Number(localStorage.getItem('watermark-rotate') || '-20'))
  const watermarkGapX = ref(Number(localStorage.getItem('watermark-gapX') || '200'))
  const watermarkGapY = ref(Number(localStorage.getItem('watermark-gapY') || '120'))
  const enableTransition = ref(true)

  const presetColors = [
    '#0071e3', '#3b82f6', '#06b6d4', '#10b981',
    '#84cc16', '#eab308', '#f97316', '#ef4444',
    '#ec4899', '#a855f7', '#8b5cf6', '#14b8a6',
    '#f43f5e', '#0ea5e9', '#22c55e', '#64748b'
  ]

  function setThemeMode(mode: string) {
    themeMode.value = mode
    localStorage.setItem('theme-mode', mode)
    applyThemeMode()
  }

  function setMenuStyle(style: string) {
    menuStyle.value = style
    localStorage.setItem('menu-style', style)
    applyMenuStyle()
  }

  function setThemeColor(color: string) {
    themeColor.value = color
    localStorage.setItem('theme-color', color)
    applyThemeColor()
  }

  function setLayoutMode(mode: string) {
    layoutMode.value = mode
    localStorage.setItem('layout-mode', mode)
  }

  function setBorderRadius(radius: number) {
    borderRadius.value = radius
    localStorage.setItem('border-radius', String(radius))
    document.documentElement.style.setProperty('--app-radius', radius + 'px')
  }

  /** save=false 仅变更当前内存状态，适合临时布局调整；默认持久化折叠偏好。 */
  function setSidebarCollapsed(collapsed: boolean, save = true) {
    sidebarCollapsed.value = collapsed
    if (save) {
      localStorage.setItem('sidebar-collapsed', String(collapsed))
    }
  }

  function toggleSidebar() {
    sidebarCollapsed.value = !sidebarCollapsed.value
    localStorage.setItem('sidebar-collapsed', String(sidebarCollapsed.value))
  }

  /** 仅 dark 值启用 html.dark，其余值按浅色应用；没有订阅操作系统主题变化。 */
  function applyThemeMode() {
    if (themeMode.value === 'dark') {
      document.documentElement.classList.add('dark')
    } else {
      document.documentElement.classList.remove('dark')
    }
    applyMenuStyle()
    applyThemeColor()
  }

  /**
   * 把「菜单风格」写到 <html data-menu-style="…">。
   * 支持 'auto'（跟随主题，默认）、'light'、'dark'。
   * auto 跟随本 store 的 themeMode；并非读取操作系统 prefers-color-scheme。
   */
  function applyMenuStyle() {
    const effective = menuStyle.value === 'auto'
      ? (themeMode.value === 'dark' ? 'dark' : 'light')
      : menuStyle.value
    document.documentElement.dataset.menuStyle = effective
    applyThemeColor()
  }

  /**
   * 动态应用主题色及全站衍生设计令牌（包括侧栏文字/背景、CTA、Element Plus 色阶与焦点环）。
   * 使得无论是浅色/暗黑模式、还是亮色/暗色侧栏，内部字体颜色均能根据系统定制配置实时动态适配。
   */
  function applyThemeColor() {
    const color = themeColor.value
    const rgb = hexToRgb(color)
    const rgbStr = `${rgb.r}, ${rgb.g}, ${rgb.b}`
    const isDark = themeMode.value === 'dark'
    const isDarkMenu = menuStyle.value === 'dark' || (menuStyle.value === 'auto' && isDark)

    const white = { r: 255, g: 255, b: 255 }
    const black = { r: 0, g: 0, b: 0 }

    const hoverColor = mixColor(rgb, white, 0.12)
    const activeColor = mixColor(rgb, black, 0.15)
    const darkTone = mixColor(rgb, black, 0.22)
    const lightTone = mixColor(rgb, white, 0.35)

    const root = document.documentElement
    root.style.setProperty('--color-primary', color)
    root.style.setProperty('--el-color-primary', color)
    root.style.setProperty('--el-color-primary-rgb', rgbStr)

    // 原型核心设计令牌同步
    root.style.setProperty('--cta', color)
    root.style.setProperty('--cta-hover', hoverColor)
    root.style.setProperty('--cta-active', activeColor)
    root.style.setProperty('--ring', `0 0 0 4px rgba(${rgbStr}, 0.18)`)

    // 浅色 / 暗色整体模式下的文字对比度衍生色
    if (isDark) {
      root.style.setProperty('--cta-dark', lightTone)
      root.style.setProperty('--cta-soft', `rgba(${rgbStr}, 0.20)`)
    } else {
      root.style.setProperty('--cta-dark', darkTone)
      root.style.setProperty('--cta-soft', `rgba(${rgbStr}, 0.10)`)
    }

    // 侧栏内部激活项文字色与背景色：随菜单风格与主题色动态变化
    if (isDarkMenu) {
      root.style.setProperty('--admin-side-active-ink', lightTone)
      root.style.setProperty('--admin-side-active-bg', `rgba(${rgbStr}, 0.22)`)
    } else {
      root.style.setProperty('--admin-side-active-ink', color)
      root.style.setProperty('--admin-side-active-bg', `rgba(${rgbStr}, 0.10)`)
    }

    // Element Plus 阶梯色
    root.style.setProperty('--el-color-primary-light-3', mixColor(rgb, white, 0.3))
    root.style.setProperty('--el-color-primary-light-5', mixColor(rgb, white, 0.5))
    root.style.setProperty('--el-color-primary-light-7', mixColor(rgb, white, 0.7))
    root.style.setProperty('--el-color-primary-light-8', mixColor(rgb, white, 0.8))
    root.style.setProperty('--el-color-primary-light-9', mixColor(rgb, white, 0.9))
    root.style.setProperty('--el-color-primary-dark-2', mixColor(rgb, black, 0.2))
  }

  /** 支持三位/六位十六进制拆分；单通道解析失败用默认蓝色通道兜底，未做完整颜色格式校验。 */
  function hexToRgb(hex: string): { r: number; g: number; b: number } {
    let normalized = hex.replace('#', '').trim()
    if (normalized.length === 3) {
      normalized = normalized.split('').map(c => c + c).join('')
    }
    const r = parseInt(normalized.substring(0, 2), 16)
    const g = parseInt(normalized.substring(2, 4), 16)
    const b = parseInt(normalized.substring(4, 6), 16)
    return {
      r: isNaN(r) ? 0 : r,
      g: isNaN(g) ? 113 : g,
      b: isNaN(b) ? 227 : b
    }
  }

  /** 按限制到 0..1 的权重混色并返回十六进制值，不是对比度或可访问性验算。 */
  function mixColor(c1: { r: number; g: number; b: number }, c2: { r: number; g: number; b: number }, weight: number): string {
    const w = Math.max(0, Math.min(1, weight))
    const r = Math.round(c1.r * (1 - w) + c2.r * w)
    const g = Math.round(c1.g * (1 - w) + c2.g * w)
    const b = Math.round(c1.b * (1 - w) + c2.b * w)
    return `#${r.toString(16).padStart(2, '0')}${g.toString(16).padStart(2, '0')}${b.toString(16).padStart(2, '0')}`
  }

  /** 仅更新显式提供的水印字段并持久化，省略字段保留当前值。 */
  function setWatermarkConfig(config: WatermarkConfig) {
    if (config.text !== undefined) {
      watermarkText.value = config.text
      localStorage.setItem('watermark-text', config.text)
    }
    if (config.fontSize !== undefined) {
      watermarkFontSize.value = config.fontSize
      localStorage.setItem('watermark-fontSize', String(config.fontSize))
    }
    if (config.color !== undefined) {
      watermarkColor.value = config.color
      localStorage.setItem('watermark-color', config.color)
    }
    if (config.opacity !== undefined) {
      watermarkOpacity.value = config.opacity
      localStorage.setItem('watermark-opacity', String(config.opacity))
    }
    if (config.rotate !== undefined) {
      watermarkRotate.value = config.rotate
      localStorage.setItem('watermark-rotate', String(config.rotate))
    }
    if (config.gapX !== undefined) {
      watermarkGapX.value = config.gapX
      localStorage.setItem('watermark-gapX', String(config.gapX))
    }
    if (config.gapY !== undefined) {
      watermarkGapY.value = config.gapY
      localStorage.setItem('watermark-gapY', String(config.gapY))
    }
  }

  /** 将已读取的本地偏好应用到根元素类名、data 属性和 CSS 变量；不请求平台参数接口。 */
  function initSettings() {
    applyThemeMode()
    applyThemeColor()
    applyMenuStyle()
    document.documentElement.style.setProperty('--app-radius', borderRadius.value + 'px')
  }

  return {
    systemName, systemLogo, copyright,
    themeMode, menuStyle, themeColor, layoutMode, borderRadius,
    sidebarCollapsed, showTagsView, showBreadcrumb, showFooter,
    showWatermark, watermarkText, watermarkFontSize, watermarkColor,
    watermarkOpacity, watermarkRotate, watermarkGapX, watermarkGapY,
    enableTransition, presetColors,
    setThemeMode, setMenuStyle, setThemeColor, setLayoutMode,
    setBorderRadius, toggleSidebar, setSidebarCollapsed, initSettings,
    applyThemeMode, applyThemeColor, applyMenuStyle, setWatermarkConfig
  }
})
