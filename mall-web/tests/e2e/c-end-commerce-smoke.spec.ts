import { expect, test } from '@playwright/test'

/**
 * C 端商城闭环冒烟（开发期 MSW）。
 * 路径：登录 → 详情加购 → 购物车结算 → 建单 → 模拟支付 → 订单详情。
 * 不覆盖真实后端六开关联调（需独立环境）。
 */
test('commerce loop: login → cart → checkout → mock-pay → order', async ({ page }) => {
  test.setTimeout(120_000)

  await page.goto('/login')
  await page.locator('#login-account').fill('alice')
  await page.locator('#login-password').fill('pass1234')
  await page.getByRole('button', { name: '登 录' }).click()
  await expect(page.getByRole('heading', { name: /智购商店/ })).toBeVisible({ timeout: 15_000 })

  await page.goto('/product/p-1001')
  await expect(page.getByRole('button', { name: '加入购物车' })).toBeVisible({ timeout: 15_000 })
  await page.getByRole('button', { name: '加入购物车' }).click()
  await expect(page.getByText(/已加入购物车/)).toBeVisible({ timeout: 10_000 })

  await page.goto('/cart')
  // 商品页加购可能打开助手抽屉，遮挡结算按钮
  const drawer = page.locator('.assistant-drawer')
  if (await drawer.isVisible().catch(() => false)) {
    await page.keyboard.press('Escape')
    await expect(drawer).toBeHidden({ timeout: 5_000 })
  }
  const checkout = page.getByRole('button', { name: /去结算/ })
  await expect(checkout).toBeVisible({ timeout: 15_000 })
  await checkout.click()

  await expect(page.getByRole('button', { name: '提交订单' })).toBeVisible({ timeout: 15_000 })
  await page.getByRole('button', { name: '提交订单' }).click()

  await expect(page).toHaveURL(/\/pay-result\//, { timeout: 15_000 })
  await expect(page.getByRole('heading', { name: '待支付' })).toBeVisible({ timeout: 10_000 })
  await page.getByRole('button', { name: '立即支付' }).click()
  await expect(page.getByRole('heading', { name: '支付成功' })).toBeVisible({ timeout: 15_000 })

  await page.getByRole('link', { name: '查看订单' }).click()
  await expect(page).toHaveURL(/\/orders\//, { timeout: 10_000 })
  await expect(page.getByText('订单详情')).toBeVisible({ timeout: 10_000 })
})
