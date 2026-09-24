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

/** Backend auth success / refresh envelope `data`. */
export type AuthSessionDto = {
  user: {
    id: string
    username: string
    roles: string[]
    permissions: string[]
  }
  accessToken: string
  tokenType?: string
  expiresIn?: number
  csrfToken: string
}

export type AuthSession = {
  user: AuthUser
  accessToken: string
  csrfToken: string
}

export function mapAuthSession(dto: AuthSessionDto, displayName?: string): AuthSession {
  const username = dto.user.username
  return {
    user: {
      id: dto.user.id,
      account: username,
      displayName: displayName || username,
      roles: ['CONSUMER'],
      realm: 'portal',
    },
    accessToken: dto.accessToken,
    csrfToken: dto.csrfToken,
  }
}

export function mapAuthMeUser(
  dto: AuthSessionDto['user'],
  displayName?: string,
): AuthUser {
  return {
    id: dto.id,
    account: dto.username,
    displayName: displayName || dto.username,
    roles: ['CONSUMER'],
    realm: 'portal',
  }
}
