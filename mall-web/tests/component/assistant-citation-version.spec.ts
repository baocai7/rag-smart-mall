import { describe, expect, it } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { createMemoryHistory, createRouter } from 'vue-router'
import CitationList from '@/components/ai/CitationList.vue'
import type { Citation } from '@/types/assistant'

async function show(citation: Citation) {
  const router = createRouter({ history: createMemoryHistory(), routes: [{ path: '/', component: { render: () => null } }, { path: '/product/:id', component: { render: () => null } }] })
  await router.push('/'); await router.isReady()
  const wrapper = mount(CitationList, { props: { citations: [citation] }, global: { plugins: [router], stubs: { 'el-icon': true } } })
  return { router, wrapper }
}

describe('citation snapshot version presentation', () => {
  it('shows the cited version without claiming it is the active version and keeps the product link', async () => {
    const { router, wrapper } = await show({ sourceFile: '合成旧资料', version: 2, page: '3', productId: '123', snippet: '当时引用快照' })
    try {
      expect(wrapper.text()).toContain('合成旧资料 · 来源版本 v2'); expect(wrapper.text()).toContain('页/节 3'); expect(wrapper.text()).toContain('当时引用快照')
      expect(wrapper.text()).not.toContain('当前生效')
      await wrapper.get('button').trigger('click'); await flushPromises(); expect(router.currentRoute.value.path).toBe('/product/123')
    } finally { wrapper.unmount() }
  })
  it('keeps a source without a product readable while avoiding a new download link', async () => {
    const { router, wrapper } = await show({ sourceFile: '合成FAQ', version: 1, snippet: '旧FAQ证据' })
    try {
      expect(wrapper.get('button').attributes('disabled')).toBeDefined(); expect(wrapper.text()).toContain('来源版本 v1'); expect(wrapper.text()).toContain('旧FAQ证据')
      expect(wrapper.find('a').exists()).toBe(false); expect(router.currentRoute.value.path).toBe('/')
    } finally { wrapper.unmount() }
  })
  it('does not label a citation with no recorded version as v0 or current', async () => {
    const { wrapper } = await show({ sourceFile: '合成未知版本', page: '4' })
    try { expect(wrapper.text()).toContain('合成未知版本'); expect(wrapper.text()).toContain('页/节 4'); expect(wrapper.text()).not.toContain('来源版本'); expect(wrapper.text()).not.toContain('当前') }
    finally { wrapper.unmount() }
  })
})
