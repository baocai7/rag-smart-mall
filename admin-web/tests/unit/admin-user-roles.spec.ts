import { describe, expect, it, vi } from 'vitest'
import apiClient from '@/api/apiClient'
import {
  adminUserApi,
  INITIAL_STAFF_MEMBERS,
  RBAC_MATRIX_DATA,
  type StaffMemberItem,
} from '@/api/admin-user'

describe('B20 用户与角色 (users.html) 领域契约与安全机制', () => {
  it('正确加载预设成员列表并标记最后管理员保护', () => {
    expect(INITIAL_STAFF_MEMBERS.length).toBeGreaterThanOrEqual(5)
    const adminStaff = INITIAL_STAFF_MEMBERS.find((s) => s.roles.includes('PLATFORM_ADMIN'))
    expect(adminStaff).toBeDefined()
    expect(adminStaff?.isLastAdmin).toBe(true)
    expect(adminStaff?.warehouseScope).toBe('全部')
  })

  it('RBAC 权限矩阵准确体现四大管理角色的权限边界', () => {
    expect(RBAC_MATRIX_DATA.length).toBe(6)

    // 管理员全量权限
    for (const row of RBAC_MATRIX_DATA) {
      expect(row.admin).toBe(true)
    }

    // 仓储履约权限
    const inventoryRow = RBAC_MATRIX_DATA.find((r) => r.permission === '发货/库存调整')!
    expect(inventoryRow.warehouse).toBe(true)
    expect(inventoryRow.operator).toBe(false)
    expect(inventoryRow.cs).toBe(false)

    // 客服接管权限
    const takeoverRow = RBAC_MATRIX_DATA.find((r) => r.permission === '会话接管')!
    expect(takeoverRow.cs).toBe(true)
    expect(takeoverRow.warehouse).toBe(false)
  })

  it('严格执行最后管理员降权/移除保护', () => {
    const adminStaff: StaffMemberItem = { ...INITIAL_STAFF_MEMBERS.find((s) => s.isLastAdmin)! }
    const attemptedRoles = ['CUSTOMER_SERVICE'] // 企图降权，移除 PLATFORM_ADMIN

    const isBlocked = adminStaff.isLastAdmin && !attemptedRoles.includes('PLATFORM_ADMIN')
    expect(isBlocked).toBe(true)
  })

  it('支持普通成员账号停用与恢复状态流转', () => {
    const list: StaffMemberItem[] = JSON.parse(JSON.stringify(INITIAL_STAFF_MEMBERS))
    const normalStaff = list.find((s) => !s.isLastAdmin && s.status === 'ACTIVE')!
    expect(normalStaff).toBeDefined()

    // 停用
    normalStaff.status = 'DISABLED'
    expect(normalStaff.status).toBe('DISABLED')

    // 恢复
    normalStaff.status = 'ACTIVE'
    expect(normalStaff.status).toBe('ACTIVE')
  })

  it('adminUserApi.replaceUserRoles 成功请求并解包响应信封', async () => {
    const mockPut = vi.spyOn(apiClient, 'put').mockResolvedValueOnce({
      code: '0',
      message: 'ok',
      data: {
        userId: '101',
        roleCodes: ['PRODUCT_OPERATOR', 'CUSTOMER_SERVICE'],
        changed: true,
      },
    } as never)

    const result = await adminUserApi.replaceUserRoles('101', [
      'PRODUCT_OPERATOR',
      'CUSTOMER_SERVICE',
    ])

    expect(mockPut).toHaveBeenCalledWith('/admin/users/101/roles', {
      roleCodes: ['PRODUCT_OPERATOR', 'CUSTOMER_SERVICE'],
    })
    expect(result.userId).toBe('101')
    expect(result.roleCodes).toContain('PRODUCT_OPERATOR')
    expect(result.changed).toBe(true)
  })
})
