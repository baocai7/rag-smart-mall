import { httpClient } from '@/api/http/client'
import { refreshClient } from '@/api/http/refresh-client'
import type { AuthUser } from '@/types/auth'
import {
  mapAuthMeUser,
  mapAuthSession,
  type AuthSession,
  type AuthSessionDto,
  type LoginRequest,
  type RegisterRequest,
} from './auth.types'

export async function login(payload: LoginRequest): Promise<AuthSession> {
  const dto = await httpClient.post<AuthSessionDto, AuthSessionDto>('/auth/login', payload, {
    authMode: 'none',
  })
  return mapAuthSession(dto)
}

export async function register(payload: RegisterRequest): Promise<AuthSession> {
  const dto = await httpClient.post<AuthSessionDto, AuthSessionDto>('/auth/register', payload, {
    authMode: 'none',
  })
  return mapAuthSession(dto)
}

export async function refreshSession(): Promise<AuthSession> {
  const dto = await refreshClient.post<AuthSessionDto, AuthSessionDto>('/auth/refresh')
  return mapAuthSession(dto)
}

export async function getCurrentUser(displayName?: string): Promise<AuthUser> {
  const dto = await httpClient.get<AuthSessionDto['user'], AuthSessionDto['user']>('/auth/me', {
    authMode: 'required',
  })
  return mapAuthMeUser(dto, displayName)
}

export function logout() {
  // Cookie + CSRF protected; do not send Bearer. CSRF still attached by interceptors.
  return httpClient.post<void, void>('/auth/logout', undefined, { authMode: 'none' })
}
