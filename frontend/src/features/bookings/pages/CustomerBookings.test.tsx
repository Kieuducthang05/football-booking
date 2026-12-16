import { QueryClient, QueryClientProvider, QueryObserver } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import {
  cancelMyBooking,
  getMyBooking,
  getMyBookings,
} from '../api/bookingApi'
import { availabilityQueryKeys, bookingQueryKeys } from '../hooks/useBooking'
import type { Booking, BookingStatus } from '../types/booking'
import { BookingDetailPage } from './BookingDetailPage'
import { MyBookingsPage } from './MyBookingsPage'

vi.mock('../api/bookingApi', () => ({
  cancelMyBooking: vi.fn(),
  createBooking: vi.fn(),
  getFieldAvailability: vi.fn(),
  getMyBooking: vi.fn(),
  getMyBookings: vi.fn(),
}))

const mockedCancelMyBooking = vi.mocked(cancelMyBooking)
const mockedGetMyBooking = vi.mocked(getMyBooking)
const mockedGetMyBookings = vi.mocked(getMyBookings)

function booking(id: number, status: BookingStatus = 'PENDING_PAYMENT'): Booking {
  return {
    id,
    bookingCode: `BK-${String(id).padStart(3, '0')}`,
    fieldId: 20 + id,
    bookingDate: '2099-08-01',
    startTime: '18:00:00',
    endTime: '19:00:00',
    unitPrice: 250_000,
    totalPrice: 250_000,
    pricingMode: 'HOURLY_LEGACY',
    slotTemplateId: null,
    durationMinutes: null,
    fixedSlotPrice: null,
    status,
    contactName: 'Nguyễn Văn A',
    contactPhone: '+84901234567',
    notes: null,
    createdAt: '2099-07-01T00:00:00Z',
    updatedAt: '2099-07-01T00:00:00Z',
  }
}

function createQueryClient() {
  return new QueryClient({
    defaultOptions: {
      queries: { retry: false, staleTime: 0 },
      mutations: { retry: false },
    },
  })
}

function renderList(initialEntry = '/bookings') {
  const queryClient = createQueryClient()
  render(
    <MemoryRouter initialEntries={[initialEntry]}>
      <QueryClientProvider client={queryClient}>
        <MyBookingsPage />
      </QueryClientProvider>
    </MemoryRouter>,
  )
  return queryClient
}

function renderDetail(queryClient = createQueryClient()) {
  render(
    <MemoryRouter initialEntries={['/bookings/1']}>
      <QueryClientProvider client={queryClient}>
        <Routes>
          <Route path="/bookings/:id" element={<BookingDetailPage />} />
        </Routes>
      </QueryClientProvider>
    </MemoryRouter>,
  )
  return queryClient
}

describe('customer bookings', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('filters the current user list by backend status and paginates locally', async () => {
    const user = userEvent.setup()
    mockedGetMyBookings.mockResolvedValue([
      ...Array.from({ length: 8 }, (_, index) => booking(index + 1)),
      booking(9, 'COMPLETED'),
    ])
    renderList()

    expect(await screen.findByText('BK-001', {}, { timeout: 3_000 })).toBeInTheDocument()
    expect(screen.queryByText('BK-009')).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Trang 2' })).toBeInTheDocument()

    await user.selectOptions(
      screen.getByRole('combobox', { name: 'Trạng thái' }),
      'COMPLETED',
    )

    expect(await screen.findByText('BK-009')).toBeInTheDocument()
    expect(screen.queryByText('BK-001')).not.toBeInTheDocument()
    expect(mockedGetMyBookings).toHaveBeenCalledTimes(1)
  })

  it('does not show cancel for a completed booking', async () => {
    mockedGetMyBooking.mockResolvedValue(booking(1, 'COMPLETED'))
    renderDetail()

    expect(await screen.findByText('Hoàn thành', {}, { timeout: 3_000 })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Hủy booking' })).not.toBeInTheDocument()
    expect(mockedCancelMyBooking).not.toHaveBeenCalled()
  })

  it('refreshes active calendars only after the server reports expiry and removes revoked actions', async () => {
    const current: Booking = {
      ...booking(1), pricingMode: 'FIXED_SLOT', source: 'ONLINE_BOOKING', allowedActions: ['CANCEL'],
    }
    mockedGetMyBooking.mockResolvedValueOnce(current).mockResolvedValue({
      ...current, status: 'EXPIRED', allowedActions: [],
    })
    const client = createQueryClient()
    client.setQueryData(['payment-capabilities'], { bookingCancellation: true })
    client.setQueryDefaults(['payment-capabilities'], { staleTime: Infinity })
    const calendars = [availabilityQueryKeys.detail(21, current.bookingDate), availabilityQueryKeys.stadium(1, current.bookingDate)]
    const requests = calendars.map(() => vi.fn().mockResolvedValue([]))
    const unsubscribe = calendars.map((queryKey, i) =>
      new QueryObserver(client, { queryKey, queryFn: requests[i] }).subscribe(() => {}))
    try {
      renderDetail(client)
      expect(await screen.findByRole('button', { name: 'Hủy booking' })).toBeVisible()
      requests.forEach(request => expect(request).toHaveBeenCalledTimes(1))
      await client.invalidateQueries({ queryKey: bookingQueryKeys.detail(1) })
      expect(await screen.findByText('Đã hết hạn')).toBeVisible()
      await waitFor(() => requests.forEach(request => expect(request).toHaveBeenCalledTimes(2)))
      expect(screen.queryByRole('button', { name: 'Hủy booking' })).toBeNull()
      expect(mockedCancelMyBooking).not.toHaveBeenCalled()
    } finally {
      unsubscribe.forEach(stop => stop())
    }
  })

  it('confirms cancellation and updates list/detail query data', async () => {
    const user = userEvent.setup()
    const pendingBooking = booking(1, 'CONFIRMED')
    const cancelledBooking = booking(1, 'CANCELLED')
    mockedGetMyBooking
      .mockResolvedValueOnce(pendingBooking)
      .mockResolvedValue(cancelledBooking)
    mockedCancelMyBooking.mockResolvedValue(cancelledBooking)
    const queryClient = createQueryClient()
    queryClient.setQueryData(bookingQueryKeys.mine(), [pendingBooking])
    renderDetail(queryClient)

    await user.click(await screen.findByRole(
      'button',
      { name: 'Hủy booking' },
      { timeout: 3_000 },
    ))
    const dialog = screen.getByRole('dialog', { name: 'Xác nhận hủy booking' })
    await user.click(within(dialog).getByRole('button', { name: 'Hủy booking' }))

    expect(await screen.findByText('Đã hủy booking')).toBeInTheDocument()
    expect(mockedCancelMyBooking.mock.calls[0]?.[0]).toBe(1)
    expect(queryClient.getQueryData<Booking[]>(bookingQueryKeys.mine())?.[0]?.status)
      .toBe('CANCELLED')
  })
})
