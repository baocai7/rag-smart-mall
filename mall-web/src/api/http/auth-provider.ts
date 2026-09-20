export interface AuthProvider {
  getAccessToken(): string | undefined
  getCsrfToken(): string | undefined
  refresh(): Promise<void>
  clearSession(): void
}

let provider: AuthProvider | null = null

export function installAuthProvider(next: AuthProvider) {
  provider = next
}

export function getAuthProvider(): AuthProvider {
  if (!provider) {
    throw new Error('AuthProvider is not installed. Call installAuthProvider during bootstrap.')
  }
  return provider
}

export function getAuthProviderOrNull() {
  return provider
}

export function createRefreshCoordinator() {
  let inflight: Promise<void> | null = null

  return {
    run(task: () => Promise<void>) {
      if (!inflight) {
        inflight = Promise.resolve()
          .then(task)
          .finally(() => {
            inflight = null
          })
      }
      return inflight
    },
  }
}

export const refreshCoordinator = createRefreshCoordinator()
