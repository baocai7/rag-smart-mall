export class CancelRegistry {
  private readonly controllers = new Map<string, AbortController>()

  replace(key: string): AbortController {
    this.controllers.get(key)?.abort()
    const next = new AbortController()
    this.controllers.set(key, next)
    return next
  }

  release(key: string, controller: AbortController) {
    if (this.controllers.get(key) === controller) {
      this.controllers.delete(key)
    }
  }

  abort(key: string) {
    this.controllers.get(key)?.abort()
    this.controllers.delete(key)
  }

  clear() {
    for (const controller of this.controllers.values()) controller.abort()
    this.controllers.clear()
  }
}

export const cancelRegistry = new CancelRegistry()
