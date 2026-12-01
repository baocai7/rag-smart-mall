/**
 * 静态路由表：组件通过动态导入按访问加载，meta 供标题、标签与登录守卫使用。
 * requiresAuth 用于会话门槛；这里没有按后台角色动态注册或移除业务路由。
 */
import type { RouteRecordRaw } from 'vue-router';

export const routes: RouteRecordRaw[] = [
  {
    path: '/login',
    name: 'Login',
    component: () => import('@/views/Login.vue'),
    meta: { title: '登录', requiresAuth: false, hidden: true }
  },
  {
    path: '/',
    component: () => import('@/components/Layout/MainLayout.vue'),
    redirect: '/home',
    meta: { requiresAuth: true },
    children: [
      {
        path: '/home',
        name: 'Home',
        component: () => import('@/views/Home.vue'),
        meta: { title: '工作台', requiresAuth: true, affix: true }
      },
      {
        path: '/dashboard',
        name: 'Dashboard',
        component: () => import('@/views/Dashboard.vue'),
        meta: { title: '经营分析', requiresAuth: true }
      },
      {
        path: '/dashboard/analysis',
        name: 'DashboardAnalysis',
        component: () => import('@/views/common/ModulePlaceholder.vue'),
        meta: { title: '分析页', prototypeGroup: '经营分析', requiresAuth: true }
      },
      {
        path: '/dashboard/monitor',
        name: 'DashboardMonitor',
        component: () => import('@/views/common/ModulePlaceholder.vue'),
        meta: { title: '监控页', prototypeGroup: '经营分析', requiresAuth: true }
      },
      {
        path: '/system/user',
        name: 'SystemUser',
        component: () => import('@/views/demo/UserDemo.vue'),
        meta: { title: '用户管理', requiresAuth: true }
      },
      {
        path: '/system/role',
        name: 'SystemRole',
        component: () => import('@/views/common/ModulePlaceholder.vue'),
        meta: { title: '角色管理', prototypeGroup: '系统管理', requiresAuth: true }
      },
      {
        path: '/system/menu',
        name: 'SystemMenu',
        component: () => import('@/views/common/ModulePlaceholder.vue'),
        meta: { title: '菜单管理', prototypeGroup: '系统管理', requiresAuth: true }
      },
      {
        path: '/catalog/categories',
        name: 'CatalogCategories',
        component: () => import('@/views/catalog/CategoryList.vue'),
        meta: { title: '分类管理', requiresAuth: true }
      },
      {
        path: '/catalog/brands',
        name: 'CatalogBrands',
        component: () => import('@/views/catalog/BrandList.vue'),
        meta: { title: '品牌管理', requiresAuth: true }
      },
      {
        path: '/catalog/attributes',
        name: 'CatalogAttributes',
        component: () => import('@/views/catalog/AttributeList.vue'),
        meta: { title: '属性管理', requiresAuth: true }
      },
      {
        // 原型 admin/products.html（商品列表）
        path: '/catalog/products',
        name: 'CatalogProducts',
        component: () => import('@/views/catalog/ProductList.vue'),
        meta: { title: '商品管理', requiresAuth: true }
      },
      {
        // 商品详情入口使用 productId 参数并隐藏于菜单；读写能力由页面与商品 API 决定，不能由标题推断。
        path: '/catalog/products/:productId',
        name: 'CatalogProductDetail',
        component: () => import('@/views/catalog/ProductDetail.vue'),
        meta: { title: '商品详情', requiresAuth: true, hidden: true }
      },
      {
        path: '/system/user-roles',
        name: 'SystemUserRoles',
        component: () => import('@/views/system/UserRole.vue'),
        meta: { title: '用户角色', requiresAuth: true }
      },
      // ===== 按原型信息架构组织的业务页面 =====
      // 下方各路由分别懒加载自己的页面；部分组件沿用 Skeleton 命名，
      // 是否请求真实接口需看页面实现，不能把整组视为共享占位页。
      // meta.prototypeGroup 用于眉题（原型分组名），meta.prototypePage 用于对照原型文件。
      {
        // 原型 admin/index-sync.html · B05 商品索引任务
        path: '/index-sync',
        name: 'IndexSync',
        component: () => import('@/views/catalog/IndexSync.vue'),
        meta: {
          title: '索引同步',
          requiresAuth: true,
          prototypeGroup: '商品与目录',
          prototypePage: 'index-sync.html'
        }
      },
      {
        // 原型 admin/knowledge.html · Day36A 真实旁路
        path: '/knowledge/sources',
        name: 'KnowledgeSources',
        component: () => import('@/views/knowledge/KnowledgeSources.vue'),
        meta: {
          title: '知识来源',
          requiresAuth: true,
          prototypeGroup: '知识库',
          prototypePage: 'knowledge.html'
        }
      },
      {
        // 原型 admin/knowledge-jobs.html · 列表/详情/重试（worker 未宣称完成）
        path: '/knowledge/jobs',
        name: 'KnowledgeJobs',
        component: () => import('@/views/knowledge/KnowledgeJobs.vue'),
        meta: {
          title: '上传解析任务',
          requiresAuth: true,
          prototypeGroup: '知识库',
          prototypePage: 'knowledge-jobs.html'
        }
      },
      {
        // 原型 admin/knowledge-versions.html · Day36B 列表 + Day37 上传
        path: '/knowledge/versions',
        name: 'KnowledgeVersions',
        component: () => import('@/views/knowledge/KnowledgeVersions.vue'),
        meta: {
          title: '版本与回滚',
          requiresAuth: true,
          prototypeGroup: '知识库',
          prototypePage: 'knowledge-versions.html'
        }
      },
      {
        // 原型 admin/fulfillment.html · Day29–30 真实旁路
        path: '/fulfillment/queue',
        name: 'FulfillmentQueue',
        component: () => import('@/views/fulfillment/FulfillmentQueue.vue'),
        meta: {
          title: '待履约队列',
          requiresAuth: true,
          prototypeGroup: '订单履约',
          prototypePage: 'fulfillment.html'
        }
      },
      {
        // 原型 admin/shipping.html · Day29–30 真实旁路
        path: '/fulfillment/shipping',
        name: 'FulfillmentShipping',
        component: () => import('@/views/fulfillment/Shipping.vue'),
        meta: {
          title: '发货 / 物流',
          requiresAuth: true,
          prototypeGroup: '订单履约',
          prototypePage: 'shipping.html'
        }
      },
      {
        // 原型 admin/inventory.html · Day28 真实旁路
        path: '/fulfillment/inventory',
        name: 'FulfillmentInventory',
        component: () => import('@/views/fulfillment/Inventory.vue'),
        meta: {
          title: '库存盘点调整',
          requiresAuth: true,
          prototypeGroup: '订单履约',
          prototypePage: 'inventory.html'
        }
      },
      {
        // 原型 admin/exceptions.html · Day61 设计骨架
        path: '/fulfillment/exceptions',
        name: 'FulfillmentExceptions',
        component: () => import('@/views/fulfillment/ExceptionsSkeleton.vue'),
        meta: {
          title: '异常订单',
          requiresAuth: true,
          prototypeGroup: '订单履约',
          prototypePage: 'exceptions.html'
        }
      },
      {
        // 原型 admin/returns.html · Day61 设计骨架
        path: '/fulfillment/returns',
        name: 'FulfillmentReturns',
        component: () => import('@/views/fulfillment/ReturnsSkeleton.vue'),
        meta: {
          title: '退货入库',
          requiresAuth: true,
          prototypeGroup: '订单履约',
          prototypePage: 'returns.html'
        }
      },
      {
        // 原型 admin/inbox.html · Day59 设计骨架
        path: '/cs/inbox',
        name: 'CsInbox',
        component: () => import('@/views/cs/InboxSkeleton.vue'),
        meta: {
          title: '咨询队列',
          requiresAuth: true,
          prototypeGroup: '客服与质量',
          prototypePage: 'inbox.html'
        }
      },
      {
        // 原型 admin/takeover.html · Day60+ P1 设计骨架
        path: '/cs/takeover',
        name: 'CsTakeover',
        component: () => import('@/views/cs/TakeoverSkeleton.vue'),
        meta: {
          title: '会话接管台',
          requiresAuth: true,
          prototypeGroup: '客服与质量',
          prototypePage: 'takeover.html'
        }
      },
      {
        // 原型 admin/faq.html · Day59 设计骨架
        path: '/cs/faq',
        name: 'CsFaq',
        component: () => import('@/views/cs/FaqSkeleton.vue'),
        meta: {
          title: 'FAQ 管理',
          requiresAuth: true,
          prototypeGroup: '客服与质量',
          prototypePage: 'faq.html'
        }
      },
      {
        // 原型 admin/feedback.html · Day60+ P1 设计骨架
        path: '/cs/feedback',
        name: 'CsFeedback',
        component: () => import('@/views/cs/FeedbackSkeleton.vue'),
        meta: {
          title: '反馈标注',
          requiresAuth: true,
          prototypeGroup: '客服与质量',
          prototypePage: 'feedback.html'
        }
      },
      {
        // 原型 admin/quality.html · Day60+ P1 设计骨架
        path: '/cs/quality',
        name: 'CsQuality',
        component: () => import('@/views/cs/QualitySkeleton.vue'),
        meta: {
          title: 'RAG 质量报表',
          requiresAuth: true,
          prototypeGroup: '客服与质量',
          prototypePage: 'quality.html'
        }
      },
      {
        // 原型 admin/golden-set.html · Day60+ P1 设计骨架
        path: '/cs/golden-set',
        name: 'CsGoldenSet',
        component: () => import('@/views/cs/GoldenSetSkeleton.vue'),
        meta: {
          title: '黄金问题集',
          requiresAuth: true,
          prototypeGroup: '客服与质量',
          prototypePage: 'golden-set.html'
        }
      },
      {
        // 原型 admin/settings.html · Day60 设计骨架
        path: '/governance/settings',
        name: 'GovernanceSettings',
        component: () => import('@/views/governance/SettingsSkeleton.vue'),
        meta: {
          title: '系统参数',
          requiresAuth: true,
          prototypeGroup: '平台治理',
          prototypePage: 'settings.html'
        }
      },
      {
        // 模型与 Prompt 治理页；相应请求封装见 api/admin-ai.ts。
        path: '/governance/models',
        name: 'GovernanceModels',
        component: () => import('@/views/governance/ModelsSkeleton.vue'),
        meta: {
          title: '模型 / Prompt',
          requiresAuth: true,
          prototypeGroup: '平台治理',
          prototypePage: 'models.html'
        }
      },
      {
        // MCP 治理页；工具注册表读取封装见 api/admin-mcp.ts。
        path: '/governance/mcp',
        name: 'GovernanceMcp',
        component: () => import('@/views/governance/McpSkeleton.vue'),
        meta: {
          title: 'MCP 工具策略',
          requiresAuth: true,
          prototypeGroup: '平台治理',
          prototypePage: 'mcp.html'
        }
      },
      {
        // 原型 admin/health.html · Day60 设计骨架
        path: '/governance/health',
        name: 'GovernanceHealth',
        component: () => import('@/views/governance/HealthSkeleton.vue'),
        meta: {
          title: '健康与任务',
          requiresAuth: true,
          prototypeGroup: '平台治理',
          prototypePage: 'health.html'
        }
      },
      {
        // 原型 admin/audit.html · Day60 设计骨架
        path: '/governance/audit',
        name: 'GovernanceAudit',
        component: () => import('@/views/governance/AuditSkeleton.vue'),
        meta: {
          title: '审计日志',
          requiresAuth: true,
          prototypeGroup: '平台治理',
          prototypePage: 'audit.html'
        }
      },
      {
        // 原型 admin/analytics.html · P2 设计骨架
        path: '/governance/analytics',
        name: 'GovernanceAnalytics',
        component: () => import('@/views/governance/AnalyticsSkeleton.vue'),
        meta: {
          title: '搜索分析',
          requiresAuth: true,
          prototypeGroup: '平台治理',
          prototypePage: 'analytics.html'
        }
      },
      {
        path: '/demo/table',
        name: 'DemoTable',
        component: () => import('@/views/demo/TableDemo.vue'),
        meta: { title: '表格示例', requiresAuth: true }
      },
      {
        path: '/demo/form',
        name: 'DemoForm',
        component: () => import('@/views/demo/FormDemo.vue'),
        meta: { title: '基础表单', requiresAuth: true }
      },
      {
        path: '/demo/advanced-form',
        name: 'DemoAdvancedForm',
        component: () => import('@/views/demo/AdvancedComponentsDemo.vue'),
        meta: { title: '高级组件示例', requiresAuth: true }
      },
      {
        path: '/profile',
        name: 'Profile',
        component: () => import('@/views/Profile.vue'),
        meta: { title: '个人中心', requiresAuth: true, hidden: true }
      },
      {
        path: '/icons',
        name: 'IconsView',
        component: () => import('@/views/IconsView.vue'),
        meta: { title: '图标库', requiresAuth: true }
      },
      {
        path: '/images',
        name: 'ImageManager',
        component: () => import('@/views/ImageManager.vue'),
        meta: { title: '图库管理', icon: 'mdi:image-multiple' }
      }
    ]
  },
  {
    path: '/:pathMatch(.*)*',
    name: 'NotFound',
    component: () => import('@/views/NotFound.vue'),
    meta: { title: '404', hidden: true }
  }
];
