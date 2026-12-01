/**
 * @module api/commerce
 * 交易域统一门面 API，聚合购物车、收货地址与订单相关领域接口，
 * 为前端业务层提供兼容的调用签名（内部委托给各 domain API 实现）。
 */
import * as accountDomain from '@/api/domains/account/account.api'
import * as cartDomain from '@/api/domains/cart/cart.api'
import * as orderDomain from '@/api/domains/order/order.api'
import type {
  CartLine,
  CheckoutPreview,
  CreateAddressInput,
  CreateOrderPayload,
  Order,
  OrderStatus,
  UserAddress,
} from '@/types/commerce'

/**
 * 规范化购物车关联的用户标识。
 *
 * @param authUserId 当前登录用户 ID（未登录时可能为 undefined 或 null）
 * @returns 有效用户 ID 字符串，未登录时返回 `null`
 */
export function cartUserId(authUserId: string | undefined | null) {
  return authUserId || null
}

/**
 * 购物车接口门面，内部转发至 `cartDomain` 领域模块。
 */
export const cartApi = {
  /**
   * 获取当前用户（或游客）的购物车明细列表。
   *
   * @param _userId 预留用户 ID 参数（兼容旧签名，实际由认证上下文决定）
   * @returns 购物车商品行列表 Promise
   */
  list: (_userId: string | null) => cartDomain.listCart(),
  /**
   * 向购物车添加商品。
   *
   * @param _userId 预留用户 ID 参数
   * @param payload 加购参数，包含商品 ID、SKU ID 与购买数量
   * @returns 更新后的购物车数据 Promise
   */
  add: (
    _userId: string | null,
    payload: { productId: string; skuId: string; quantity: number },
  ) => cartDomain.addCartItem(payload),
  /**
   * 更新购物车中指定 SKU 的数量或选中状态。
   *
   * @param _userId 预留用户 ID 参数
   * @param skuId 目标 SKU ID
   * @param patch 需要更新的字段（数量或选中状态）
   * @returns 更新后的购物车数据 Promise
   */
  update: (
    _userId: string | null,
    skuId: string,
    patch: { quantity?: number; selected?: boolean },
  ) => cartDomain.updateCartLine(skuId, patch),
  /**
   * 从购物车中移除指定 SKU。
   *
   * @param _userId 预留用户 ID 参数
   * @param skuId 目标 SKU ID
   * @returns 删除后的购物车数据 Promise
   */
  remove: (_userId: string | null, skuId: string) => cartDomain.removeCartLine(skuId),
  /**
   * 全选或取消全选购物车中的所有商品。
   *
   * @param _userId 预留用户 ID 参数
   * @param selected 是否全选
   * @returns 更新后的购物车数据 Promise
   */
  selectAll: (_userId: string | null, selected: boolean) => cartDomain.selectAllCart(selected),
  /**
   * 委托领域 API 处理游客合并：Mock 模式提交合并，真实购物车模式只重读登录购物车。
   *
   * @param _userId 预留用户 ID 参数
   * @returns 合并后的购物车数据 Promise
   */
  mergeGuest: (_userId: string) => cartDomain.mergeGuestCart(),
}

/**
 * 收货地址接口门面，内部转发至 `accountDomain` 领域模块。
 */
export const addressApi = {
  /**
   * 查询当前用户的全部收货地址。
   *
   * @param _userId 预留用户 ID 参数
   * @returns 收货地址列表 Promise
   */
  list: (_userId: string) => accountDomain.listAddresses(),
  /**
   * 新增一条收货地址。
   *
   * @param _userId 预留用户 ID 参数
   * @param input 新增地址表单参数
   * @returns 创建成功的收货地址 Promise
   */
  create: (_userId: string, input: CreateAddressInput) => accountDomain.createAddress(input),
  /**
   * 修改指定收货地址信息（不含默认状态变更）。
   *
   * @param _userId 预留用户 ID 参数
   * @param id 地址 ID
   * @param input 更新后的地址字段
   * @returns 更新后的收货地址 Promise
   */
  update: (_userId: string, id: string, input: Omit<CreateAddressInput, 'isDefault'>) =>
    accountDomain.updateAddress(id, input),
  /**
   * 将指定收货地址设为默认地址。
   *
   * @param _userId 预留用户 ID 参数
   * @param id 目标地址 ID
   * @returns 更新后的单个地址对象 Promise
   */
  setDefault: (_userId: string, id: string) => accountDomain.setDefaultAddress(id),
  /**
   * 删除指定收货地址。
   *
   * @param _userId 预留用户 ID 参数
   * @param id 目标地址 ID
   * @returns 删除结果 Promise
   */
  remove: (_userId: string, id: string) => accountDomain.removeAddress(id),
}

/**
 * 订单接口门面，内部转发至 `orderDomain` 领域模块。
 */
export const orderApi = {
  /**
   * 根据收货地址预计算结算单金额、运费与商品清单。
   *
   * @param _userId 预留用户 ID 参数
   * @param addressId 选中的收货地址 ID
   * @returns 结算预览数据 Promise
   */
  preview: (_userId: string, addressId: string) => orderDomain.previewCheckout(addressId),
  /**
   * 提交创建订单。
   *
   * @param _userId 预留用户 ID 参数
   * @param payload 下单请求体（地址、备注等）
   * @returns 新建订单详情 Promise
   */
  create: (_userId: string, payload: CreateOrderPayload) => orderDomain.createOrder(payload),
  /**
   * 模拟订单支付（演示环境专用）。
   *
   * @param _userId 预留用户 ID 参数
   * @param orderId 订单 ID
   * @param succeed 是否模拟支付成功，默认由下游控制
   * @returns 更新后的订单详情 Promise
   */
  mockPay: (_userId: string, orderId: string, succeed?: boolean) =>
    orderDomain.mockPayOrder(orderId, succeed),
  /**
   * 取消指定订单。
   *
   * @param _userId 预留用户 ID 参数
   * @param orderId 订单 ID
   * @returns 更新后的订单详情 Promise
   */
  cancel: (_userId: string, orderId: string) => orderDomain.cancelOrder(orderId),
  /**
   * 确认收货。
   *
   * @param _userId 预留用户 ID 参数
   * @param orderId 订单 ID
   * @returns 更新后的订单详情 Promise
   */
  confirm: (_userId: string, orderId: string) => orderDomain.confirmOrder(orderId),
  /**
   * 模拟订单发货（演示环境快捷推进订单状态）。
   *
   * @param _userId 预留用户 ID 参数
   * @param orderId 订单 ID
   * @returns 更新后的订单详情 Promise
   */
  shipDemo: (_userId: string, orderId: string) => orderDomain.shipOrderDemo(orderId),
  /**
   * 分状态查询当前用户的订单列表。
   *
   * @param _userId 预留用户 ID 参数
   * @param status 订单状态筛选条件，可选 `'ALL'` 或具体订单状态
   * @returns 订单列表 Promise
   */
  list: (_userId: string, status?: OrderStatus | 'ALL') => orderDomain.listOrders(status),
  /**
   * 获取单个订单的详细信息。
   *
   * @param _userId 预留用户 ID 参数
   * @param orderId 订单 ID
   * @returns 订单详情 Promise
   */
  get: (_userId: string, orderId: string) => orderDomain.getOrder(orderId),
}

export type { CartLine, CheckoutPreview, Order, OrderStatus, UserAddress }
