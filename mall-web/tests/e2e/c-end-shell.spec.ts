import { expect, test } from '@playwright/test'

test('C-end storefront chrome is mounted', async ({ page }) => {
  await page.goto('/')
  await expect(page.getByRole('navigation', { name: '全局导航' })).toBeVisible()
  await expect(page.getByRole('navigation', { name: '全局导航' }).getByRole('link', { name: '商店', exact: true })).toBeVisible()
  await expect(page.locator('.assistant-drawer')).toBeHidden()
  await expect(page.getByRole('heading', { name: /智购商店/ })).toBeVisible()
  await expect(page.getByText('选得更好，也更明白')).toBeVisible()
})
