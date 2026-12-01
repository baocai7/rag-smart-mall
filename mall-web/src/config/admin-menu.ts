/**
 * 管理后台侧边栏导航菜单配置
 * 定义后台各业务域菜单层级、路由路径与允许访问的角色权限列表
 */
import type { MenuItem } from '@/types/auth'

/** 管理后台侧边栏菜单树配置，按业务域划分并绑定角色访问权限 */
export const adminMenu: MenuItem[] = [
  {
    path: '/admin',
    title: '工作台',
    roles: ['ADMIN', 'OPS', 'WAREHOUSE', 'CS'],
  },
  {
    path: '/admin/catalog',
    title: '商品与目录',
    roles: ['ADMIN', 'OPS'],
    children: [
      { path: '/admin/catalog/categories', title: '分类品牌', roles: ['ADMIN', 'OPS'] },
      { path: '/admin/catalog/products', title: '商品列表', roles: ['ADMIN', 'OPS'] },
      { path: '/admin/catalog/sync', title: '索引同步', roles: ['ADMIN', 'OPS'] },
    ],
  },
  {
    path: '/admin/knowledge',
    title: '知识库',
    roles: ['ADMIN', 'OPS', 'CS'],
    children: [
      { path: '/admin/knowledge/sources', title: '知识列表', roles: ['ADMIN', 'OPS', 'CS'] },
      { path: '/admin/knowledge/jobs', title: '解析任务', roles: ['ADMIN', 'OPS', 'CS'] },
    ],
  },
  {
    path: '/admin/fulfillment',
    title: '订单履约',
    roles: ['ADMIN', 'WAREHOUSE', 'CS'],
    children: [
      { path: '/admin/fulfillment/queue', title: '待履约队列', roles: ['ADMIN', 'WAREHOUSE'] },
      { path: '/admin/fulfillment/inventory', title: '库存盘点', roles: ['ADMIN', 'WAREHOUSE'] },
      { path: '/admin/fulfillment/exceptions', title: '异常订单', roles: ['ADMIN', 'WAREHOUSE', 'CS'] },
    ],
  },
  {
    path: '/admin/support',
    title: '客服与评测',
    roles: ['ADMIN', 'CS'],
    children: [
      { path: '/admin/support/inbox', title: '咨询队列', roles: ['ADMIN', 'CS'] },
      { path: '/admin/support/faq', title: 'FAQ 管理', roles: ['ADMIN', 'CS'] },
      { path: '/admin/support/eval', title: '质量报表', roles: ['ADMIN', 'CS'] },
    ],
  },
  {
    path: '/admin/platform',
    title: '平台治理',
    roles: ['ADMIN'],
    children: [
      { path: '/admin/platform/users', title: '用户权限', roles: ['ADMIN'] },
      { path: '/admin/platform/config', title: '系统参数', roles: ['ADMIN'] },
      { path: '/admin/platform/health', title: '健康与任务', roles: ['ADMIN'] },
      { path: '/admin/platform/audit', title: '审计日志', roles: ['ADMIN'] },
    ],
  },
]
