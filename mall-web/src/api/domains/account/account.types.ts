/**
 * @module api/domains/account/account.types
 * 用户账户与收货地址领域的类型定义。
 */
export type {
  Address,
  AddressSnapshot,
  CreateAddressInput,
  UpdateAddressInput,
  UserAddress,
} from '@/types/commerce'

/** 当前登录用户个人资料 DTO */
export type UserProfile = {
  /** 用户唯一标识 */
  id: string
  /** 登录账号名 */
  username: string
  /** 用户显示昵称 */
  nickname: string
  /** 脱敏后的手机号 */
  mobileMasked: string
  /** 账户状态 */
  status: string
  /** 乐观锁版本号 */
  version: number
}

/** 更新用户个人资料请求参数 */
export type UpdateProfileInput = {
  /** 新昵称 */
  nickname: string
  /** 乐观锁版本号 */
  version: number
}
