import { describe, expect, it, vi } from 'vitest'
import { createRefreshCoordinator } from '@/api/http/auth-provider'

describe('refresh single-flight', () => {
  it('shares one in-flight refresh', async () => {
    const coordinator = createRefreshCoordinator()
    const task = vi.fn().mockResolvedValue(undefined)

    await Promise.all([coordinator.run(task), coordinator.run(task), coordinator.run(task)])

    expect(task).toHaveBeenCalledTimes(1)
  })

  it('starts a new refresh after the previous one settles', async () => {
    const coordinator = createRefreshCoordinator()
    const task = vi.fn().mockResolvedValue(undefined)

    await coordinator.run(task)
    await coordinator.run(task)

    expect(task).toHaveBeenCalledTimes(2)
  })
})
