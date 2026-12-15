// ExpiryBrowserIT supplies an expired booking with a late charge and a different charge in review.
import assert from 'node:assert/strict'
import { chromium, expect } from '@playwright/test'
import { preview } from 'vite'

const [port, booking] = process.argv.slice(2)
for (const arg of [port, booking]) assert.match(arg, /^\d+$/)
const target = 'http://127.0.0.1:' + port
const ui = await preview({
  preview: { host: 'localhost', port: 5173, strictPort: true, proxy: { '/api': target } },
})
const browser = await chromium.launch()
const page = await browser.newPage({ baseURL: 'http://localhost:5173' })
const commands = []
page.on('request', r => {
  if (r.method() === 'POST' && /refunds|checkout|observations/.test(r.url())) commands.push(r.url())
})
try {
  await page.goto('/login')
  await page.locator('input[name="email"]').fill('demo2@example.com')
  await page.locator('input[name="password"]').fill('Demo-password-123!')
  await page.getByRole('button', { name: 'Đăng nhập', exact: true }).click()
  await page.waitForURL(url => url.pathname !== '/login')
  await page.goto('/bookings/' + booking)
  for (const action of ['initial', 'reload']) {
    if (action === 'reload') await page.reload()
    await expect(page.getByText('Đã hết hạn', { exact: true }).first()).toBeVisible()
    await expect(page.getByText('Đã thanh toán mô phỏng.')).toBeVisible()
    await expect(page.getByText(/Đang chờ hoàn.*150\.000/)).toBeVisible()
    await expect(page.getByText(/giao dịch mô phỏng khác cần kiểm tra/)).toBeVisible()
    await expect(page.getByText(/Chưa rõ kết quả do quá thời gian/)).toHaveCount(0)
    await expect(page.getByRole('button', { name: 'Thanh toán mô phỏng' })).toHaveCount(0)
    console.log('BD06 Chromium', browser.version(), action, 'expired + paid + full pending + review OK')
  }
  assert.deepEqual(commands, [])
} catch (error) {
  await page.screenshot({ path: '../backend/target/bd06-failure.png', fullPage: true })
  throw error
} finally {
  await browser.close()
  await ui.close()
}
