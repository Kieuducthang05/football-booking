// Invoked by MockCheckoutBrowserIT against a disposable, marked PostgreSQL database.
import { chromium, expect } from '@playwright/test'
import { preview } from 'vite'
import assert from 'node:assert/strict'

const [port, date] = process.argv.slice(2)
assert.match(port, /^\d+$/)
const target = 'http://127.0.0.1:' + port
const ui = await preview({
  preview: { host: 'localhost', port: 5173, strictPort: true, proxy: { '/api': target } },
})
const browser = await chromium.launch()
const page = await browser.newPage({ baseURL: 'http://localhost:5173' })
page.setDefaultTimeout(12000)
const posts = []
page.on('request', request => {
  if (request.url().endsWith('/checkout') && request.method() === 'POST') posts.push(request.postDataJSON())
})
page.on('response', r => {
  if (r.status() >= 400) console.log('HTTP', r.status(), new URL(r.url()).pathname)
})
const button = name => page.getByRole('button', { name, exact: true })
const scenario = page.getByRole('combobox', { name: 'Kết quả mô phỏng' })
const checkPaid = async () => {
  await expect(page.getByText('Đã thanh toán mô phỏng.')).toBeVisible()
  await expect(page.getByText('Đã xác nhận', { exact: true })).toBeVisible()
  await expect(page.getByText('PAID', { exact: true })).toBeVisible()
  await expect(scenario).toHaveCount(0)
}
async function book(slot) {
  await page.goto('/booking?stadiumId=1&fieldId=1&slotId=' + slot + '&date=' + date)
  await page.locator('input[name="contactPhone"]').fill('+84901234567')
  await button('Xác nhận đặt sân').click()
  await page.getByRole('link', { name: 'Chi tiết và thanh toán' }).click()
  await expect(page.getByText('Thanh toán mô phỏng — không phát sinh giao dịch thật')).toBeVisible()
  await expect(scenario).toBeEnabled()
}
try {
  await page.goto('/login')
  await page.locator('input[name="email"]').fill('demo2@example.com')
  await page.locator('input[name="password"]').fill('Demo-password-123!')
  await button('Đăng nhập').click()
  await page.waitForURL(url => url.pathname !== '/login')
  console.log('BD03 browser login OK', browser.version())
  await book(1)
  await button('Thanh toán mô phỏng').dblclick()
  await checkPaid()
  await page.reload()
  await checkPaid()
  assert.equal(posts.length, 1)
  console.log('BD03 real create + SUCCESS double-click + reload PAID/CONFIRMED OK')
  await book(2)
  await scenario.selectOption('FAILURE')
  await button('Thanh toán mô phỏng').click()
  await expect(page.getByText(/gần nhất thất bại/)).toBeVisible()
  await page.reload()
  await expect(page.getByText(/gần nhất thất bại/)).toBeVisible()
  const failedId = (await page.getByText(/^Mã lần thanh toán/).textContent()).split(' ').at(-1)
  await scenario.selectOption('SUCCESS')
  await button('Thử lại mô phỏng').click()
  await checkPaid()
  assert.equal(posts[2].retryOf, failedId)
  await page.reload()
  await checkPaid()
  console.log('BD03 FAILURE + reload + explicit retryOf + SUCCESS + reload OK')
  await book(3)
  await scenario.selectOption('TIMEOUT')
  await button('Thanh toán mô phỏng').click()
  await expect(page.getByText(/Chưa rõ kết quả/)).toBeVisible()
  await button('Kiểm tra lại').click()
  await page.reload()
  await expect(page.getByText(/Chưa rõ kết quả/)).toBeVisible()
  await expect(page.getByText('PENDING', { exact: true })).toBeVisible()
  await expect(scenario).toHaveCount(0)
  assert.deepEqual(posts.map(p => p.outcome), ['SUCCESS', 'FAILURE', 'SUCCESS', 'TIMEOUT'])
  console.log('BD03 TIMEOUT + read + reload PENDING, no additional charge OK')
} catch (error) {
  console.error('Failed page', page.url(), await page.locator('body').innerText())
  await page.screenshot({ path: '../backend/target/bd03-failure.png', fullPage: true })
  throw error
} finally {
  await browser.close()
  await ui.close()
}
