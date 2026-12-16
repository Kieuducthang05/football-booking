import { test, expect } from '@playwright/test'
import { existsSync, writeFileSync } from 'node:fs'
import { preview } from 'vite'

const { DEMO_PORT, DEMO_DIR, DEMO_DATE: date } = process.env
const password = 'Demo-password-123!'
const email = id => 'demo' + id + '@example.com'
const button = (page, name) => page.getByRole('button', { name, exact: true })
const response = (page, path, method = 'POST') => page.waitForResponse(r =>
  new URL(r.url()).pathname === path && r.request().method() === method)
let ui

test.beforeAll(async ({ browser }) => {
  expect(DEMO_PORT).toMatch(/^\d+$/)
  console.log('Chromium', browser.version(), date)
  ui = await preview({ preview: {
    host: 'localhost', port: 5173, strictPort: true,
    proxy: { '/api': 'http://127.0.0.1:' + DEMO_PORT },
  } })
})
test.afterAll(async () => { await ui?.close() })

async function advance(signal) {
  const file = DEMO_DIR + '/' + signal
  writeFileSync(file, '')
  await expect.poll(() => existsSync(file + '.ok')).toBe(true)
}

async function login(page, id) {
  await page.goto('/login')
  await page.locator('input[name=email]').fill(email(id))
  await page.locator('input[name=password]').fill(password)
  const auth = response(page, '/api/auth/login')
  await button(page, 'Đăng nhập').click()
  const { accessToken } = await (await auth).json()
  await expect(page).toHaveURL(id === 1 ? /\/owner$/ : /\/fields$/)
  return accessToken
}

async function api(page, path, token, data, status = 200) {
  const result = await page.request.fetch('/api/' + path, {
    method: data === undefined ? 'GET' : 'POST', data,
    headers: token ? { Authorization: 'Bearer ' + token } : {},
  })
  expect(result.status(), path).toBe(status)
  if (status === 200) return result.json()
}

async function select(page, hour = '06', search = false) {
  if (search) {
    await page.getByRole('link', { name: 'Demo', exact: true }).click()
    await page.getByRole('link', { name: 'Xem ca còn trống' }).click()
    await page.getByLabel('Ngày đặt sân').fill(date)
  } else {
    await page.goto('/booking?stadiumId=1&date=' + date)
  }
  await page.getByRole('button', { name: new RegExp(hour + ':00.*1 sân còn trống') }).click()
  await page.getByRole('radio', { name: /Field/ }).click()
  await page.locator('input[name=contactPhone]').fill('+84901234567')
}

async function submit(page) {
  const created = response(page, '/api/bookings')
  await button(page, 'Xác nhận đặt sân').click()
  return created
}

async function detail(page, result) {
  expect(result.status()).toBe(201)
  const booking = await result.json()
  expect(booking).toMatchObject({ bookingDate: date, fieldId: 1, status: 'PENDING_PAYMENT' })
  await page.getByRole('link', { name: 'Chi tiết và thanh toán' }).click()
  await expect(page.getByText('Chờ thanh toán', { exact: true })).toBeVisible()
  return booking
}

async function create(page, hour, search) {
  await select(page, hour, search)
  return detail(page, await submit(page))
}

async function checkout(page, booking, outcome = 'SUCCESS') {
  const paid = response(page, '/api/demo/bookings/' + booking.id + '/checkout')
  await page.getByRole('combobox', { name: 'Kết quả mô phỏng' }).selectOption(outcome)
  await button(page, 'Thanh toán mô phỏng').click()
  const result = await paid
  expect(result.status()).toBe(200)
  if (outcome === 'SUCCESS') await expect(page.getByText('Đã xác nhận', { exact: true })).toBeVisible()
  else await expect(page.getByText(/Chưa rõ kết quả do quá thời gian/)).toBeVisible()
  return result.json()
}

test('DT-25 online through completion and history', async ({ page }) => {
  await login(page, 2)
  const booking = await create(page, '06', true)
  await checkout(page, booking)
  await advance('complete')
  await page.getByRole('link', { name: 'Lịch đặt của tôi', exact: true }).first().click()
  const card = page.getByRole('article').filter({ hasText: booking.bookingCode })
  await expect(card.getByText('Hoàn thành', { exact: true })).toBeVisible()
  await card.getByRole('link', { name: 'Xem chi tiết' }).click()
  await expect(page.getByText('Đã thanh toán mô phỏng.')).toBeVisible()
})

test('DT-26 expiry and rebooking', async ({ page, browser }) => {
  const token = await login(page, 2)
  const original = await create(page)
  await advance('expire')
  await page.reload()
  await expect(page.getByText('Đã hết hạn', { exact: true }).first()).toBeVisible()
  expect((await api(page, 'bookings/' + original.id, token)).status).toBe('EXPIRED')
  const other = await browser.newPage()
  await login(other, 3)
  const replacement = await create(other)
  expect(replacement.slotTemplateId).toBe(original.slotTemplateId)
  expect(replacement.id).not.toBe(original.id)
  await other.close()
})

async function cancel(page, owner = false) {
  await button(page, 'Hủy booking').click()
  const dialog = page.getByRole('dialog')
  if (owner) await dialog.getByLabel('Lý do hủy').fill('Pitch repair')
  await button(dialog, 'Hủy booking').click()
  await expect(page.getByText('Đã hủy', { exact: true })).toBeVisible()
}

