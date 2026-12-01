/**
 * @module api/domains/account/account.api
 * 用户账户与收货地址领域 API，提供个人资料查询更新及收货地址增删改查接口。
 */
import { httpClient } from '@/api/http/client'
import type {
  CreateAddressInput,
  UpdateAddressInput,
  UpdateProfileInput,
  UserAddress,
  UserProfile,
} from './account.types'

/** 收货地址接口基础路径 */
const ADDRESSES = '/users/me/addresses'

/**
 * 获取当前登录用户的个人资料。
 *
 * @param signal 可选请求取消信号
 * @returns 用户资料 Promise
 */
export function getProfile(signal?: AbortSignal) {
  return httpClient.get<UserProfile, UserProfile>('/users/me', {
    signal,
    authMode: 'required',
  })
}

/**
 * 更新当前登录用户的个人资料（如昵称，带乐观锁版本号）。
 *
 * @param input 资料更新请求参数
 * @returns 更新后的用户资料 Promise
 */
export function updateProfile(input: UpdateProfileInput) {
  return httpClient.patch<UserProfile, UserProfile>('/users/me', input, {
    authMode: 'required',
  })
}

/**
 * 查询当前登录用户的全部收货地址列表。
 *
 * @param signal 可选请求取消信号
 * @returns 收货地址数组 Promise
 */
export function listAddresses(signal?: AbortSignal) {
  return httpClient.get<UserAddress[], UserAddress[]>(ADDRESSES, {
    signal,
    authMode: 'required',
  })
}

/**
 * 新增一条收货地址。
 *
 * @param input 新增收货地址表单数据
 * @returns 新建的收货地址详情 Promise
 */
export function createAddress(input: CreateAddressInput) {
  return httpClient.post<UserAddress, UserAddress>(ADDRESSES, input, {
    authMode: 'required',
  })
}

/**
 * 更新指定的收货地址信息。
 *
 * @param addressId 收货地址 ID
 * @param input 待更新的地址字段
 * @returns 更新后的收货地址详情 Promise
 */
export function updateAddress(addressId: string, input: UpdateAddressInput) {
  return httpClient.patch<UserAddress, UserAddress>(
    `${ADDRESSES}/${encodeURIComponent(addressId)}`,
    input,
    { authMode: 'required' },
  )
}

/**
 * 将指定收货地址设置为默认收货地址。
 *
 * @param addressId 收货地址 ID
 * @returns 更新后的收货地址详情 Promise
 */
export function setDefaultAddress(addressId: string) {
  return httpClient.patch<UserAddress, UserAddress>(
    `${ADDRESSES}/${encodeURIComponent(addressId)}/default`,
    undefined,
    { authMode: 'required' },
  )
}

/**
 * 删除指定的收货地址。
 *
 * @param addressId 收货地址 ID
 * @returns 无返回值 Promise
 */
export async function removeAddress(addressId: string) {
  await httpClient.delete<void, void>(`${ADDRESSES}/${encodeURIComponent(addressId)}`, {
    authMode: 'required',
  })
}

/**
 * 保存收货地址（存在 `id` 时执行更新，否则执行新增），并返回最新地址列表。
 *
 * @deprecated Use createAddress / updateAddress.
 * @param input 地址表单数据（可选附带待更新的地址 ID）
 * @returns 操作完成后的完整收货地址列表 Promise
 */
export async function saveAddress(
  input: CreateAddressInput & { id?: string },
): Promise<UserAddress[]> {
  if (input.id) {
    const { id, isDefault: _ignored, ...rest } = input as CreateAddressInput & {
      id: string
      isDefault?: boolean
    }
    await updateAddress(id, rest)
  } else {
    await createAddress(input)
  }
  return listAddresses()
}
