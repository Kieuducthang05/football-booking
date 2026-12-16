import { expect, test } from '@playwright/test'

const customer = {
  id: 7,
  email: 'customer@example.com',
  fullName: 'Nguyễn Văn An',
  phone: '+84901234567',
  role: 'CUSTOMER',
  status: 'ACTIVE',
  createdAt: '2026-07-23T00:00:00Z',
}

const stadiumSummary = {
  id: 10,
  name: 'Sân bóng Trung Tâm',
  address: '123 Nguyễn Huệ',
  ward: 'Bến Nghé',
  district: 'Quận 1',
  city: 'TP. Hồ Chí Minh',
  fieldTypes: ['FIVE_A_SIDE'],
  minPrice: 200000,
}

const stadiumDetail = {
  ...stadiumSummary,
  owner: {
    id: 8,
    fullName: 'Chủ sân Trung Tâm',
    avatarUrl: null,
  },
  description: 'Cụm sân trung tâm',
  imageUrls: [],
  diagramImageUrl: null,
  operatingHours: [],
  fields: [{
    id: 21,
    name: 'Sân A',
    fieldType: 'FIVE_A_SIDE',
    surfaceType: 'Cỏ nhân tạo',
    description: null,
    minPrice: 200000,
    maxPrice: 200000,
  }],
  maxPrice: 200000,
  averageRating: null,
  reviewCount: 0,
}

const booking = {
  id: 99,
  bookingCode: 'BK-E2E-0001',
  fieldId: 21,
  bookingDate: '2099-08-01',
  startTime: '18:00:00',
  endTime: '19:00:00',
  unitPrice: 200000,
  totalPrice: 200000,
  pricingMode: 'FIXED_SLOT',
  slotTemplateId: 501,
  durationMinutes: 60,
  fixedSlotPrice: 200000,
  status: 'PENDING_PAYMENT',
  contactName: customer.fullName,
  contactPhone: customer.phone,
  notes: null,
  createdAt: '2099-07-01T00:00:00Z',
  updatedAt: '2099-07-01T00:00:00Z',
}

test('customer can register, log in, find a stadium, create a booking, and view it', async ({ page }) => {
  await page.route('**/*', async (route) => {
    const request = route.request()
    const url = new URL(request.url())
    if (!url.pathname.startsWith('/api/')) {
      await route.continue()
      return
    }

    if (url.pathname === '/api/auth/register' && request.method() === 'POST') {
      await route.fulfill({ status: 201, json: customer })
      return
    }
    if (url.pathname === '/api/auth/login' && request.method() === 'POST') {
      await route.fulfill({
        status: 200,
        json: { accessToken: 'customer-access-token', refreshToken: 'customer-refresh-token', user: customer },
      })
      return
    }
    if (url.pathname === '/api/auth/me' && request.method() === 'GET') {
      await route.fulfill({ status: 200, json: customer })
      return
    }
    if (url.pathname === '/api/stadiums' && request.method() === 'GET') {
      await route.fulfill({
        status: 200,
        json: { content: [stadiumSummary], page: 0, size: 12, totalElements: 1, totalPages: 1, first: true, last: true },
      })
      return
    }
    if (url.pathname === '/api/stadiums/10' && request.method() === 'GET') {
      await route.fulfill({ status: 200, json: stadiumDetail })
      return
    }
    if (url.pathname === '/api/stadiums/10/availability' && request.method() === 'GET') {
      await route.fulfill({
        status: 200,
        json: [{
          bookingDate: '2099-08-01',
          startTime: '18:00:00',
          endTime: '19:00:00',
          durationMinutes: 60,
          minPrice: 200000,
          maxPrice: 200000,
          availableFields: [{
            fieldId: 21,
            fieldName: 'Sân A',
            fieldType: 'FIVE_A_SIDE',
            slotTemplateId: 501,
            priceAmount: 200000,
          }],
        }],
      })
      return
    }
    if (url.pathname === '/api/bookings' && request.method() === 'POST') {
      expect(request.postDataJSON()).toEqual({
        fieldId: 21,
        bookingDate: '2099-08-01',
        slotTemplateId: 501,
        contactName: customer.fullName,
        contactPhone: customer.phone,
      })
      await route.fulfill({ status: 201, json: booking })
      return
    }
    if (url.pathname === '/api/bookings/me' && request.method() === 'GET') {
      await route.fulfill({ status: 200, json: [booking] })
      return
    }

    await route.fulfill({ status: 404, json: { message: `Unhandled test API: ${request.method()} ${url.pathname}` } })
  })

  await page.goto('/register')
  await page.getByLabel('Họ và tên').fill(customer.fullName)
  await page.getByLabel('Email').fill(customer.email)
  await page.getByLabel('Số điện thoại').fill(customer.phone)
  await page.locator('input[name="password"]').fill('StrongPass123')
  await page.locator('input[name="confirmPassword"]').fill('StrongPass123')
  await page.getByRole('button', { name: 'Tạo tài khoản' }).click()
  await expect(page).toHaveURL(/\/login$/)

  await page.getByLabel('Email').fill(customer.email)
  await page.locator('input[name="password"]').fill('StrongPass123')
  await page.getByRole('button', { name: 'Đăng nhập', exact: true }).click()
  await expect(page).toHaveURL(/\/fields$/)
  await page.getByRole('link', { name: 'Tài khoản', exact: true }).click()
  await expect(page).toHaveURL(/\/account$/)

  await page.getByRole('link', { name: 'Tìm sân' }).first().click()
  await expect(page).toHaveURL(/\/fields$/)
  await page.getByRole('link', { name: 'Sân bóng Trung Tâm' }).click()
  await expect(page).toHaveURL(/\/fields\/10$/)
  await expect(page.getByText('1 sân đang hoạt động')).toBeVisible()

  await page.getByRole('link', { name: 'Xem ca còn trống' }).click()
  await expect(page).toHaveURL(/\/booking\?/)
  await page.getByLabel('Ngày đặt sân').fill('2099-08-01')
  await expect(page.getByRole('button', { name: /18:00.*19:00/ })).toBeVisible()
  await page.getByRole('button', { name: /18:00.*19:00/ }).click()
  await page.getByRole('radio', { name: /Sân A/ }).click()
  await page.getByRole('button', { name: 'Xác nhận đặt sân' }).click()
  await expect(page).toHaveURL(/\/booking\/success$/)
  await expect(page.getByText('BK-E2E-0001')).toBeVisible()

  await page.getByRole('link', { name: 'Về tài khoản' }).click()
  await expect(page).toHaveURL(/\/account$/)
  await page.getByRole('link', { name: 'Lịch đặt của tôi' }).click()
  await expect(page).toHaveURL(/\/bookings$/)
  await expect(page.getByText('BK-E2E-0001')).toBeVisible()
})
