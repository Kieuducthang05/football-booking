// DemoRefundBrowserIT supplies an isolated Spring port, paid booking and reserved refund.
import assert from 'node:assert/strict'
import { chromium, expect } from '@playwright/test'
import { preview } from 'vite'

const [port, booking, refund] = process.argv.slice(2)
for (const arg of [port, booking, refund]) assert.match(arg, /^\d+$/)
const target = 'http://127.0.0.1:' + port
const ui = await preview({
  preview: { host: 'localhost', port: 5173, strictPort: true, proxy: { '/api': target } },
})
const browser = await chromium.launch()
const page = await browser.newPage({ baseURL: 'http://localhost:5173' })
const commands = []
page.on('request', r => {
  if (r.method() === 'POST' && /refunds|checkout/.test(r.url())) commands.push(r.url())
})
try {
  await page.goto('/login')
  await page.locator('input[name="email"]').fill('demo2@example.com')
  await page.locator('input[name="password"]').fill('Demo-password-123!')
  await page.getByRole('button', { name: 'Đăng nhập', exact: true }).click()
  await page.waitForURL(url => url.pathname !== '/login')
  await page.goto('/bookings/' + booking)
  await expect(page.getByText(/Đang chờ hoàn.*75\.000/)).toBeVisible()
  console.log('BD04 Chromium', browser.version(), 'customer login + pending OK')
  const login = await fetch(target + '/api/auth/login', {
    method: 'POST', headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ email: 'demo4@example.com', password: 'Demo-password-123!' }),
  })
  assert.equal(login.status, 200)
  const { accessToken } = await login.json()
  async function admin(path, data) {
    const r = await fetch(target + '/api/demo/' + path, {
      method: 'POST', headers: { Authorization: 'Bearer ' + accessToken, 'Content-Type': 'application/json' },
      body: JSON.stringify(data),
    })
    assert.equal(r.status, 200)
    return r.json()
  }
  const run = async () => assert.equal((await admin('jobs/refund/run')).processed, 1)
  await run()
  let retryOf
  for (const [outcome, message] of [
    ['FAILURE', /Hoàn thất bại.*75\.000/],
    ['TIMEOUT', /Chưa rõ kết quả hoàn.*75\.000/],
    ['ACK_SUCCESS', /Đã hoàn mô phỏng.*75\.000/],
  ]) {
    const receipt = await admin('refunds/' + refund + '/observations', { commandKey: 'browser_' + outcome, outcome, retryOf })
    retryOf = receipt.eventId
    await run()
    await page.getByRole('button', { name: 'Kiểm tra lại', exact: true }).click()
    await expect(page.getByText(message)).toBeVisible()
    await page.reload()
    await expect(page.getByText(message)).toBeVisible()
    if (outcome !== 'ACK_SUCCESS') await expect(page.getByText(/Đã hoàn mô phỏng/)).toHaveCount(0)
    console.log('BD04', outcome, 'refresh + reload OK')
  }
  assert.deepEqual(commands, [])
} catch (error) {
  await page.screenshot({ path: '../backend/target/bd04-failure.png', fullPage: true })
  throw error
} finally {
  await browser.close()
  await ui.close()
}
