import { defineStore } from 'pinia'
import { ref } from 'vue'

export const useCartBadgeStore = defineStore('cartBadge', () => {
  const count = ref(0)

  function setCount(n: number) {
    count.value = Math.max(0, n)
  }

  function bump(delta = 1) {
    count.value = Math.max(0, count.value + delta)
  }

  return { count, setCount, bump }
})
