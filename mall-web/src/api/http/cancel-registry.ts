/**
 * 请求取消注册表模块。
 * 按请求键（requestKey）管理 AbortController，支持自动取消同 key 的在途旧请求。
 */

/**
 * 请求取消控制器注册表。
 * 用于防止搜索联想、筛选切换等高频场景中旧请求晚于新请求返回导致的数据竞态。
 */
export class CancelRegistry {
  /** 存储 requestKey 到当前活跃 AbortController 的映射 */
  private readonly controllers = new Map<string, AbortController>()

  /**
   * 替换指定 key 对应的取消控制器：若存在旧的在途请求则立即中止，并创建新的控制器。
   * @param key 请求唯一标识键
   * @returns 新创建的 AbortController 实例
   */
  replace(key: string): AbortController {
    this.controllers.get(key)?.abort()
    const next = new AbortController()
    this.controllers.set(key, next)
    return next
  }

  /**
   * 请求完成后释放控制器注册（仅当当前映射仍指向同一实例时删除，避免误删新请求）。
   * @param key 请求唯一标识键
   * @param controller 当前请求绑定的 AbortController 实例
   */
  release(key: string, controller: AbortController) {
    if (this.controllers.get(key) === controller) {
      this.controllers.delete(key)
    }
  }

  /**
   * 主动中止并移除指定 key 对应的在途请求。
   * @param key 请求唯一标识键
   */
  abort(key: string) {
    this.controllers.get(key)?.abort()
    this.controllers.delete(key)
  }

  /**
   * 中止当前所有在途请求并清空注册表（如页面销毁或登出时调用）。
   */
  clear() {
    for (const controller of this.controllers.values()) controller.abort()
    this.controllers.clear()
  }
}

/** 全局请求取消注册表单例 */
export const cancelRegistry = new CancelRegistry()
