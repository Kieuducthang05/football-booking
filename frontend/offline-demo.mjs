import assert from 'node:assert/strict'
import { once } from 'node:events'
import { chromium, expect } from '@playwright/test'
import { preview } from 'vite'

const [port, date] = process.argv.slice(2)
assert.match(port, /^\d+$/)
assert.match(date, /^\d{4}-\d\d-\d\d$/)
const ui = await preview({
  preview: { host: 'localhost', port: 5173, strictPort: true, proxy: { '/api': 'http://127.0.0.1:' + port } },
})
const browser = await chromium.launch()
const page = await browser.newPage({ baseURL: 'http://localhost:5173', timezoneId: 'America/Los_Angeles' })
const button = name => page.getByRole('button', { name, exact: true })
const finish = 'Đánh dấu hoàn thành'
const pay = 'Ghi nhận thu tiền'
let patches = 0
page.on('request', req => { if (req.method() === 'PATCH') patches++ })
try {
  await page.goto('/login')
  await page.locator('input[name="email"]').fill('demo1@example.com')
  await page.locator('input[name="password"]').fill('Demo-password-123!')
  await button('Đăng nhập').click()
  await page.waitForURL(url => url.pathname !== '/login')
  await page.goto('/owner/bookings')
  await button('Tạo booking offline').click()
  await page.locator('#offline-customer-id').fill('2')
  await page.locator('#offline-field').selectOption('1')
  await page.locator('#offline-date').fill(date)
  await page.locator('#offline-contact-name').fill('Demo')
  await page.locator('#offline-contact-phone').fill('+84901234567')
  await page.getByRole('button', { name: /^06:00.*Còn trống/ }).click()
  const created = page.waitForResponse(r => r.url().endsWith('/api/owner/bookings') && r.request().method() === 'POST')
  await button('Tạo booking chưa thanh toán').click()
  const response = await created
  assert.equal(response.status(), 201)
  const booking = await response.json()
  assert.equal(booking.source, 'OFFLINE_BOOKING')
  await page.goto('/owner/bookings/' + booking.id)
  await expect(page.getByText('Chưa thu tiền', { exact: true })).toBeVisible()
  await expect(button(finish)).toHaveCount(0)
  await button(pay).click()
  await page.getByLabel('Mã biên nhận').fill('DEMO-01')
  await page.getByLabel('Lý do thu').fill('Thu tại sân')
  await button('Xác nhận đã thu').click()
  const paid = page.getByText('Đã thu tiền', { exact: true })
  await expect(paid).toBeVisible()
  await page.reload()
  await expect(paid).toBeVisible()
  await expect(button(pay)).toHaveCount(0)
  await expect(button(finish)).toHaveCount(0)
  console.log('BD07 Chromium', browser.version(), 'America/Los_Angeles owner create, collect and reload OK, ready for endAt')
  await once(process.stdin, 'data')
  process.stdin.pause()
  await page.reload()
  await button(finish).click()
  await page.getByRole('dialog').getByRole('button', { name: finish }).click()
  await expect(page.getByText('Đã hoàn tất booking', { exact: true })).toBeVisible()
  await page.reload()
  await expect(paid).toBeVisible()
  await expect(button(finish)).toHaveCount(0)
  await expect(button('Hủy booking')).toHaveCount(0)
  assert.equal(patches, 2)
  console.log('BD07 Owner manual completion at endAt, paid evidence after reload, two PATCH requests OK')
} catch (error) {
  await page.screenshot({ path: '../backend/target/bd07-failure.png', fullPage: true })
  throw error
} finally {
  await browser.close()
  await ui.close()
}
