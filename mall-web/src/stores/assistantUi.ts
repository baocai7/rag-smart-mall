import { defineStore } from 'pinia'

export const useAssistantUiStore = defineStore('assistantUi', {
  state: () => ({
    drawerOpen: false,
    productId: undefined as string | undefined,
    draftQuestion: '' as string,
  }),
  actions: {
    openDrawer(opts?: { productId?: string; question?: string }) {
      this.productId = opts?.productId
      this.draftQuestion = opts?.question || ''
      this.drawerOpen = true
    },
    closeDrawer() {
      this.drawerOpen = false
    },
  },
})
