<script setup lang="ts">
import { onMounted, onUnmounted, watch } from 'vue'
import { useUserStore } from '@/stores/user'
import { useSettingsStore } from '@/stores/settings'

const userStore = useUserStore()
const settingsStore = useSettingsStore()

let watermarkTimer: ReturnType<typeof setInterval> | null = null

function hexToRgba(hex: string, opacity: number): string {
  const normalized = hex.replace('#', '')
  const r = parseInt(normalized.substring(0, 2), 16)
  const g = parseInt(normalized.substring(2, 4), 16)
  const b = parseInt(normalized.substring(4, 6), 16)
  return `rgba(${r}, ${g}, ${b}, ${opacity})`
}

function removeWatermark(): void {
  const el = document.getElementById('app-watermark')
  if (el) el.remove()
  if (watermarkTimer) {
    clearInterval(watermarkTimer)
    watermarkTimer = null
  }
}

function getWatermarkContent(): string {
  if (settingsStore.watermarkText) {
    return settingsStore.watermarkText
  }
  return userStore.realName || userStore.username || '用户'
}

function createWatermark(): void {
  removeWatermark()

  if (!settingsStore.showWatermark) return

  const text = getWatermarkContent()
  const fontSize = settingsStore.watermarkFontSize
  const color = settingsStore.watermarkColor
  const opacity = settingsStore.watermarkOpacity
  const rotate = settingsStore.watermarkRotate
  const gapX = settingsStore.watermarkGapX
  const gapY = settingsStore.watermarkGapY

  const canvas = document.createElement('canvas')
  canvas.width = gapX
  canvas.height = gapY
  const ctx = canvas.getContext('2d')!
  ctx.rotate(rotate * Math.PI / 180)
  ctx.font = `${fontSize}px system-ui, -apple-system, sans-serif`
  ctx.fillStyle = hexToRgba(color, opacity)
  ctx.textAlign = 'center'
  ctx.textBaseline = 'middle'

  const centerX = gapX / 2
  const centerY = gapY / 2
  ctx.fillText(text, centerX, centerY)

  const div = document.createElement('div')
  div.id = 'app-watermark'
  div.style.cssText = `
    position: fixed; top: 0; left: 0; right: 0; bottom: 0;
    pointer-events: none; z-index: 9999;
    background: url(${canvas.toDataURL()}) repeat;
  `
  document.body.appendChild(div)

  watermarkTimer = setInterval(() => {
    const existing = document.getElementById('app-watermark')
    if (!existing) {
      clearInterval(watermarkTimer!)
      watermarkTimer = null
      createWatermark()
    }
  }, 3000)
}

watch(
  () => [
    settingsStore.showWatermark,
    settingsStore.watermarkText,
    settingsStore.watermarkFontSize,
    settingsStore.watermarkColor,
    settingsStore.watermarkOpacity,
    settingsStore.watermarkRotate,
    settingsStore.watermarkGapX,
    settingsStore.watermarkGapY
  ],
  () => {
    if (settingsStore.showWatermark) {
      createWatermark()
    } else {
      removeWatermark()
    }
  }
)

onMounted(() => {
  createWatermark()
})

onUnmounted(() => {
  removeWatermark()
})
</script>

<template>
  <div></div>
</template>
