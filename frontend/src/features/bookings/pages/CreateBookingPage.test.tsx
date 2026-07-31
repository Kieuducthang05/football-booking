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
import { createBooking, getFieldAvailability } from '../api/bookingApi'
import type { Booking } from '../types/booking'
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
  getFieldAvailability: vi.fn(),
}))

const mockedUseAuth = vi.mocked(useAuth)
const mockedUseStadium = vi.mocked(useStadium)
const mockedCreateBooking = vi.mocked(createBooking)
const mockedGetFieldAvailability = vi.mocked(getFieldAvailability)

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

const slot = {
  slotTemplateId: 501,
  bookingDate: '2099-08-01',
  startTime: '18:00:00',
  endTime: '19:00:00',
  durationMinutes: 60,
  priceAmount: 200_000,
  status: 'AVAILABLE' as const,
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
    <MemoryRouter initialEntries={['/booking?stadiumId=10&fieldId=21&date=2099-08-01']}>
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
    mockedGetFieldAvailability.mockResolvedValue([slot])
  })

  it('creates a booking with the backend DTO and shows the booking code', async () => {
    const user = userEvent.setup()
    mockedCreateBooking.mockResolvedValue(booking)
    renderBookingPage()

    const slotButton = await screen.findByRole('button', { name: /18:00.*19:00/ })
    await user.click(slotButton)
    expect(screen.getAllByText(/200\.000/)).toHaveLength(3)
    expect(screen.getByText('Giá trọn ca')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Xác nhận đặt sân' }))

    await waitFor(() => {
      expect(mockedGetFieldAvailability).toHaveBeenCalledWith(21, '2099-08-01')
      expect(mockedCreateBooking.mock.calls[0]?.[0]).toEqual({
        fieldId: 21,
        bookingDate: '2099-08-01',
        slotTemplateId: 501,
        contactName: 'Nguyễn Văn A',
        contactPhone: '+84901234567',
        notes: undefined,
      })
    })
    expect(await screen.findByText('BK-REAL-001')).toBeInTheDocument()
    expect(screen.getAllByText(/250\.000/)).toHaveLength(2)
  })

  it('shows every fixed slot status but only enables AVAILABLE slots', async () => {
    mockedGetFieldAvailability.mockResolvedValue([
      slot,
      {
        ...slot,
        slotTemplateId: 502,
        startTime: '19:00:00',
        endTime: '20:00:00',
        status: 'BOOKED',
      },
      {
        ...slot,
        slotTemplateId: 503,
        startTime: '20:00:00',
        endTime: '21:00:00',
        status: 'MAINTENANCE',
      },
    ])
    renderBookingPage()

    expect(await screen.findByRole('button', {
      name: /18:00.*Còn trống/,
    })).toBeEnabled()
    expect(screen.getByRole('button', {
      name: /19:00.*Đã đặt/,
    })).toBeDisabled()
    expect(screen.getByRole('button', {
      name: /20:00.*Bảo trì/,
    })).toBeDisabled()
  })

  it('handles HTTP 409, clears the stale slot and reloads availability', async () => {
    const user = userEvent.setup()
    mockedGetFieldAvailability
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
    await user.click(screen.getByRole('button', { name: 'Xác nhận đặt sân' }))

    expect(await screen.findByText(/Ca này vừa được người khác đặt/)).toBeInTheDocument()
    await waitFor(() => expect(mockedGetFieldAvailability).toHaveBeenCalledTimes(2))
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

  it('redirects unauthenticated users before form validation and preserves booking selection', async () => {
    const user = userEvent.setup()
    mockedUseAuth.mockReturnValue(authValue({
      user: null,
      accessToken: null,
      isAuthenticated: false,
    }))
    renderBookingPage()

    await user.click(await screen.findByRole('button', { name: /18:00.*19:00/ }))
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
