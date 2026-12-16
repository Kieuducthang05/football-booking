import { expect, test } from '@playwright/test'

const owner = {
  id: 7,
  email: 'owner@example.com',
  fullName: 'Chủ sân E2E',
  phone: '+84901234567',
  role: 'OWNER',
  status: 'ACTIVE',
  createdAt: '2026-07-23T00:00:00Z',
}

const stadium = {
  id: 21,
  ownerId: owner.id,
  name: 'Cụm sân Trung Tâm',
  description: null,
  address: '123 Nguyễn Huệ',
  ward: 'Bến Nghé',
  district: 'Quận 1',
  city: 'TP. Hồ Chí Minh',
  phone: '+84901234567',
  status: 'ACTIVE',
  createdAt: '2026-07-24T00:00:00Z',
  updatedAt: '2026-07-24T00:00:00Z',
}

const field = {
  id: 31,
  stadiumId: stadium.id,
  name: 'Sân 5A',
  fieldType: 'FIVE_A_SIDE',
  surfaceType: 'Cỏ nhân tạo',
  description: null,
  status: 'ACTIVE',
  createdAt: '2026-07-24T00:00:00Z',
  updatedAt: '2026-07-24T00:00:00Z',
}

const pendingBooking = {
  id: 101,
  bookingCode: 'BK-E2E-OWNER-0001',
  fieldId: field.id,
  bookingDate: '2099-08-02',
  startTime: '18:00:00',
  endTime: '20:00:00',
  unitPrice: 200000,
  totalPrice: 400000,
  pricingMode: 'HOURLY_LEGACY',
  slotTemplateId: null,
  durationMinutes: null,
  fixedSlotPrice: null,
  status: 'PENDING_CONFIRMATION',
  contactName: 'Nguyễn Văn An',
  contactPhone: '+84901234567',
  notes: 'Chuẩn bị bóng',
  createdAt: '2026-07-24T08:00:00Z',
  updatedAt: '2026-07-24T08:00:00Z',
}

test('owner can log in, view a booking, and confirm it', async ({ page }) => {
  let currentBooking = pendingBooking
  const offline = {
    ...pendingBooking,
    id: 102,
    bookingCode: 'BK-OFFLINE',
    status: 'CONFIRMED',
    pricingMode: 'FIXED_SLOT',
    slotTemplateId: 501,
    durationMinutes: 120,
    fixedSlotPrice: 400000,
    source: 'OFFLINE_BOOKING',
    allowedActions: ['COMPLETE'],
    ownerActions: { complete: true, markPaid: false, cancel: false, paymentStatus: 'PAID' },
  }

  await page.route('**/*', async (route) => {
    const request = route.request()
    const url = new URL(request.url())
    if (!url.pathname.startsWith('/api/')) {
      await route.continue()
      return
    }

    if (url.pathname === '/api/auth/login' && request.method() === 'POST') {
      await route.fulfill({
        status: 200,
        json: { accessToken: 'owner-access-token', refreshToken: 'owner-refresh-token', user: owner },
      })
      return
    }
    if (url.pathname === '/api/auth/me' && request.method() === 'GET') {
      await route.fulfill({ status: 200, json: owner })
      return
    }
    if (url.pathname === '/api/owner/bookings/102' && request.method() === 'GET') {
      await route.fulfill({ status: 200, json: offline })
      return
    }
    if (url.pathname === '/api/owner/stadiums' && request.method() === 'GET') {
      await route.fulfill({ status: 200, json: [stadium] })
      return
    }
    if (url.pathname === `/api/owner/stadiums/${stadium.id}/fields` && request.method() === 'GET') {
      await route.fulfill({ status: 200, json: [field] })
      return
    }
    if (url.pathname === '/api/owner/bookings' && request.method() === 'GET') {
      await route.fulfill({
        status: 200,
        json: { content: [currentBooking], page: 0, size: 10, totalElements: 1, totalPages: 1, first: true, last: true },
      })
      return
    }
    if (url.pathname === `/api/owner/bookings/${currentBooking.id}` && request.method() === 'GET') {
      await route.fulfill({ status: 200, json: currentBooking })
      return
    }
    if (url.pathname === `/api/owner/bookings/${currentBooking.id}/confirm` && request.method() === 'PATCH') {
      currentBooking = { ...currentBooking, status: 'CONFIRMED' }
      await route.fulfill({ status: 200, json: currentBooking })
      return
    }

    await route.fulfill({ status: 404, json: { message: `Unhandled test API: ${request.method()} ${url.pathname}` } })
  })

  await page.goto('/login')
  await page.getByLabel('Email').fill(owner.email)
  await page.getByLabel('Mật khẩu').fill('StrongPass123')
  await page.getByRole('button', { name: 'Đăng nhập', exact: true }).click()
  await expect(page).toHaveURL(/\/owner$/)

  await page.goto('/owner/bookings')
  await expect(page.getByText('BK-E2E-OWNER-0001')).toBeVisible()
  await page.getByRole('link', { name: 'Chi tiết' }).click()
  await expect(page).toHaveURL(/\/owner\/bookings\/101$/)
  await page.getByRole('button', { name: 'Xác nhận booking' }).click()
  await page.getByRole('dialog', { name: 'Xác nhận booking' })
    .getByRole('button', { name: 'Xác nhận booking' })
    .click()

  await expect(page.getByText('Đã xác nhận booking')).toBeVisible()
  await expect(page.getByText('Đã xác nhận', { exact: true })).toBeVisible()
  await expect(page.getByRole('button', { name: 'Đánh dấu hoàn thành' })).toHaveCount(0)
  await page.goto('/owner/bookings/102')
  await expect(page.getByRole('heading', { name: 'BK-OFFLINE' })).toBeVisible()
  await expect(page.getByRole('button', { name: 'Đánh dấu hoàn thành' })).toBeVisible()
})
