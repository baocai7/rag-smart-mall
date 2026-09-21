export const RouteName = {
  Login: 'login',
  Register: 'register',
  Home: 'home',
  Category: 'category',
  Search: 'search',
  ProductDetail: 'product-detail',
  Cart: 'cart',
  Checkout: 'checkout',
  PayResult: 'pay-result',
  Orders: 'orders',
  OrderDetail: 'order-detail',
  AfterSale: 'after-sale',
  Assistant: 'assistant',
  Account: 'account',
  Addresses: 'addresses',
  Sessions: 'account-sessions',
  Privacy: 'account-privacy',
  NotFound: 'not-found',
} as const

export type RouteNameValue = (typeof RouteName)[keyof typeof RouteName]
