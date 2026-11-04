import { describe, expect, it } from 'vitest'
import { createApp, nextTick } from 'vue'
import { createMemoryHistory, createRouter } from 'vue-router'
import { routes } from '@/router/routes'
import CatalogTabs from '@/views/catalog/CatalogTabs.vue'
import CategoryList from '@/views/catalog/CategoryList.vue'
import BrandList from '@/views/catalog/BrandList.vue'
import AttributeList from '@/views/catalog/AttributeList.vue'
import ProductList from '@/views/catalog/ProductList.vue'

describe('B02 商品目录 (catalog.html) 统一导航与 B03/B05 跨模块联动', () => {
  const mainRoute = routes.find((r) => r.path === '/')
  const children = mainRoute?.children || []

  it('B02 与 B05 相关路由均已正确注册并归属于商品与目录', () => {
    const categoryRoute = children.find((r) => r.path === '/catalog/categories')
    const brandRoute = children.find((r) => r.path === '/catalog/brands')
    const attributeRoute = children.find((r) => r.path === '/catalog/attributes')
    const productRoute = children.find((r) => r.path === '/catalog/products')
    const indexSyncRoute = children.find((r) => r.path === '/index-sync')

    expect(categoryRoute).toBeDefined()
    expect(categoryRoute?.meta?.title).toBe('分类管理')

    expect(brandRoute).toBeDefined()
    expect(brandRoute?.meta?.title).toBe('品牌管理')

    expect(attributeRoute).toBeDefined()
    expect(attributeRoute?.meta?.title).toBe('属性管理')

    expect(productRoute).toBeDefined()
    expect(productRoute?.meta?.title).toBe('商品管理')

    expect(indexSyncRoute).toBeDefined()
    expect(indexSyncRoute?.meta?.title).toBe('索引同步')
    expect(indexSyncRoute?.meta?.prototypeGroup).toBe('商品与目录')
  })

  it('CatalogTabs 组件挂载时正确渲染三项标签页及链接', async () => {
    const router = createRouter({
      history: createMemoryHistory(),
      routes: [
        { path: '/catalog/categories', component: { template: '<div>分类树</div>' } },
        { path: '/catalog/brands', component: { template: '<div>品牌</div>' } },
        { path: '/catalog/attributes', component: { template: '<div>属性模板</div>' } },
      ],
    })

    await router.push('/catalog/categories')
    await router.isReady()

    const container = document.createElement('div')
    const app = createApp(CatalogTabs)
    app.use(router)
    app.mount(container)

    const tabs = container.querySelectorAll('[role="tab"]')
    expect(tabs.length).toBe(3)
    expect(tabs[0].textContent?.trim()).toBe('商品分类树')
    expect(tabs[1].textContent?.trim()).toBe('品牌库')
    expect(tabs[2].textContent?.trim()).toBe('属性规格模板')

    expect(Array.from(tabs, (tab) => tab.getAttribute('href'))).toEqual(['/catalog/categories', '/catalog/brands', '/catalog/attributes'])

    // 默认在 /catalog/categories 下激活第一项
    expect(tabs[0].classList.contains('active')).toBe(true)
    expect(tabs[1].classList.contains('active')).toBe(false)
    expect(tabs[2].classList.contains('active')).toBe(false)
    expect(tabs[0].getAttribute('aria-selected')).toBe('true')
    expect(tabs[1].getAttribute('aria-selected')).toBe('false')

    // 路由切换至品牌 /catalog/brands
    await router.push('/catalog/brands')
    await nextTick()
    expect(tabs[0].classList.contains('active')).toBe(false)
    expect(tabs[1].classList.contains('active')).toBe(true)
    expect(tabs[2].classList.contains('active')).toBe(false)
    expect(tabs[1].getAttribute('aria-selected')).toBe('true')

    // 路由切换至属性模板 /catalog/attributes
    await router.push('/catalog/attributes')
    await nextTick()
    expect(tabs[0].classList.contains('active')).toBe(false)
    expect(tabs[1].classList.contains('active')).toBe(false)
    expect(tabs[2].classList.contains('active')).toBe(true)
    expect(tabs[2].getAttribute('aria-selected')).toBe('true')

    app.unmount()
  })

  it('B02 模块三大列表视图 (CategoryList, BrandList, AttributeList) 均导出有效 SFC 定义', () => {
    expect(CategoryList).toBeDefined()
    expect(typeof CategoryList).toBe('object')

    expect(BrandList).toBeDefined()
    expect(typeof BrandList).toBe('object')

    expect(AttributeList).toBeDefined()
    expect(typeof AttributeList).toBe('object')
  })

  it('B03 ProductList 视图组件正确导出并对齐原型规范', () => {
    expect(ProductList).toBeDefined()
    expect(typeof ProductList).toBe('object')
  })
})
