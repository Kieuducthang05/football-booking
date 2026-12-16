// Local presentation only. No intercepts, persisted sessions or external gateway.
import { chromium, expect } from '@playwright/test'
import { preview } from 'vite'
import { mkdir } from 'node:fs/promises'
import { setTimeout as delay } from 'node:timers/promises'

const [mode, code] = process.argv.slice(2)
if (!['story', 'read', 'serve'].includes(mode) || (mode === 'read' && !code))
  throw Error('Use story [--headed], read <bookingCode>, or serve')

const baseURL = 'http://localhost:5173'
const server = await preview({ preview: {
  host: 'localhost', port: 5173, strictPort: true,
  proxy: { '/api': 'http://127.0.0.1:18080' },
} })
const account = n => ({ email: 'demo' + n + '@example.com', password: 'Demo-password-123!' })
const button = (page, name) => page.getByRole('button', { name, exact: true })
const dir = '../backend/target/report-' + Date.now()
let browser
try {
  const caps = await (await fetch(baseURL + '/api/capabilities')).json()
  expect(caps).toMatchObject({ paymentMode: 'MOCK', mockCheckout: true, mockRefunds: true })
  if (mode === 'serve') {
    console.log(baseURL + '/login')
    await new Promise(resolve => process.once('SIGINT', resolve))
  } else {
    browser = await chromium.launch({ headless: !process.argv.includes('--headed') })
    await mkdir(dir)
    console.log('Chromium', browser.version(), dir)
    await run()
  }
} finally {
  await browser?.close()
  await server.close()
}

async function login(n) {
  const page = await browser.newPage({ baseURL, viewport: { width: 1440, height: 1000 } })
  page.setDefaultTimeout(12000)
  await page.goto('/login')
  await page.locator('input[name=email]').fill(account(n).email)
  await page.locator('input[name=password]').fill(account(n).password)
  const auth = page.waitForResponse('**/api/auth/login')
  await button(page, 'Đăng nhập').click()
  const token = (await (await auth).json()).accessToken
  await page.waitForURL(n === 1 ? '**/owner' : '**/fields')
  return { page, token }
}

async function api(path, token, body) {
  const response = await fetch(baseURL + '/api/' + path, {
    method: body ? 'POST' : 'GET', redirect: 'error',
    headers: { 'Content-Type': 'application/json', ...(token && { Authorization: 'Bearer ' + token }) },
    body: JSON.stringify(body),
  })
  expect(response.status, path).toBe(200)
  return response.json()
}

async function run() {
  const { page, token } = await login(2)
  const read = () => api('bookings/1', token)
  async function capture(p, label) {
    await p.screenshot({ path: dir + '/' + label + '.png', fullPage: true })
  }
  async function available(date) {
    await page.goto('/booking?stadiumId=1&date=' + date)
    const slot = page.getByRole('button', { name: /06:00.*1 sân còn trống/ })
    await slot.click()
    await page.getByRole('radio', { name: /Field/ }).click()
    console.log(date, 'Demo / Field 06:00 available')
  }
  async function refunded(bookingCode) {
    const b = await read()
    expect(b).toMatchObject({ id: 1, bookingCode, fieldId: 1, slotTemplateId: 1, status: 'CANCELLED',
      cancellationPolicySnapshot: { policyVersion: 1 },
      paymentSummary: { method: 'MOCK', status: 'PAID', amount: 150000,
        refunds: [{ status: 'REFUNDED', amount: 75000 }] } })
    await page.goto('/bookings/1')
    await expect(page.getByText(/Đã hoàn mô phỏng.*75.000/)).toBeVisible()
    await capture(page, 'refunded')
    console.log(b.id, b.bookingCode, b.bookingDate, b.status, JSON.stringify(b.paymentSummary))
    await available(b.bookingDate)
    await capture(page, 'released')
  }
  if (mode === 'read') return refunded(code)

  const date = new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Ho_Chi_Minh' })
    .format(Date.now() + 5 * 86400000)
  const { page: owner } = await login(1)
  await owner.goto('/owner/stadiums/1')
  const tier = owner.getByLabel('Tỷ lệ hoàn 2')
  await expect(tier).toHaveValue('50')
  await expect(owner.getByLabel('Mốc phút 2')).toHaveValue('60')
  await tier.scrollIntoViewIfNeeded()
  const start = Date.now()
  const at = seconds => delay(Math.max(0, start + seconds * 1000 - Date.now()))
  console.log('Policy 60 min / 50%')
  await capture(owner, 'policy')
  await at(7)
  await page.bringToFront()
  await available(date)
  await capture(page, 'available')
  await at(15)
  await page.locator('input[name=contactPhone]').fill('+84901234567')
  const created = page.waitForResponse(r => r.url().endsWith('/api/bookings') && r.request().method() === 'POST')
  await button(page, 'Xác nhận đặt sân').click()
  const result = await created
  expect(result.status()).toBe(201)
  const booking = await result.json()
  expect(booking).toMatchObject({ id: 1, bookingDate: date, fieldId: 1, slotTemplateId: 1, status: 'PENDING_PAYMENT' })
  console.log(booking.id, booking.bookingCode, date, booking.status)
  await page.getByRole('link', { name: 'Chi tiết và thanh toán' }).click()
  await page.getByRole('combobox', { name: 'Kết quả mô phỏng' }).selectOption('SUCCESS')
  await at(28)
  await button(page, 'Thanh toán mô phỏng').click()
  await expect(page.getByText('Đã xác nhận', { exact: true })).toBeVisible()
  expect(await read()).toMatchObject({ bookingCode: booking.bookingCode, status: 'CONFIRMED',
    paymentSummary: { method: 'MOCK', status: 'PAID', amount: 150000 } })
  console.log(booking.bookingCode, 'CONFIRMED / MOCK PAID 150000')
  await capture(page, 'confirmed')
  await at(40)
  await button(page, 'Hủy booking').click()
  const dialog = page.getByRole('dialog')
  await expect(dialog.getByText(/Được hoàn.*75.000/)).toBeVisible()
  await capture(page, 'quote')
  await at(50)
  await button(dialog, 'Hủy booking').click()
  await expect(page.getByText('Đã hủy', { exact: true })).toBeVisible()
  const pending = await read()
  expect(pending).toMatchObject({ bookingCode: booking.bookingCode, status: 'CANCELLED',
    paymentSummary: { refunds: [{ status: 'REFUND_PENDING', amount: 75000 }] } })
  const id = pending.paymentSummary.refunds[0].id
  console.log(booking.bookingCode, 'CANCELLED / REFUND_PENDING', id)
  await at(57)
  const admin = (await api('auth/login', null, account(4))).accessToken
  const batch = async () => expect(await api('demo/jobs/refund/run', admin, {})).toMatchObject({ processed: 1, failed: 0 })
  await batch()
  await api('demo/refunds/' + id + '/observations', admin, { outcome: 'ACK_SUCCESS', commandKey: 'report_ack_' + id })
  await batch()
  await page.reload()
  await expect(page.getByText(/Đã hoàn mô phỏng.*75.000/)).toBeVisible()
  await at(70)
  await refunded(booking.bookingCode)
  await at(90)
  console.log('Story seconds', (Date.now() - start) / 1000)
}
