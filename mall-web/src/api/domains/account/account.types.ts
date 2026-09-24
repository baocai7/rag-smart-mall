export type {
  Address,
  AddressSnapshot,
  CreateAddressInput,
  UpdateAddressInput,
  UserAddress,
} from '@/types/commerce'

export type UserProfile = {
  id: string
  username: string
  nickname: string
  mobileMasked: string
  status: string
  version: number
}

export type UpdateProfileInput = {
  nickname: string
  version: number
}
