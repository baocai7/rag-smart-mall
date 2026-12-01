/**
 * 后端服务健康检查模块。
 * 通过请求 `/actuator/health` 探测后端应用（smart-mall-app）的可达性与运行状态。
 */

/**
 * 后端健康检查结果类型。
 */
export type BackendHealth = {
  /** 后端服务网络是否可达（只要收到 HTTP 响应即为 true） */
  reachable: boolean
  /** 后端返回的健康状态标识，如 UP / DOWN / UNKNOWN */
  status?: string
  /** 面向界面展示的中文状态提示文案 */
  message: string
}

/**
 * 探测后端服务的健康状态。
 * 使用原生 fetch 避免触发业务 HTTP 拦截器的鉴权与错误弹窗逻辑。
 * @param signal 可选的 AbortSignal，用于支持请求取消与超时控制
 * @returns 后端健康检查结果（网络异常时不抛出错误，而是返回 reachable: false）
 */
export async function fetchBackendHealth(signal?: AbortSignal): Promise<BackendHealth> {
  try {
    const response = await fetch('/actuator/health', {
      method: 'GET',
      signal,
      headers: { Accept: 'application/json' },
    })
    if (!response.ok) {
      return {
        reachable: true,
        message: `后端已响应，但健康检查返回 HTTP ${response.status}`,
      }
    }
    const body = (await response.json()) as { status?: string }
    const status = body.status || 'UNKNOWN'
    return {
      reachable: true,
      status,
      message: status === 'UP' ? '已连接到 smart-mall-app（8080）' : `后端健康状态 ${status}`,
    }
  // 取消、网络失败及 JSON 解析异常均走此兜底；这段固定提示不能证明后端进程确实未启动。
  } catch {
    return {
      reachable: false,
      message: '后端未启动。请先开 Docker 与 smart-mall-app。',
    }
  }
}
