import { describe, expect, it, vi } from 'vitest'
import apiClient from '@/api/apiClient'
import {
  ADMIN_AUDIT_ENDPOINTS,
  ADMIN_HEALTH_ENDPOINTS,
  ADMIN_MCP_ENDPOINTS,
  ADMIN_MODEL_BUDGET_ENDPOINTS,
  ADMIN_SEARCH_ANALYTICS_ENDPOINTS,
} from '@/api/endpoints'
import { adminHealthApi } from '@/api/admin-health'
import { adminAuditApi } from '@/api/admin-audit'
import { adminMcpApi } from '@/api/admin-mcp'
import { adminAnalyticsApi } from '@/api/admin-analytics'
import { adminModelBudgetApi } from '@/api/admin-model-budget'

describe('治理与运维端点契约 (B23, B24, B25, B26, ModelBudget)', () => {
  describe('ADMIN_HEALTH_ENDPOINTS (B24 平台健康与告警)', () => {
    it('正确生成健康接口与告警查询路径', () => {
      expect(ADMIN_HEALTH_ENDPOINTS.health).toBe('/admin/platform/health')
      expect(ADMIN_HEALTH_ENDPOINTS.alerts()).toBe('/admin/platform/alerts')
      expect(
        ADMIN_HEALTH_ENDPOINTS.alerts({
          status: 'OPEN',
          severity: 'CRITICAL',
          component: 'mysql',
          limit: 20,
        }),
      ).toBe(
        '/admin/platform/alerts?status=OPEN&severity=CRITICAL&component=mysql&limit=20',
      )
    })

    it('告警动作路径正确编码 alertId', () => {
      expect(ADMIN_HEALTH_ENDPOINTS.acknowledgeAlert('101')).toBe(
        '/admin/platform/alerts/101/acknowledgement',
      )
      expect(ADMIN_HEALTH_ENDPOINTS.closeAlert('101')).toBe(
        '/admin/platform/alerts/101/closure',
      )
    })

    it('adminHealthApi 正常解包与调用', async () => {
      const getSpy = vi.spyOn(apiClient, 'get').mockResolvedValueOnce({
        code: '0',
        data: {
          status: 'UP',
          components: { mysql: { status: 'UP' } },
          models: {},
          queues: [],
          failedTasks: [],
          checkedAt: '2026-10-21T01:00:00Z',
        },
      } as never)

      const res = await adminHealthApi.getHealth()
      expect(getSpy).toHaveBeenCalledWith('/admin/platform/health')
      expect(res.status).toBe('UP')
      expect(res.components.mysql.status).toBe('UP')
    })
  })

  describe('ADMIN_AUDIT_ENDPOINTS (B25 平台审计)', () => {
    it('查询参数正确编码且省略空参', () => {
      expect(ADMIN_AUDIT_ENDPOINTS.list()).toBe('/admin/platform/audit-logs')
      expect(
        ADMIN_AUDIT_ENDPOINTS.list({
          actorUserId: '1001',
          actionCode: 'PRODUCT_UPDATE',
          cursor: 'c-1',
          limit: 50,
        }),
      ).toBe(
        '/admin/platform/audit-logs?actorUserId=1001&actionCode=PRODUCT_UPDATE&cursor=c-1&limit=50',
      )
    })

    it('导出请求与生命周期路径正确生成', () => {
      expect(ADMIN_AUDIT_ENDPOINTS.exportRequests()).toBe(
        '/admin/platform/audit-logs/export-requests',
      )
      expect(ADMIN_AUDIT_ENDPOINTS.exportRequestDetail('req-99')).toBe(
        '/admin/platform/audit-logs/export-requests/req-99',
      )
      expect(ADMIN_AUDIT_ENDPOINTS.decideExport('req-99')).toBe(
        '/admin/platform/audit-logs/export-requests/req-99/decision',
      )
      expect(ADMIN_AUDIT_ENDPOINTS.downloadExport('req-99')).toBe(
        '/admin/platform/audit-logs/export-requests/req-99/download',
      )
    })

    it('adminAuditApi 列表与审批调用正确', async () => {
      const getSpy = vi.spyOn(apiClient, 'get').mockResolvedValueOnce({
        code: '0',
        data: {
          items: [
            {
              id: '1',
              traceId: 'tr-01',
              actorUserId: '1001',
              actorRoleCode: 'ADMIN',
              actionCode: 'UPDATE',
              targetType: 'PRODUCT',
              targetId: 'p-1',
              resultCode: 'SUCCESS',
              before: null,
              after: null,
              createdAt: '2026-10-21T01:00:00Z',
            },
          ],
          hasMore: false,
          nextCursor: null,
        },
      } as never)

      const page = await adminAuditApi.list({ actionCode: 'UPDATE' })
      expect(getSpy).toHaveBeenCalledWith('/admin/platform/audit-logs?actionCode=UPDATE')
      expect(page.items).toHaveLength(1)
      expect(page.items[0].actionCode).toBe('UPDATE')
    })
  })

  describe('ADMIN_MCP_ENDPOINTS (B23 MCP 工具注册表)', () => {
    it('正确生成工具列表路径与可选角色参数', () => {
      expect(ADMIN_MCP_ENDPOINTS.tools()).toBe('/admin/mcp/tools')
      expect(ADMIN_MCP_ENDPOINTS.tools('ROLE_ADMIN')).toBe(
        '/admin/mcp/tools?roleCode=ROLE_ADMIN',
      )
    })

    it('adminMcpApi 成功调用', async () => {
      const getSpy = vi.spyOn(apiClient, 'get').mockResolvedValueOnce({
        code: '0',
        data: [
          {
            id: '1',
            toolCode: 'getProductRealtimeInfo',
            name: '商品实时价格与库存',
            description: '只读查询',
            readonly: true,
            status: 'ENABLED',
            versionNo: 1,
            inputSchema: '{}',
            outputSchema: '{}',
            endpointCode: 'INTERNAL_PRODUCT_QUERY',
            timeoutMs: 3000,
            retryLimit: 1,
            concurrencyLimit: 10,
            cacheTtlSeconds: 15,
            redactionRulesJson: '[]',
            roleCodes: ['ROLE_ADMIN'],
          },
        ],
      } as never)

      const tools = await adminMcpApi.list('ROLE_ADMIN')
      expect(getSpy).toHaveBeenCalledWith('/admin/mcp/tools?roleCode=ROLE_ADMIN')
      expect(tools).toHaveLength(1)
      expect(tools[0].toolCode).toBe('getProductRealtimeInfo')
    })
  })

  describe('ADMIN_SEARCH_ANALYTICS_ENDPOINTS (B05/B26 搜索分析)', () => {
    it('生成分页明细与按日趋势路径', () => {
      expect(ADMIN_SEARCH_ANALYTICS_ENDPOINTS.list()).toBe(
        '/admin/catalog/search-analytics',
      )
      expect(
        ADMIN_SEARCH_ANALYTICS_ENDPOINTS.trends('2026-10-01', '2026-10-20'),
      ).toBe('/admin/catalog/search-analytics/trends?from=2026-10-01&to=2026-10-20')
    })

    it('adminAnalyticsApi dailyTrends 正常解包', async () => {
      const getSpy = vi.spyOn(apiClient, 'get').mockResolvedValueOnce({
        code: '0',
        data: [
          {
            date: '2026-10-20',
            searches: 120,
            noResults: 5,
            degraded: 0,
            unavailable: 0,
            averageLatencyMs: 34.5,
          },
        ],
      } as never)

      const trends = await adminAnalyticsApi.dailyTrends('2026-10-01', '2026-10-20')
      expect(getSpy).toHaveBeenCalledWith(
        '/admin/catalog/search-analytics/trends?from=2026-10-01&to=2026-10-20',
      )
      expect(trends[0].searches).toBe(120)
    })
  })

  describe('ADMIN_MODEL_BUDGET_ENDPOINTS (模型配额与预算)', () => {
    it('生成配额快照路径', () => {
      expect(ADMIN_MODEL_BUDGET_ENDPOINTS.snapshot).toBe(
        '/admin/platform/model-budget',
      )
    })

    it('adminModelBudgetApi 正常解包', async () => {
      const getSpy = vi.spyOn(apiClient, 'get').mockResolvedValueOnce({
        code: '0',
        data: {
          chatLimit: 1000,
          chatUsed: 42,
          embeddingLimit: 5000,
          embeddingUsed: 120,
          resetsAt: '2026-10-22T00:00:00Z',
        },
      } as never)

      const snapshot = await adminModelBudgetApi.getSnapshot()
      expect(getSpy).toHaveBeenCalledWith('/admin/platform/model-budget')
      expect(snapshot.chatUsed).toBe(42)
      expect(snapshot.embeddingLimit).toBe(5000)
    })
  })
})
