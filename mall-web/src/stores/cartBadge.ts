import { defineStore } from 'pinia'
import { ref } from 'vue'

export const useCartBadgeStore = defineStore('cartBadge', () => {
  const count = ref(0)
  const bumped = ref(false)
  let timer: ReturnType<typeof setTimeout> | null = null

  function triggerBump() {
    bumped.value = true
    if (timer) clearTimeout(timer)
    timer = setTimeout(() => {
      bumped.value = false
    }, 450)
  }

  function setCount(n: number) {
    count.value = Math.max(0, n)
  }

  function bump(delta = 1) {
    count.value = Math.max(0, count.value + delta)
    triggerBump()
  }

  return { count, bumped, setCount, bump, triggerBump }
})