async function refund(page, token, admin, booking, amount) {
  const read = () => api(page, 'bookings/' + booking.id, token)
  const before = await read()
  expect(before.status).toBe('CANCELLED')
  const [intent] = before.paymentSummary.refunds
  expect(intent).toMatchObject({ status: 'REFUND_PENDING', amount })
  const run = async () => expect((await api(page, 'demo/jobs/refund/run', admin, {})).processed).toBe(1)
  await run()
  await api(page, 'demo/refunds/' + intent.id + '/observations', admin,
    { commandKey: 'gate_refund_' + intent.id, outcome: 'ACK_SUCCESS' })
  await run()
  expect((await read()).paymentSummary.refunds).toMatchObject([{ status: 'REFUNDED', amount }])
  await page.goto('/bookings/' + booking.id)
  await expect(page.getByText(/Đã hoàn mô phỏng/)).toBeVisible()
}

test('DT-27 cancellations, refunds and late payment', async ({ page, browser }) => {
  const token = await login(page, 2)
  const { accessToken: admin } = await api(page, 'auth/login', null, { email: email(4), password })
  await create(page)
  await cancel(page)
  const paid = await create(page)
  await checkout(page, paid)
  await cancel(page)
  await refund(page, token, admin, paid, 75000)
  const full = await create(page)
  await checkout(page, full)
  const owner = await browser.newPage()
  await login(owner, 1)
  await owner.goto('/owner/bookings/' + full.id)
  await cancel(owner, true)
  await owner.close()
  await refund(page, token, admin, full, 150000)
  const late = await create(page)
  const { paymentId, attemptId } = await checkout(page, late, 'TIMEOUT')
  await cancel(page)
  const other = await browser.newPage()
  const foreign = await login(other, 3)
  const replacement = await create(other)
  await api(page, 'demo/payments/' + paymentId + '/observations?attemptId=' + attemptId,
    token, { commandKey: 'late_gate_success', outcome: 'SUCCESS' })
  await refund(page, token, admin, late, 150000)
  expect((await api(other, 'bookings/' + replacement.id, foreign)).status).toBe('PENDING_PAYMENT')
  await other.reload()
  await expect(other.getByRole('timer')).toBeVisible()
  await other.close()
})

async function offline(page, hour) {
  await page.goto('/owner/bookings')
  await button(page, 'Tạo booking offline').click()
  await page.locator('#offline-customer-id').fill('2')
  await page.locator('#offline-field').selectOption('1')
  await page.locator('#offline-date').fill(date)
  await page.locator('#offline-contact-name').fill('Demo')
  await page.locator('#offline-contact-phone').fill('+84901234567')
  await page.getByRole('button', { name: new RegExp('^' + hour + ':00.*Còn trống') }).click()
  const created = response(page, '/api/owner/bookings')
  await button(page, 'Tạo booking chưa thanh toán').click()
  const result = await created
  expect(result.status()).toBe(201)
  const booking = await result.json()
  expect(booking.source).toBe('OFFLINE_BOOKING')
  await page.goto('/owner/bookings/' + booking.id)
  await expect(page.getByText('Chưa thu tiền', { exact: true })).toBeVisible()
  return booking.id
}

test('DT-28 owner policy, offline cash and unpaid completion', async ({ page }) => {
  await login(page, 1)
  await page.goto('/owner/stadiums/1')
  await page.getByLabel('Tỷ lệ hoàn 2').fill('80')
  await button(page, 'Lưu phiên bản mới').click()
  await expect(page.getByText('Đã lưu phiên bản 2.')).toBeVisible()
  const paid = await offline(page, '06')
  await button(page, 'Ghi nhận thu tiền').click()
  await page.getByLabel('Mã biên nhận').fill('DEMO-09')
  await page.getByLabel('Lý do thu').fill('Thu tại sân')
  await button(page, 'Xác nhận đã thu').click()
  await expect(page.getByText('Đã thu tiền', { exact: true })).toBeVisible()
  const unpaid = await offline(page, '07')
  await advance('manual')
  await page.goto('/owner/bookings/' + paid)
  const finish = 'Đánh dấu hoàn thành'
  await button(page, finish).click()
  await button(page.getByRole('dialog'), finish).click()
  await expect(page.getByText('Đã hoàn tất booking', { exact: true })).toBeVisible()
  await advance('complete')
  await page.goto('/owner/bookings/' + unpaid)
  await expect(page.getByText('Hoàn thành', { exact: true })).toBeVisible()
  await expect(page.getByText('Chưa thu tiền', { exact: true })).toBeVisible()
})

test('DT-29 two contexts, access control and navigation', async ({ page, browser }) => {
  const other = await browser.newPage()
  const pages = [page, other]
  const tokens = await Promise.all(pages.map((p, i) => login(p, i + 2)))
  await Promise.all(pages.map(p => select(p)))
  const results = await Promise.all(pages.map(submit))
  expect(results.map(r => r.status()).sort()).toEqual([201, 409])
  const i = results.findIndex(r => r.status() === 201)
  const winner = pages[i]
  const booking = await detail(winner, results[i])
  await expect(pages[1-i].getByText(/Sân này vừa được người khác đặt/)).toBeVisible()
  const route = 'demo/bookings/' + booking.id + '/checkout'
  const command = { outcome: 'SUCCESS', commandKey: 'denied_gate' }
  await api(page, route, null, command, 401)
  await api(page, route, tokens[1-i], command, 404)
  const writes = []
  winner.on('request', req => {
    if (req.method() === 'POST' && req.url().includes('/bookings')) writes.push(new URL(req.url()).pathname)
  })
  await checkout(winner, booking)
  await winner.reload()
  await expect(winner.getByText('Đã thanh toán mô phỏng.')).toBeVisible()
  await winner.goBack()
  await winner.goto('/bookings/' + booking.id)
  await expect(winner.getByText('Đã xác nhận', { exact: true })).toBeVisible()
  expect(writes).toEqual(['/api/' + route])
  await other.close()
})
