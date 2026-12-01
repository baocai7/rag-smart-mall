/**
 * 商城前台路由名称常量枚举
 * 集中管理所有具名路由标识，避免路由跳转时硬编码字符串
 */
export const RouteName = {
  /** 登录页 */
  Login: 'login',
  /** 注册页 */
  Register: 'register',
  /** 商城首页 */
  Home: 'home',
  /** 分类商品页 */
  Category: 'category',
  /** 商品搜索页 */
  Search: 'search',
  /** 商品详情页 */
  ProductDetail: 'product-detail',
  /** 购物车页 */
  Cart: 'cart',
  /** 结算确认页 */
  Checkout: 'checkout',
  /** 支付结果页 */
  PayResult: 'pay-result',
  /** 我的订单列表页 */
  Orders: 'orders',
  /** 订单详情页 */
  OrderDetail: 'order-detail',
  /** 售后服务页 */
  AfterSale: 'after-sale',
  /** 智能导购助手页 */
  Assistant: 'assistant',
  /** 个人中心首页 */
  Account: 'account',
  /** 收货地址管理页 */
  Addresses: 'addresses',
  /** AI 助手会话历史页 */
  Sessions: 'account-sessions',
  /** 隐私设置页 */
  Privacy: 'account-privacy',
  /** 404 未找到兜底页 */
  NotFound: 'not-found',
} as const

/** 商城路由名称联合类型 */
export type RouteNameValue = (typeof RouteName)[keyof typeof RouteName]
