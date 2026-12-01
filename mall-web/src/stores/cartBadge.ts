/**
 * 购物车导航角标 UI 状态 Store
 * 独立维护顶栏购物车数量与加购瞬间的微动效状态，避免非购物车页面重度依赖完整购物车业务数据
 */
import { defineStore } from 'pinia'
import { ref } from 'vue'

/** 购物车角标计数与动画状态 Store */
export const useCartBadgeStore = defineStore('cartBadge', () => {
  /** 购物车角标显示数量 */
  const count = ref(0)
  /** 是否处于加购弹跳高亮动画状态 */
  const bumped = ref(false)
  /** 控制动画自动复位的定时器句柄 */
  let timer: ReturnType<typeof setTimeout> | null = null

  /**
   * 触发一次购物车角标弹跳动画（450ms 后自动复位）
   */
  function triggerBump() {
    bumped.value = true
    if (timer) clearTimeout(timer)
    timer = setTimeout(() => {
      bumped.value = false
    }, 450)
  }

  /**
   * 直接设置购物车角标数量（保底不小于 0）
   * @param n 目标数量
   */
  function setCount(n: number) {
    count.value = Math.max(0, n)
  }

  /**
   * 增量修改购物车角标数量并触发弹跳动画
   * @param delta 数量增量，默认为 1
   */
  function bump(delta = 1) {
    count.value = Math.max(0, count.value + delta)
    triggerBump()
  }

  return { count, bumped, setCount, bump, triggerBump }
})
