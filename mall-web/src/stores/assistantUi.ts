/**
 * AI 导购悬浮抽屉 UI 状态 Store
 * 管理全局 AI 助手抽屉的开关状态、当前关联商品上下文及预设提问草稿
 */
import { defineStore } from 'pinia'

/** AI 导购抽屉交互状态 Store */
export const useAssistantUiStore = defineStore('assistantUi', {
  /**
   * 初始化抽屉状态
   * @returns 抽屉开关、商品 ID 与默认提问内容
   */
  state: () => ({
    /** AI 导购抽屉是否打开 */
    drawerOpen: false,
    /** 当前触发导购关联的商品 ID（可选） */
    productId: undefined as string | undefined,
    /** 预填进输入框的引导问题文本 */
    draftQuestion: '' as string,
  }),
  actions: {
    /**
     * 打开 AI 导购抽屉并可选注入商品上下文或预设问题
     * @param opts 可选上下文参数（productId：关联商品 ID；question：预填提问文案）
     */
    openDrawer(opts?: { productId?: string; question?: string }) {
      this.productId = opts?.productId
      this.draftQuestion = opts?.question || ''
      this.drawerOpen = true
    },
    /**
     * 关闭 AI 导购抽屉
     */
    closeDrawer() {
      this.drawerOpen = false
    },
  },
})
