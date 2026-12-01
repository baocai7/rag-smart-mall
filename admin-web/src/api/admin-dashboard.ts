/**
 * 工作台响应模型与接口；真实请求失败时使用演示常量或合成任务。
 * 回退结果未携带独立来源标记，调用方不能仅凭数据形状判断真实可用性。
 */
import apiClient from './apiClient'
import { ADMIN_DASHBOARD_ENDPOINTS } from './endpoints'
import { unwrapEnvelope } from './envelope'

/**
 * B01 工作台指标代码（Day56 / Day65 角色待办）
 */
export type DashboardMetricCode =
  | 'CATALOG_REVIEW'
  | 'PRODUCT_INDEX_FAILURES'
  | 'KNOWLEDGE_INDEX_FAILURES'
  | 'SUPPORT_ACTIVE'
  | 'FULFILLMENT_WAITING'
  | 'PLATFORM_ALERTS'

export interface DashboardMetricItem {
  code: DashboardMetricCode
  count?: number
  status: 'AVAILABLE' | 'UNAVAILABLE'
  errorCode?: string
}

export interface DashboardCountsResponse {
  generatedAt: string
  degraded: boolean
  metrics: DashboardMetricItem[]
}

export interface DashboardHealthResponse {
  checkedAt: string
  status: 'UP' | 'DOWN' | 'OUT_OF_SERVICE' | 'UNKNOWN' | 'UNAVAILABLE'
  applicationStatus: string
  infrastructure: {
    database: 'UP' | 'DOWN' | 'OUT_OF_SERVICE' | 'UNKNOWN'
    redis: 'UP' | 'DOWN' | 'OUT_OF_SERVICE' | 'UNKNOWN'
    search: 'UP' | 'DOWN' | 'OUT_OF_SERVICE' | 'UNKNOWN'
    objectStorage: 'UP' | 'DOWN' | 'OUT_OF_SERVICE' | 'UNKNOWN'
  }
  models: {
    chat: {
      configuration: 'CONFIGURED' | 'NOT_CONFIGURED' | 'UNKNOWN'
      probeStatus: string
    }
    embedding: {
      configuration: 'CONFIGURED' | 'NOT_CONFIGURED' | 'UNKNOWN'
      probeStatus: string
    }
  }
  degraded: boolean
  errorCode?: string
}

export interface DashboardShortcutItem {
  code: string
  title: string
  route: string
}

export interface DashboardShortcutsResponse {
  generatedAt: string
  items: DashboardShortcutItem[]
}

export interface DashboardTaskItem {
  id: string
  resourceId: string
  taskType: string
  status: string
  updatedAt: string
  route: string
  errorCode?: string
}

export interface DashboardTasksResponse {
  generatedAt: string
  metric: DashboardMetricCode
  total: number
  page: number
  size: number
  items: DashboardTaskItem[]
}

/** 原型演示计数；不是后端统计，也未按当前用户角色过滤。 */
export const DEMO_DASHBOARD_COUNTS: DashboardCountsResponse = {
  generatedAt: new Date().toISOString(),
  degraded: false,
  metrics: [
    { code: 'CATALOG_REVIEW', count: 3, status: 'AVAILABLE' },
    { code: 'PRODUCT_INDEX_FAILURES', count: 2, status: 'AVAILABLE' },
    { code: 'KNOWLEDGE_INDEX_FAILURES', count: 2, status: 'AVAILABLE' },
    { code: 'SUPPORT_ACTIVE', count: 4, status: 'AVAILABLE' },
    { code: 'FULFILLMENT_WAITING', count: 1, status: 'AVAILABLE' },
    { code: 'PLATFORM_ALERTS', count: 0, status: 'AVAILABLE' },
  ],
}

/** 原型演示健康摘要；UP 是预设值，NOT_PROBED 不能当作模型连通性验证。 */
export const DEMO_DASHBOARD_HEALTH: DashboardHealthResponse = {
  checkedAt: new Date().toISOString(),
  status: 'UP',
  applicationStatus: 'UP',
  infrastructure: {
    database: 'UP',
    redis: 'UP',
    search: 'UP',
    objectStorage: 'UP',
  },
  models: {
    chat: { configuration: 'CONFIGURED', probeStatus: 'NOT_PROBED' },
    embedding: { configuration: 'CONFIGURED', probeStatus: 'NOT_PROBED' },
  },
  degraded: false,
}

