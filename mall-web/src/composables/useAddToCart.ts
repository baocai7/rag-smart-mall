import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { fetchProductDetail } from '@/api/domains/catalog/catalog.api'
import { notify } from '@/app/notify'
import { runtimeConfig } from '@/app/runtime-config'
import { useAuthStore } from '@/stores/auth'
import { useCartStore } from '@/stores/cart'
import type { ProductSummary } from '@/types/catalog'

type AddSkuOptions = {
  title?: string
  silent?: boolean
}

export function useAddToCart() {
  const cart = useCartStore()
  const auth = useAuthStore()
  const route = useRoute()
  const router = useRouter()
  const addingId = ref<string | null>(null)

  function redirectLoginIfNeeded(error: unknown) {
    const message = error instanceof Error ? error.message : ''
    if (
      runtimeConfig.VITE_USE_REAL_CART_API &&
      !auth.isLoggedIn &&
      (message.includes('登录') || message.includes('login'))
    ) {
      void router.push({ path: '/login', query: { returnUrl: route.fullPath } })
      return true
    }
    return false
  }

  async function addProduct(product: ProductSummary, quantity = 1) {
    addingId.value = product.id
    try {
      let skuId = product.defaultSkuId
      if (!skuId) {
        const detail = await fetchProductDetail(product.id)
        skuId = detail?.skus.find((sku) => sku.onSale && sku.stockHint > 0)?.id
      }
      if (!skuId) {
        notify.warning('暂无可加购规格，请进入详情选择')
        return false
      }
      await cart.add(product.id, skuId, quantity)
      notify.success(`已加入购物车：${product.title}`)
      return true
    } catch (error) {
      if (!redirectLoginIfNeeded(error)) {
        notify.error(error instanceof Error ? error.message : '加购失败')
      }
      return false
    } finally {
      addingId.value = null
    }
  }

  async function addSku(productId: string, skuId: string, quantity: number, options?: string | AddSkuOptions) {
    const opts: AddSkuOptions =
      typeof options === 'string' || options === undefined ? { title: options } : options
    addingId.value = productId
    try {
      await cart.add(productId, skuId, quantity)
      if (!opts.silent) {
        notify.success(opts.title ? `已加入购物车：${opts.title}` : '已加入购物车')
      }
      return true
    } catch (error) {
      if (!redirectLoginIfNeeded(error)) {
        notify.error(error instanceof Error ? error.message : '加购失败')
      }
      return false
    } finally {
      addingId.value = null
    }
  }

  return { addingId, addProduct, addSku }
}
