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
        meta: { title: '工作台', requiresAuth: true }
      },
      {
        path: '/dashboard/analysis',
        name: 'DashboardAnalysis',
        component: () => import('@/views/Dashboard.vue'),
        meta: { title: '分析页', requiresAuth: true }
      },
      {
        path: '/dashboard/monitor',
        name: 'DashboardMonitor',
        component: () => import('@/views/Dashboard.vue'),
        meta: { title: '监控页', requiresAuth: true }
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
        component: () => import('@/views/Dashboard.vue'),
        meta: { title: '角色管理', requiresAuth: true }
      },
      {
        path: '/system/menu',
        name: 'SystemMenu',
        component: () => import('@/views/Dashboard.vue'),
        meta: { title: '菜单管理', requiresAuth: true }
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
        // 原型 admin/product-edit.html；后端暂无商品写接口，本页为**只读详情**，
        // 故标题用「商品详情」而非原型的「商品编辑」，并从列表页进入（不进菜单）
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
