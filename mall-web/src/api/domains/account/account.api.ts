import { httpClient } from '@/api/http/client'
import type { Address } from './account.types'

export type SaveAddressInput = Omit<Address, 'id'> & { id?: string }

export function listAddresses(signal?: AbortSignal) {
  return httpClient.get<Address[], Address[]>('/addresses', { signal })
}

export function saveAddress(input: SaveAddressInput) {
  if (input.id) {
    return httpClient.put<Address[], Address[]>(`/addresses/${encodeURIComponent(input.id)}`, input)
  }
  return httpClient.post<Address[], Address[]>('/addresses', input)
}

export function removeAddress(id: string) {
  return httpClient.delete<Address[], Address[]>(`/addresses/${encodeURIComponent(id)}`)
}
