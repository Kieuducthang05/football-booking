import assert from 'node:assert/strict'
import { chromium, expect } from '@playwright/test'
import { preview } from 'vite'

const [port, pending, partial, full] = process.argv.slice(2)
for (const arg of [port, pending, partial, full]) assert.match(arg, /^\d+$/)
const ui = await preview({
  preview: { host: 'localhost', port: 5173, strictPort: true, proxy: { '/api': 'http://127.0.0.1:' + port } },
})
const browser = await chromium.launch()
let page
const patches = []
async function login(id) {
  page = await browser.newPage({ baseURL: 'http://localhost:5173' })
  page.on('request', r => {
    if (r.method() === 'PATCH' && r.url().endsWith('/cancel')) patches.push(r)
  })
  await page.goto('/login')
  await page.locator('input[name="email"]').fill('demo' + id + '@example.com')
  await page.locator('input[name="password"]').fill('Demo-password-123!')
  await page.getByRole('button', { name: 'Đăng nhập', exact: true }).click()
  await page.waitForURL(url => url.pathname !== '/login')
}
async function cancel(id, message, owner = false) {
  await page.goto((owner ? '/owner' : '') + '/bookings/' + id)
  const button = { name: 'Hủy booking', exact: true }
  await page.getByRole('button', button).click()
  const dialog = page.getByRole('dialog')
  await expect(dialog.getByText(message)).toBeVisible()
  const confirm = dialog.getByRole('button', button)
  if (owner) {
    await expect(confirm).toBeDisabled()
    await dialog.getByLabel('Lý do hủy').fill('Pitch repair')
  }
  await confirm.click()
  const cancelled = page.getByText('Đã hủy', { exact: true })
  await expect(cancelled).toBeVisible()
  if (id === partial) await expect(page.getByText(/Đang chờ hoàn.*75\.000/)).toBeVisible()
  await page.reload()
  await expect(cancelled).toBeVisible()
  await expect(page.getByRole('button', button)).toHaveCount(0)
  console.log('BD05 Chromium', browser.version(), owner ? 'owner' : 'customer', message, 'cancel + reload OK')
}
try {
  await login(2)
  await cancel(pending, /Chưa ghi nhận thanh toán/)
  await cancel(partial, /Được hoàn 75\.000/)
  await page.close()
  await login(1)
  await cancel(full, /Được hoàn 150\.000/, true)
  assert.equal(patches.length, 3)
  for (const request of patches) assert.ok(request.headers()['cancellation-preview'])
} catch (error) {
  await page.screenshot({ path: '../backend/target/bd05-failure.png', fullPage: true })
  throw error
} finally {
  await browser.close()
  await ui.close()
}
