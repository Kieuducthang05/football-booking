import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../../../api/apiError'
import type { AuthContextValue } from '../../auth/authContext'
import type { UserResponse } from '../../auth/types'
import { useAuth } from '../../auth'
import { useStadium } from '../../stadiums/hooks/useStadiums'
import type { PublicStadiumDetail } from '../../stadiums/types/stadium'
import { createBooking, getStadiumAvailability } from '../api/bookingApi'
import type { Booking, StadiumAvailabilitySlot } from '../types/booking'
import { BookingSuccessPage } from './BookingSuccessPage'
import { CreateBookingPage } from './CreateBookingPage'

vi.mock('../../auth', () => ({
  useAuth: vi.fn(),
}))

vi.mock('../../stadiums/hooks/useStadiums', () => ({
  useStadium: vi.fn(),
}))

vi.mock('../api/bookingApi', () => ({
  createBooking: vi.fn(),
  getStadiumAvailability: vi.fn(),
}))

const mockedUseAuth = vi.mocked(useAuth)
const mockedUseStadium = vi.mocked(useStadium)
const mockedCreateBooking = vi.mocked(createBooking)
const mockedGetStadiumAvailability = vi.mocked(getStadiumAvailability)

const customer: UserResponse = {
  id: 7,
  email: 'customer@example.com',
  fullName: 'Nguyễn Văn A',
  phone: '+84901234567',
  role: 'CUSTOMER',
  status: 'ACTIVE',
  createdAt: '2026-07-23T00:00:00Z',
}

const stadium: PublicStadiumDetail = {
  id: 10,
  name: 'Sân bóng Trung Tâm',
  owner: {
    id: 8,
    fullName: 'Chủ sân Trung Tâm',
    avatarUrl: null,
  },
  imageUrls: [],
  operatingHours: [],
  fields: [
    {
      id: 21,
      name: 'Sân A',
      fieldType: 'FIVE_A_SIDE',
      minPrice: 200_000,
      maxPrice: 200_000,
    },
  ],
}

const slot: StadiumAvailabilitySlot = {
  bookingDate: '2099-08-01',
  startTime: '18:00:00',
  endTime: '19:00:00',
  durationMinutes: 60,
  minPrice: 200_000,
  maxPrice: 200_000,
  availableFields: [{
    fieldId: 21,
    fieldName: 'Sân A',
    fieldType: 'FIVE_A_SIDE',
    slotTemplateId: 501,
    priceAmount: 200_000,
  }],
}

const booking: Booking = {
  id: 99,
  bookingCode: 'BK-REAL-001',
  fieldId: 21,
  bookingDate: '2099-08-01',
  startTime: '18:00:00',
  endTime: '19:00:00',
  unitPrice: 250_000,
  totalPrice: 250_000,
  pricingMode: 'FIXED_SLOT',
  slotTemplateId: 501,
  durationMinutes: 60,
  fixedSlotPrice: 250_000,
  status: 'PENDING_PAYMENT',
  contactName: 'Nguyễn Văn A',
  contactPhone: '+84901234567',
  notes: null,
  createdAt: '2099-07-01T00:00:00Z',
  updatedAt: '2099-07-01T00:00:00Z',
}

function authValue(overrides: Partial<AuthContextValue> = {}): AuthContextValue {
  return {
    user: customer,
    accessToken: 'access-token',
    isAuthenticated: true,
    isLoading: false,
    login: vi.fn(),
    logout: vi.fn(),
    ...overrides,
  }
}

function LoginDestination() {
  const location = useLocation()
  const state = location.state as {
    from?: { pathname?: string; search?: string; hash?: string }
  } | null
  const from = state?.from

  return (
    <div data-testid="login-return-path">
      {`${from?.pathname ?? ''}${from?.search ?? ''}${from?.hash ?? ''}`}
    </div>
  )
}

function renderBookingPage() {
  const queryClient = new QueryClient({
    defaultOptions: {
      queries: {
        retry: false,
        staleTime: 0,
      },
    },
  })

  return render(
    <MemoryRouter initialEntries={['/booking?stadiumId=10&date=2099-08-01']}>
      <QueryClientProvider client={queryClient}>
        <Routes>
          <Route path="/booking" element={<CreateBookingPage />} />
          <Route path="/booking/success" element={<BookingSuccessPage />} />
          <Route path="/login" element={<LoginDestination />} />
        </Routes>
      </QueryClientProvider>
    </MemoryRouter>,
  )
}

