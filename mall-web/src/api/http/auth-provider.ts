/**
 * HTTP 层认证凭据提供者与并发刷新协调器。
 * 用于在底层拦截器与上层用户状态 Store 之间解耦令牌读取、刷新与会话清理逻辑。
 */

/**
 * 认证能力提供者接口，由应用启动阶段注入具体实现。
 */
export interface AuthProvider {
  /** 获取当前访问令牌（Access Token），未登录时返回 undefined */
  getAccessToken(): string | undefined
  /** 获取当前 CSRF 防护令牌，用于写请求双提交校验 */
  getCsrfToken(): string | undefined
  /** 刷新访问令牌，失败时应抛出异常以便上层清理会话 */
  refresh(): Promise<void>
  /** 清理本地登录态与敏感会话信息 */
  clearSession(): void
}

/** 全局注册的认证提供者实例 */
let provider: AuthProvider | null = null

/**
 * 安装认证提供者实例（通常在应用 bootstrap 阶段调用）。
 * @param next 实现了 AuthProvider 接口的认证提供者
 */
export function installAuthProvider(next: AuthProvider) {
  provider = next
}

/**
 * 获取已安装的认证提供者实例。
 * @returns 当前已注册的 AuthProvider 实例
 * @throws 当尚未调用 installAuthProvider 进行注册时抛出错误
 */
export function getAuthProvider(): AuthProvider {
  if (!provider) {
    throw new Error('AuthProvider is not installed. Call installAuthProvider during bootstrap.')
  }
  return provider
}

/**
 * 安全获取当前认证提供者实例，未安装时返回 null。
 * @returns 已注册的 AuthProvider 实例或 null
 */
export function getAuthProviderOrNull() {
  return provider
}

/**
 * 创建令牌刷新并发协调器。
 * 保证同一时刻多个 401 请求并发触发刷新时，仅执行一次实际刷新任务并共享同一个 Promise。
 * @returns 包含 run 方法的刷新协调器对象
 */
export function createRefreshCoordinator() {
  let inflight: Promise<void> | null = null

  return {
    /**
     * 串行/去重执行异步刷新任务；若已有进行中的刷新请求则直接复用其 Promise。
     * @param task 实际执行令牌刷新的异步函数
     * @returns 共享的刷新 Promise
     */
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

/** 全局默认令牌刷新协调器单例 */
export const refreshCoordinator = createRefreshCoordinator()
