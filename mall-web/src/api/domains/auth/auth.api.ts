import { httpClient } from '@/api/http/client'
import { refreshClient } from '@/api/http/refresh-client'
import type { AuthUser } from '@/types/auth'
import type { AuthSession, LoginRequest, RegisterRequest } from './auth.types'

export function login(payload: LoginRequest) {
  return httpClient.post<AuthSession, AuthSession>('/auth/login', payload, { authMode: 'none' })
}

export function register(payload: RegisterRequest) {
  return httpClient.post<AuthSession, AuthSession>('/auth/register', payload, { authMode: 'none' })
}

export function refreshSession() {
  return refreshClient.post<AuthSession, AuthSession>('/auth/refresh')
}

export function getCurrentUser() {
  return httpClient.get<AuthUser, AuthUser>('/auth/me', { authMode: 'required' })
}

export function logout() {
  return httpClient.post<void, void>('/auth/logout', undefined, { authMode: 'none' })
}
