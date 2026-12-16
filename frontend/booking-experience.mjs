// BookingExperienceBrowserIT runs this against a marked, disposable demo DB.
import assert from 'node:assert/strict'
import { chromium, expect } from '@playwright/test'
import { preview } from 'vite'

const [port, date] = process.argv.slice(2)
assert.match(port, /^\d+$/)
assert.match(date, /^\d{4}-\d{2}-\d{2}$/)
const target = 'http://127.0.0.1:' + port
const ui = await preview({
  preview: { host: 'localhost', port: 5173, strictPort: true, proxy: { '/api': target } },
})
const browser = await chromium.launch()
const page = await browser.newPage({ baseURL: 'http://localhost:5173', timezoneId: 'America/Los_Angeles' })
const button = name => page.getByRole('button', { name, exact: true })
const schedule = '/booking?stadiumId=1&date=' + date
const slot = page.getByRole('button', { name: /06:00.*07:00.*1 sân còn trống/ })
const writes = []
page.on('request', r => {
  if (['POST', 'PATCH'].includes(r.method()) && r.url().includes('/bookings')) writes.push(new URL(r.url()).pathname)
})
function response(path, method = 'GET') {
  return page.waitForResponse(r => new URL(r.url()).pathname === path && r.request().method() === method)
}

async function admin(path, body, token) {
  const result = await fetch(target + '/api/' + path, {
    method: 'POST', headers: { 'Content-Type': 'application/json', ...(token && { Authorization: 'Bearer ' + token }) },
    body: JSON.stringify(body),
  })
  assert.equal(result.status, 200)
  return result.json()
}

try {
  await page.goto('/login')
  await page.locator('input[name="email"]').fill('demo2@example.com')
  await page.locator('input[name="password"]').fill('Demo-password-123!')
  await button('Đăng nhập').click()
  await page.waitForURL(url => url.pathname !== '/login')
  await page.goto(schedule)
  await slot.click()
  await page.getByRole('radio', { name: /Field/ }).click()
  await page.locator('input[name="contactPhone"]').fill('+84901234567')
  const creation = response('/api/bookings', 'POST')
  const occupied = response('/api/stadiums/1/availability')
  await button('Xác nhận đặt sân').click()
  const booking = await (await creation).json()
  assert.equal(booking.status, 'PENDING_PAYMENT')
  assert.equal(booking.slotTemplateId, 1)
  assert.equal(booking.fieldId, 1)
  assert.equal(booking.bookingDate, date)
  assert.equal(booking.cancellationPolicySnapshot.policyVersion, 1)
  const shifts = await (await occupied).json()
  assert.equal(shifts.find(s => s.startTime.startsWith('06:'))?.availableFields.length, 0)
  const detail = '/api/bookings/' + booking.id
  console.log('BD08 Chromium', browser.version(), date, '06:00 Field 1 booking', booking.id, 'policy v1 PENDING_PAYMENT + occupied')
  await page.getByRole('link', { name: 'Chi tiết và thanh toán' }).click()
  await expect(page.getByRole('timer')).toContainText(/(10:00|09:\d\d)/)
  await expect(page.getByText('Chờ thanh toán', { exact: true })).toBeVisible()
  await button('Thanh toán mô phỏng').click()
  await expect(page.getByText('Đã xác nhận', { exact: true })).toBeVisible()
  await page.reload()
  await expect(page.getByText('Đã thanh toán mô phỏng.')).toBeVisible()
  await expect(page.getByText('Đã xác nhận', { exact: true })).toBeVisible()
  await button('Hủy booking').click()
  const dialog = page.getByRole('dialog')
  await expect(dialog.getByText(/Được hoàn 75\.000/)).toBeVisible()
  const cancelled = response(detail + '/cancel', 'PATCH')
  const refreshed = response(detail)
  await dialog.getByRole('button', { name: 'Hủy booking' }).click()
  assert.equal((await (await cancelled).json()).id, booking.id)
  const saved = await (await refreshed).json()
  assert.equal(saved.status, 'CANCELLED')
  assert.equal(saved.paymentSummary.status, 'PAID')
  const [refund] = saved.paymentSummary.refunds
  assert.equal(refund.status, 'REFUND_PENDING')
  assert.equal(refund.amount, 75000)
  await expect(page.getByText(/Đang chờ hoàn.*75\.000/)).toBeVisible()
  const { accessToken } = await admin('auth/login', { email: 'demo4@example.com', password: 'Demo-password-123!' })
  const run = async () => assert.equal((await admin('demo/jobs/refund/run', undefined, accessToken)).processed, 1)
  await run()
  await admin('demo/refunds/' + refund.id + '/observations', { commandKey: 'browser_bd08', outcome: 'ACK_SUCCESS' }, accessToken)
  await run()
  await page.reload()
  await expect(page.getByText('Đã hủy', { exact: true })).toBeVisible()
  await expect(page.getByText(/Đã hoàn mô phỏng.*75\.000/)).toBeVisible()
  await expect(button('Hủy booking')).toHaveCount(0)
  await expect(page.getByRole('timer')).toHaveCount(0)
  assert.deepEqual(writes, ['/api/bookings', '/api/demo/bookings/' + booking.id + '/checkout', detail + '/cancel'])
  await page.goBack()
  await expect(page.getByText('Đã hủy', { exact: true })).toBeVisible()
  await page.goto(schedule)
  await slot.click()
  await expect(page.getByRole('radio', { name: /Field/ })).toBeEnabled()
  console.log('BD08 booking', booking.id, 'PAID CONFIRMED reload -> CANCELLED refund', refund.id,
    '75000 PENDING -> ADMIN ACK_SUCCESS REFUNDED reload -> 06:00 Field 1 available')
} catch (error) {
  console.error(page.url(), await page.locator('body').innerText())
  await page.screenshot({ path: '../backend/target/bd08-failure.png', fullPage: true })
  throw error
} finally {
  await browser.close()
  await ui.close()
}
