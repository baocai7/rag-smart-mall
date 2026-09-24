import { httpClient } from '@/api/http/client'
import type {
  CreateAddressInput,
  UpdateAddressInput,
  UpdateProfileInput,
  UserAddress,
  UserProfile,
} from './account.types'

const ADDRESSES = '/users/me/addresses'

export function getProfile(signal?: AbortSignal) {
  return httpClient.get<UserProfile, UserProfile>('/users/me', {
    signal,
    authMode: 'required',
  })
}

export function updateProfile(input: UpdateProfileInput) {
  return httpClient.patch<UserProfile, UserProfile>('/users/me', input, {
    authMode: 'required',
  })
}

export function listAddresses(signal?: AbortSignal) {
  return httpClient.get<UserAddress[], UserAddress[]>(ADDRESSES, {
    signal,
    authMode: 'required',
  })
}

export function createAddress(input: CreateAddressInput) {
  return httpClient.post<UserAddress, UserAddress>(ADDRESSES, input, {
    authMode: 'required',
  })
}

export function updateAddress(addressId: string, input: UpdateAddressInput) {
  return httpClient.patch<UserAddress, UserAddress>(
    `${ADDRESSES}/${encodeURIComponent(addressId)}`,
    input,
    { authMode: 'required' },
  )
}

export function setDefaultAddress(addressId: string) {
  return httpClient.patch<UserAddress, UserAddress>(
    `${ADDRESSES}/${encodeURIComponent(addressId)}/default`,
    undefined,
    { authMode: 'required' },
  )
}

export async function removeAddress(addressId: string) {
  await httpClient.delete<void, void>(`${ADDRESSES}/${encodeURIComponent(addressId)}`, {
    authMode: 'required',
  })
}

/** @deprecated Use createAddress / updateAddress. */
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