/** 原型演示快捷入口（11 项固定路由）；回退时不会再次按角色筛选。 */
export const DEMO_DASHBOARD_SHORTCUTS: DashboardShortcutsResponse = {
  generatedAt: new Date().toISOString(),
  items: [
    { code: 'CATALOG_PRODUCTS', title: '商品管理', route: '/catalog/products' },
    { code: 'PRODUCT_INDEX_JOBS', title: '索引同步', route: '/index-sync' },
    { code: 'KNOWLEDGE_SOURCES', title: '知识来源', route: '/knowledge/sources' },
    { code: 'KNOWLEDGE_JOBS', title: '解析任务', route: '/knowledge/jobs' },
    { code: 'SUPPORT_CONVERSATIONS', title: '客服咨询队列', route: '/cs/inbox' },
    { code: 'FAQ_REVIEW', title: 'FAQ 审核', route: '/cs/faq' },
    { code: 'FULFILLMENT_QUEUE', title: '待履约队列', route: '/fulfillment/queue' },
    { code: 'INVENTORY_ADJUSTMENTS', title: '库存盘点', route: '/fulfillment/inventory' },
    { code: 'PLATFORM_HEALTH', title: '系统健康', route: '/governance/health' },
    { code: 'AUDIT_LOGS', title: '审计日志', route: '/governance/audit' },
    { code: 'RBAC_ASSIGNMENTS', title: '用户角色', route: '/system/user-roles' },
  ],
}

/**
 * 格式化待办指标名称
 */
export function formatMetricCodeLabel(code: DashboardMetricCode): string {
  switch (code) {
    case 'CATALOG_REVIEW':
      return '商品待审核'
    case 'PRODUCT_INDEX_FAILURES':
      return '商品索引失败'
    case 'KNOWLEDGE_INDEX_FAILURES':
      return '知识索引失败'
    case 'SUPPORT_ACTIVE':
      return '活跃客服咨询'
    case 'FULFILLMENT_WAITING':
      return '待履约订单组'
    case 'PLATFORM_ALERTS':
      return '未恢复平台告警'
    default:
      return code
  }
}

/**
 * 格式化健康状态徽章样式
 */
export function formatHealthStatusTag(status: string): { label: string; tagClass: string } {
  if (status === 'UP') {
    return { label: '全部系统正常', tagClass: 'tag--green' }
  }
  if (status === 'DOWN' || status === 'UNAVAILABLE') {
    return { label: '系统异常告警', tagClass: 'tag--red' }
  }
  if (status === 'OUT_OF_SERVICE') {
    return { label: '维护或重平衡中', tagClass: 'tag--amber' }
  }
  return { label: '健康探测中', tagClass: 'tag--gray' }
}

export const adminDashboardApi = {
  /**
   * 无参数请求待办计数；失败时返回演示计数的浅拷贝，内部 metrics 数组仍共享。
   */
  async getCounts(): Promise<DashboardCountsResponse> {
    try {
      const response = await apiClient.get(ADMIN_DASHBOARD_ENDPOINTS.counts)
      return unwrapEnvelope<DashboardCountsResponse>(response)
    } catch {
      return { ...DEMO_DASHBOARD_COUNTS }
    }
  },

  /**
   * 请求健康摘要（view=health）；失败会返回预设正常状态，不能据此判断基础设施可用。
   */
  async getHealth(): Promise<DashboardHealthResponse> {
    try {
      const response = await apiClient.get(ADMIN_DASHBOARD_ENDPOINTS.health)
      return unwrapEnvelope<DashboardHealthResponse>(response)
    } catch {
      return { ...DEMO_DASHBOARD_HEALTH }
    }
  },

  /**
   * 请求快捷入口（view=shortcuts）；真实结果的权限范围由服务端决定，失败返回固定演示入口。
   */
  async getShortcuts(): Promise<DashboardShortcutsResponse> {
    try {
      const response = await apiClient.get(ADMIN_DASHBOARD_ENDPOINTS.shortcuts)
      return unwrapEnvelope<DashboardShortcutsResponse>(response)
    } catch {
      return { ...DEMO_DASHBOARD_SHORTCUTS }
    }
  },

  /**
   * 请求任务分页（view=tasks）；失败固定返回两条演示任务，仅回显 page/size，不做真实分页。
   */
  async getTasks(
    metric: DashboardMetricCode,
    page = 1,
    size = 10,
  ): Promise<DashboardTasksResponse> {
    try {
      const response = await apiClient.get(ADMIN_DASHBOARD_ENDPOINTS.tasks(metric, page, size))
      return unwrapEnvelope<DashboardTasksResponse>(response)
    } catch {
      return {
        generatedAt: new Date().toISOString(),
        metric,
        total: 2,
        page,
        size,
        items: [
          {
            id: `task-${metric}-1`,
            resourceId: 'res-9001',
            taskType: metric,
            status: 'ACTIVE',
            updatedAt: '10-25 18:30',
            route: '/cs/inbox',
          },
          {
            id: `task-${metric}-2`,
            resourceId: 'res-9002',
            taskType: metric,
            status: 'PENDING',
            updatedAt: '10-25 17:45',
            route: '/cs/inbox',
          },
        ],
      }
    }
  },
}
