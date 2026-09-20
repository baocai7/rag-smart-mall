import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import AppButton from '@/components/common/AppButton.vue'
import FormErrorSummary from '@/components/common/FormErrorSummary.vue'
import AsyncState from '@/components/common/AsyncState.vue'
import { ApiError } from '@/api/http/error'

describe('AppButton', () => {
  it('does not emit click while loading', async () => {
    const wrapper = mount(AppButton, { props: { loading: true }, slots: { default: '保存' } })
    await wrapper.trigger('click')
    expect(wrapper.emitted('click')).toBeUndefined()
  })
})

describe('FormErrorSummary', () => {
  it('exposes field errors as an alert', async () => {
    const wrapper = mount(FormErrorSummary, {
      props: { errors: { account: '请输入账号' } },
    })
    expect(wrapper.attributes('role')).toBe('alert')
    await wrapper.get('button').trigger('click')
    expect(wrapper.emitted('focusField')?.[0]).toEqual(['account'])
  })
})

describe('AsyncState', () => {
  it('keeps forbidden distinct from empty', () => {
    const wrapper = mount(AsyncState, {
      props: {
        status: 'forbidden',
        error: new ApiError('无权限', { status: 403, code: 'FORBIDDEN', kind: 'http' }),
      },
    })
    expect(wrapper.text()).toContain('没有权限')
  })
})
