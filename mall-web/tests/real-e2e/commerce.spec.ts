import { expect, test } from '@playwright/test'

test('real API: login → add to cart → checkout → mock payment → persisted order', async ({ page, request }) => {
  test.setTimeout(120_000)
  const suffix = `${Date.now()}`
  const username = `e2e_${suffix}`
  const password = `E2e_${suffix}!`
  const phone = `199${suffix.slice(-8)}`
  const registration = await request.post('/api/v1/auth/register', {
    data: { username, password, phone, agree: true },
  })
  expect(registration.status(), await registration.text()).toBe(201)
  const session = (await registration.json()).data
  const headers = { Authorization: `Bearer ${session.accessToken}` }
  const address = await request.post('/api/v1/users/me/addresses', {
    headers,
    data: {
      receiver: '自动化测试', phone, provinceCode: '310000', cityCode: '310100',
      districtCode: '310115', detail: '演示地址一号（自动化测试）', isDefault: true,
    },
  })
  expect(address.status(), await address.text()).toBe(201)
  const productId = process.env.E2E_PRODUCT_ID || '88010001'
  const product = await request.get(`/api/v1/products/${productId}`)
  expect(product.status()).toBe(200)

  await page.goto('/login')
  await page.locator('#login-account').fill(username)
  await page.locator('#login-password').fill(password)
  await page.getByRole('button', { name: '登 录' }).click()
  await expect(page).not.toHaveURL(/\/login/)
  await page.goto(`/product/${productId}`)
  await page.getByRole('button', { name: '加入购物车', exact: true }).click()
  await expect(page.getByText(/已加入购物车/)).toBeVisible()
  await page.goto('/cart')
  await expect(page.locator('.assistant-drawer')).toBeHidden()
  await page.getByRole('button', { name: /去结算/ }).click()
  await page.getByRole('button', { name: '提交订单', exact: true }).click()
  await expect(page).toHaveURL(/\/pay-result\//)
  await page.getByRole('button', { name: '立即支付', exact: true }).click()
  await expect(page.getByRole('heading', { name: '支付成功', exact: true })).toBeVisible()
  await page.getByRole('link', { name: '查看订单', exact: true }).click()
  await expect(page).toHaveURL(/\/orders\//)
  const orderId = new URL(page.url()).pathname.split('/').pop()
  const persisted = await request.get(`/api/v1/orders/${orderId}`, { headers })
  expect(persisted.status()).toBe(200)
  expect((await persisted.json()).data.status).toBe('PAID')
  await page.reload()
  await expect(page.getByText('订单详情', { exact: true })).toBeVisible()
})