describe('CreateBookingPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mockedUseAuth.mockReturnValue(authValue())
    mockedUseStadium.mockReturnValue({
      data: stadium,
      isPending: false,
      isError: false,
    } as ReturnType<typeof useStadium>)
    mockedGetStadiumAvailability.mockResolvedValue([slot])
  })

  it('creates a booking with the backend DTO and shows the booking code', async () => {
    const user = userEvent.setup()
    mockedCreateBooking.mockResolvedValue(booking)
    renderBookingPage()

    const slotButton = await screen.findByRole('button', { name: /18:00.*19:00/ })
    await user.click(slotButton)
    await user.click(screen.getByRole('radio', { name: /Sân A/ }))
    expect(screen.getByText('Giá trọn ca')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Xác nhận đặt sân' }))

    await waitFor(() => {
      expect(mockedGetStadiumAvailability).toHaveBeenCalledWith(10, '2099-08-01')
      expect(mockedCreateBooking.mock.calls[0]?.[0]).toEqual({
        request: {
          fieldId: 21,
          bookingDate: '2099-08-01',
          slotTemplateId: 501,
          contactName: 'Nguyễn Văn A',
          contactPhone: '+84901234567',
          notes: undefined,
        },
        idempotencyKey: expect.stringMatching(
          /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i,
        ),
      })
    })
    expect(await screen.findByText('BK-REAL-001')).toBeInTheDocument()
    expect(screen.getAllByText(/250\.000/)).toHaveLength(2)
  })

  it.each([
    ['SLOT_OCCUPANCY_CONFLICT', 'Sân này vừa được người khác đặt. Danh sách sân trống đã được tải lại, vui lòng chọn sân khác.'],
    ['SLOT_BLOCKED', 'Ca này đã bị khóa. Vui lòng chọn ca khác.'],
    ['SLOT_MAINTENANCE', 'Sân đang bảo trì trong ca này. Vui lòng chọn ca khác.'],
    ['INVALID_BOOKING_DATE', 'Ngày đặt đã qua. Vui lòng chọn ngày khác.'],
    ['CANCELLATION_POLICY_REQUIRED', 'Chủ sân chưa cấu hình chính sách hủy. Vui lòng liên hệ chủ sân trước khi đặt.'],
    ['CANCELLATION_POLICY_INVALID', 'Chính sách hủy của sân không hợp lệ. Vui lòng liên hệ chủ sân.'],
  ])('shows the specific booking error %s', async (code, message) => {
    const user = userEvent.setup()
    mockedCreateBooking.mockRejectedValue(new ApiError('Policy unavailable', { status: 409, code }))
    renderBookingPage()
    await user.click(await screen.findByRole('button', { name: /18:00.*19:00/ }))
    await user.click(screen.getByRole('radio', { name: /Sân A/ }))
    await user.click(screen.getByRole('button', { name: 'Xác nhận đặt sân' }))
    expect(await screen.findByText(message)).toBeInTheDocument()
    expect(mockedGetStadiumAvailability).toHaveBeenCalledTimes(2)
  })

  it('shows stadium shifts and disables a shift when no child field is available', async () => {
    mockedGetStadiumAvailability.mockResolvedValue([
      slot,
      {
        ...slot,
        startTime: '19:00:00',
        endTime: '20:00:00',
        minPrice: null,
        maxPrice: null,
        availableFields: [],
      },
      {
        ...slot,
        startTime: '20:00:00',
        endTime: '21:00:00',
        availableFields: [
          ...slot.availableFields,
          {
            fieldId: 22,
            fieldName: 'Sân B',
            fieldType: 'SEVEN_A_SIDE',
            slotTemplateId: 601,
            priceAmount: 250_000,
          },
        ],
        maxPrice: 250_000,
      },
    ])
    renderBookingPage()

    expect(await screen.findByRole('button', {
      name: /18:00.*1 sân còn trống/,
    })).toBeEnabled()
    expect(screen.getByRole('button', {
      name: /19:00.*0 sân còn trống/,
    })).toBeDisabled()
    expect(screen.getByRole('button', {
      name: /20:00.*2 sân còn trống/,
    })).toBeEnabled()
  })

  it('handles HTTP 409, clears the stale slot and reloads availability', async () => {
    const user = userEvent.setup()
    mockedGetStadiumAvailability
      .mockResolvedValueOnce([slot])
      .mockResolvedValueOnce([])
    mockedCreateBooking.mockRejectedValue(new ApiError(
      'The requested booking time is no longer available',
      {
        status: 409,
        code: 'SLOT_ALREADY_BOOKED',
      },
    ))
    renderBookingPage()

    await user.click(await screen.findByRole('button', { name: /18:00.*19:00/ }))
    await user.click(screen.getByRole('radio', { name: /Sân A/ }))
    await user.click(screen.getByRole('button', { name: 'Xác nhận đặt sân' }))

    expect(await screen.findByText(/Sân này vừa được người khác đặt/)).toBeInTheDocument()
    await waitFor(() => expect(mockedGetStadiumAvailability).toHaveBeenCalledTimes(2))
    expect(screen.queryByRole('button', { name: /18:00.*19:00/ })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Xác nhận đặt sân' })).toBeDisabled()
  })

  it('allows only one in-flight create request when the form is submitted repeatedly', async () => {
    let resolveBooking: (value: Booking) => void = () => undefined
    const pendingBooking = new Promise<Booking>((resolve) => {
      resolveBooking = resolve
    })
    mockedCreateBooking.mockReturnValue(pendingBooking)
    renderBookingPage()

    fireEvent.click(await screen.findByRole('button', { name: /18:00.*19:00/ }))
    fireEvent.click(screen.getByRole('radio', { name: /Sân A/ }))
    const submitButton = screen.getByRole('button', { name: 'Xác nhận đặt sân' })
    const form = submitButton.closest('form')
    expect(form).not.toBeNull()

    fireEvent.submit(form!)
    fireEvent.submit(form!)

    await waitFor(() => expect(mockedCreateBooking).toHaveBeenCalledTimes(1))
    expect(screen.getByRole('button', { name: 'Đang tạo booking...' })).toBeDisabled()

    resolveBooking(booking)
    expect(await screen.findByText('BK-REAL-001')).toBeInTheDocument()
  })

  it('reuses the idempotency key when retrying after an unknown network outcome', async () => {
    const user = userEvent.setup()
    mockedCreateBooking
      .mockRejectedValueOnce(new ApiError('Network unavailable', { code: 'NETWORK_ERROR' }))
      .mockResolvedValueOnce(booking)
    renderBookingPage()

    await user.click(await screen.findByRole('button', { name: /18:00.*19:00/ }))
    await user.click(screen.getByRole('radio', { name: /Sân A/ }))
    await user.click(screen.getByRole('button', { name: 'Xác nhận đặt sân' }))
    await screen.findByText('Network unavailable')
    await user.click(screen.getByRole('button', { name: 'Xác nhận đặt sân' }))

    await waitFor(() => expect(mockedCreateBooking).toHaveBeenCalledTimes(2))
    expect(mockedCreateBooking.mock.calls[1]?.[0].idempotencyKey)
      .toBe(mockedCreateBooking.mock.calls[0]?.[0].idempotencyKey)
    expect(await screen.findByText('BK-REAL-001')).toBeInTheDocument()
  })

  it('redirects unauthenticated users before form validation and preserves booking selection', async () => {
    const user = userEvent.setup()
    mockedUseAuth.mockReturnValue(authValue({
      user: null,
      accessToken: null,
      isAuthenticated: false,
    }))
    renderBookingPage()

    await user.click(await screen.findByRole('button', { name: /18:00.*19:00/ }))
    await user.click(screen.getByRole('radio', { name: /Sân A/ }))
    await user.click(screen.getByRole('button', { name: 'Đăng nhập để đặt sân' }))

    const returnPath = await screen.findByTestId('login-return-path')
    expect(returnPath).toHaveTextContent('/booking?')
    expect(returnPath).toHaveTextContent('stadiumId=10')
    expect(returnPath).toHaveTextContent('fieldId=21')
    expect(returnPath).toHaveTextContent('date=2099-08-01')
    expect(returnPath).toHaveTextContent('slotId=501')
    expect(returnPath).not.toHaveTextContent('startTime=')
    expect(mockedCreateBooking).not.toHaveBeenCalled()
  })
})
