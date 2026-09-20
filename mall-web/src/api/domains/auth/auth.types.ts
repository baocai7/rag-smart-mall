import type { AuthUser } from '@/types/auth'

export type LoginRequest = {
  account: string
  password: string
}

export type RegisterRequest = {
  username: string
  phone: string
  password: string
  agree: boolean
}

export type AuthSession = {
  user: AuthUser
  accessToken: string
}
