/**
 * @module api/support
 * 客服工单与常见问题（FAQ）管理 API 入口。
 * 当前统一转发自演示数据库层（`@/mocks/support-db`）。
 */
export {
  listConsultTickets,
  listFaqs,
  saveFaq,
  transitionFaq,
  resetSupportDemo,
} from '@/mocks/support-db'
