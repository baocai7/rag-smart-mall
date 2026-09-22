import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { cartApi } from '@/api/commerce'
import type { CartLine } from '@/types/commerce'
import { useAuthStore } from '@/stores/auth'
import { useCartBadgeStore } from '@/stores/cartBadge'
import { guestMergeNoteCopy, persistGuestMergeNote, readGuestMergeNote } from '@/utils/cart'

export const useCartStore = defineStore('cart', () => {
  const lines = ref<CartLine[]>([])
  const loading = ref(false)
  let pendingMergeNote = ''
  let capturedGuestCart = false

  const selectedLines = computed(() => lines.value.filter((l) => l.selected && !l.issue))
  const selectedCount = computed(() =>
    selectedLines.value.reduce((s, l) => s + l.quantity, 0),
  )
  const estimateAmount = computed(() =>
    selectedLines.value
      .reduce((s, l) => s + Number(l.unitPrice) * l.quantity, 0)
      .toFixed(2),
  )
  const totalQty = computed(() => lines.value.reduce((s, l) => s + l.quantity, 0))

  function userId() {
    const auth = useAuthStore()
    return auth.user?.id || null
  }

  function syncBadge() {
    useCartBadgeStore().setCount(totalQty.value)
  }

  async function load() {
    loading.value = true
    try {
      lines.value = await cartApi.list(userId())
      syncBadge()
    } finally {
      loading.value = false
    }
  }

  async function add(productId: string, skuId: string, quantity: number) {
    lines.value = await cartApi.add(userId(), { productId, skuId, quantity })
    syncBadge()
  }

  async function updateQty(lineId: string, quantity: number) {
    lines.value = await cartApi.update(userId(), lineId, { quantity })
    syncBadge()
  }

  async function toggleSelect(lineId: string, selected: boolean) {
    lines.value = await cartApi.update(userId(), lineId, { selected })
  }

  async function selectAll(selected: boolean) {
    lines.value = await cartApi.selectAll(userId(), selected)
  }

  /** For buy-now: only the target SKU stays selected for checkout. */
  async function selectOnlySku(skuId: string) {
    const target = lines.value.find((line) => line.skuId === skuId && !line.issue)
    if (!target) return false
    for (const line of [...lines.value]) {
      const want = line.id === target.id
      if (line.selected !== want) {
        lines.value = await cartApi.update(userId(), line.id, { selected: want })
      }
    }
    return true
  }

  async function remove(lineId: string) {
    lines.value = await cartApi.remove(userId(), lineId)
    syncBadge()
  }

  async function captureGuestMergeNote() {
    pendingMergeNote = ''
    capturedGuestCart = true
    if (useAuthStore().isLoggedIn) return
    const guest = await cartApi.list(null)
    pendingMergeNote = guestMergeNoteCopy(guest.filter((line) => !line.issue).map((line) => line.title))
  }

  function readMergeNote() {
    return readGuestMergeNote()
  }

  async function mergeGuestIfNeeded() {
    const auth = useAuthStore()
    if (!auth.user?.id) return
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
