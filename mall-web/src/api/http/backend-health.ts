export type BackendHealth = {
  reachable: boolean
  status?: string
  message: string
}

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
  } catch {
    return {
      reachable: false,
      message: '后端未启动。请先开 Docker 与 smart-mall-app。',
    }
  }
}
