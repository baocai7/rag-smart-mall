/**
 * 购物车业务状态 Store
 * 负责维护购物车商品行列表、已选商品统计与预估金额，并封装增删改查、全选、立即购买单选及游客购物车合并逻辑
 */
import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { runtimeConfig } from '@/app/runtime-config'
import { cartApi } from '@/api/commerce'
import type { CartLine } from '@/types/commerce'
import { useAuthStore } from '@/stores/auth'
import { useCartBadgeStore } from '@/stores/cartBadge'
import { guestMergeNoteCopy, persistGuestMergeNote, readGuestMergeNote } from '@/utils/cart'

/** 购物车状态管理 Store */
export const useCartStore = defineStore('cart', () => {
  /** 购物车明细行列表 */
  const lines = ref<CartLine[]>([])
  /** 购物车列表是否正在加载 */
  const loading = ref(false)
  /** 登录前暂存的游客购物车合并提示文案 */
  let pendingMergeNote = ''
  /** 标记是否已在登录前捕获过游客购物车状态 */
  let capturedGuestCart = false

  /** 当前已勾选且状态正常的有效购物车商品行 */
  const selectedLines = computed(() => lines.value.filter((l) => l.selected && !l.issue))

  /** 当前已勾选有效商品的总件数 */
  const selectedCount = computed(() =>
    selectedLines.value.reduce((s, l) => s + l.quantity, 0),
  )

  /** 当前已勾选有效商品的预估总金额（保留两位小数字符串） */
  const estimateAmount = computed(() =>
    selectedLines.value
      .reduce((s, l) => s + Number(l.unitPrice) * l.quantity, 0)
      .toFixed(2),
  )

  /** 购物车中全部商品的总数量（用于导航角标展示） */
  const totalQty = computed(() => lines.value.reduce((s, l) => s + l.quantity, 0))

  /**
   * 获取当前登录用户 ID（游客状态下返回 `null`）
   */
  function userId() {
    const auth = useAuthStore()
    return auth.user?.id || null
  }

  /**
   * 判断当前配置是否要求先登录才能读写购物车（真实购物车接口模式下未登录需拦截）
   */
  function requiresLogin() {
    return runtimeConfig.VITE_USE_REAL_CART_API && !useAuthStore().isLoggedIn
  }

  /**
   * 将最新购物车总件数同步到顶栏角标 Store
   * @param triggerAnimation 是否触发角标弹跳动画（如加购成功时）
   */
  function syncBadge(triggerAnimation = false) {
    const badgeStore = useCartBadgeStore()
    badgeStore.setCount(totalQty.value)
    if (triggerAnimation) {
      badgeStore.triggerBump()
    }
  }

  /**
   * 拉取并刷新当前用户的购物车列表
   * 若处于需登录但未登录状态，则清空本地列表并归零角标
   */
  async function load() {
    loading.value = true
    try {
      if (requiresLogin()) {
        lines.value = []
        syncBadge()
        return
      }
      lines.value = await cartApi.list(userId())
      syncBadge()
    } finally {
      loading.value = false
    }
  }

  /**
   * 向购物车添加指定商品 SKU，并在成功后触发角标弹跳反馈
   * @param productId 商品 SPU ID
   * @param skuId 商品 SKU ID
   * @param quantity 加购数量
   */
  async function add(productId: string, skuId: string, quantity: number) {
    if (requiresLogin()) {
      throw new Error('请先登录后再加入购物车')
    }
    lines.value = await cartApi.add(userId(), { productId, skuId, quantity })
    syncBadge(true)
  }

  /**
   * 修改购物车中指定 SKU 的购买数量并同步角标
   * @param skuId 商品 SKU ID
   * @param quantity 目标数量
   */
  async function updateQty(skuId: string, quantity: number) {
    lines.value = await cartApi.update(userId(), skuId, { quantity })
    syncBadge()
  }

  /**
   * 切换购物车中单个 SKU 的勾选状态
   * @param skuId 商品 SKU ID
   * @param selected 是否勾选
   */
  async function toggleSelect(skuId: string, selected: boolean) {
    lines.value = await cartApi.update(userId(), skuId, { selected })
  }

  /**
   * 全选或取消全选购物车中的所有商品
   * @param selected 是否全选
   */
  async function selectAll(selected: boolean) {
    lines.value = await cartApi.selectAll(userId(), selected)
  }

  /**
   * 仅保留指定 SKU 为勾选状态（用于“立即购买”场景，避免带上购物车内其他商品结算）
   * @param skuId 需要单独结算的目标 SKU ID
   * @returns 目标 SKU 是否有效且处理成功
   */
  /** For buy-now: only the target SKU stays selected for checkout. */
  async function selectOnlySku(skuId: string) {
    const target = lines.value.find((line) => line.skuId === skuId && !line.issue)
    if (!target) return false
    for (const line of [...lines.value]) {
      const want = line.skuId === target.skuId
      if (line.selected !== want) {
        lines.value = await cartApi.update(userId(), line.skuId, { selected: want })
      }
    }
    return true
  }

  /**
   * 从购物车移除指定 SKU 并同步角标
   * @param skuId 商品 SKU ID
   */
  async function remove(skuId: string) {
    lines.value = await cartApi.remove(userId(), skuId)
    syncBadge()
  }

  /**
   * 在触发登录动作前捕获游客购物车中的有效商品，生成待展示的合并提示文案
   */
  async function captureGuestMergeNote() {
    pendingMergeNote = ''
    capturedGuestCart = true
    if (useAuthStore().isLoggedIn || runtimeConfig.VITE_USE_REAL_CART_API) return
    const guest = await cartApi.list(null)
    pendingMergeNote = guestMergeNoteCopy(guest.filter((line) => !line.issue).map((line) => line.title))
  }

  /**
   * 读取已持久化的游客购物车合并提示文案
   */
  function readMergeNote() {
    return readGuestMergeNote()
  }

  /**
   * 用户登录后将本地游客购物车合并至已登录账户（仅 Mock 模式执行）
   * 若登录前捕获过合并提示文案，则同步持久化以便在购物车页展示通知
   */
  async function mergeGuestIfNeeded() {
    const auth = useAuthStore()
    if (!auth.user?.id) return
    if (runtimeConfig.VITE_USE_REAL_CART_API) {
      // Backend guest merge is P1; skip without clearing a logged-in cart.
      return
    }
    lines.value = await cartApi.mergeGuest(auth.user.id)
    syncBadge()
    if (capturedGuestCart) {
      persistGuestMergeNote(pendingMergeNote)
      pendingMergeNote = ''
      capturedGuestCart = false
    }
  }

  return {
    lines,
    loading,
    selectedLines,
    selectedCount,
    estimateAmount,
    totalQty,
    load,
    add,
    updateQty,
    toggleSelect,
    selectAll,
    selectOnlySku,
    remove,
    captureGuestMergeNote,
    readMergeNote,
    mergeGuestIfNeeded,
  }
})
