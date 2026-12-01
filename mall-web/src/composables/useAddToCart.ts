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

/** 复用商品卡片/详情的加购流程，返回进行中商品 ID 和成功标记；真实可售性仍由购物车接口校验。 */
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

  /** 缺省 SKU 时读详情挑选有库存提示的在售项；找不到则提示进入详情，避免凭商品 ID 猜规格。 */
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

  /** 已明确规格时直接提交；silent 仅控制成功提示，失败仍展示错误或引导登录。 */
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
