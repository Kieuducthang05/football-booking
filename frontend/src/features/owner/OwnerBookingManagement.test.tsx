import {
  QueryClient,
  QueryClientProvider,
} from '@tanstack/react-query'
import {
  act,
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import {
  MemoryRouter,
  Route,
  Routes,
} from 'react-router-dom'
import {
  beforeEach,
  describe,
  expect,
  it,
  vi,
} from 'vitest'

import { ApiError } from '../../api/apiError'
import { getFieldAvailability } from '../bookings/api/bookingApi'
import type { Booking } from '../bookings/types/booking'
import {
  markCashPaid,
  completeOwnerBooking,
  confirmOwnerBooking,
  createOwnerOfflineBooking,
  getOwnerBooking,
  getOwnerBookingCatalog,
  getOwnerBookings,
  rejectOwnerBooking,
} from './api/ownerBookingApi'
import { getOwnerBookingStatusActions } from './components/ownerBookingActions'
import {
  ownerBookingQueryKeys,
} from './hooks/useOwnerBookings'
import { OwnerBookingDetailPage } from './pages/OwnerBookingDetailPage'
import { OwnerBookingListPage } from './pages/OwnerBookingListPage'
import type {
  OwnerBooking,
  OwnerBookingCatalog,
  OwnerBookingFilters,
} from './types/ownerBooking'

vi.mock('./api/ownerBookingApi', () => ({
  markCashPaid: vi.fn(),
  completeOwnerBooking: vi.fn(),
  confirmOwnerBooking: vi.fn(),
  createOwnerOfflineBooking: vi.fn(),
  getOwnerBooking: vi.fn(),
  getOwnerBookingCatalog: vi.fn(),
  getOwnerBookings: vi.fn(),
  rejectOwnerBooking: vi.fn(),
}))

vi.mock('../bookings/api/bookingApi', () => ({
  getFieldAvailability: vi.fn(),
}))

const pendingBooking: Booking = {
  id: 101,
  bookingCode: 'BK-2026-0101',
  fieldId: 31,
  bookingDate: '2026-08-02',
  startTime: '18:00:00',
  endTime: '20:00:00',
  unitPrice: 200_000,
  totalPrice: 400_000,
  pricingMode: 'HOURLY_LEGACY',
  slotTemplateId: null,
  durationMinutes: null,
  fixedSlotPrice: null,
  status: 'PENDING_CONFIRMATION',
  contactName: 'Nguyễn Văn An',
  contactPhone: '0901234567',
  notes: 'Chuẩn bị bóng',
  createdAt: '2026-07-24T08:00:00Z',
  updatedAt: '2026-07-24T08:00:00Z',
}

const catalog: OwnerBookingCatalog = {
  stadiums: [
    {
      id: 21,
      ownerId: 7,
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
    },
  ],
  fields: [
    {
      id: 31,
      stadiumId: 21,
      name: 'Sân 5A',
      fieldType: 'FIVE_A_SIDE',
      surfaceType: 'Cỏ nhân tạo',
      description: null,
      status: 'ACTIVE',
      createdAt: '2026-07-24T00:00:00Z',
      updatedAt: '2026-07-24T00:00:00Z',
    },
  ],
}

function pageResponse(filters: OwnerBookingFilters) {
  return {
    content: [pendingBooking],
    page: filters.page,
    size: filters.size,
    totalElements: filters.page === 1 ? 11 : 1,
    totalPages: filters.page === 1 ? 2 : 1,
    first: filters.page === 0,
    last: true,
  }
}

function deferred<T>() {
  let resolve!: (value: T) => void
  let reject!: (reason?: unknown) => void
  const promise = new Promise<T>((resolvePromise, rejectPromise) => {
    resolve = resolvePromise
    reject = rejectPromise
  })
  return { promise, resolve, reject }
}

function renderOwnerRoute(
  path: string,
  routePath: string,
  element: React.ReactNode,
  queryClient = new QueryClient({
    defaultOptions: {
      queries: { retry: false },
      mutations: { retry: false },
    },
  }),
) {
  render(
    <QueryClientProvider client={queryClient}>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path={routePath} element={element} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )

  return queryClient
}

describe('owner booking status rules', () => {
  it('derives every available action from the backend booking status', () => {
    expect(getOwnerBookingStatusActions('PENDING_CONFIRMATION')).toEqual([
      'confirm',
      'reject',
    ])
    expect(getOwnerBookingStatusActions('CONFIRMED')).toEqual([])
    expect(getOwnerBookingStatusActions('PENDING_PAYMENT')).toEqual([])
    expect(getOwnerBookingStatusActions('COMPLETED')).toEqual([])
    expect(getOwnerBookingStatusActions('CANCELLED')).toEqual([])
    expect(getOwnerBookingStatusActions('REJECTED')).toEqual([])
    expect(getOwnerBookingStatusActions('EXPIRED')).toEqual([])
  })
})

describe('owner booking list', () => {
  beforeEach(() => {
    vi.mocked(createOwnerOfflineBooking).mockReset()
    vi.mocked(getFieldAvailability).mockReset()
    vi.mocked(getOwnerBookingCatalog).mockReset().mockResolvedValue(catalog)
    vi.mocked(getOwnerBookings).mockReset().mockImplementation(
      async (filters) => pageResponse(filters),
    )
  })

  it('creates an offline cash booking from an authoritative available slot', async () => {
    const user = userEvent.setup()
    vi.mocked(getFieldAvailability).mockResolvedValue([{
      slotTemplateId: 81,
      bookingDate: '2099-08-02',
      startTime: '18:00:00',
      endTime: '20:00:00',
      durationMinutes: 120,
      priceAmount: 400_000,
      status: 'AVAILABLE',
    }])
    vi.mocked(createOwnerOfflineBooking).mockResolvedValue({
      ...pendingBooking,
      id: 202,
      bookingCode: 'BK-OFFLINE-202',
      customerId: 41,
      bookingDate: '2099-08-02',
      pricingMode: 'FIXED_SLOT',
      slotTemplateId: 81,
      durationMinutes: 120,
      fixedSlotPrice: 400_000,
      status: 'CONFIRMED',
      source: 'OFFLINE_BOOKING',
    })

    renderOwnerRoute(
      '/owner/bookings',
      '/owner/bookings',
      <OwnerBookingListPage />,
    )

    await user.click(await screen.findByRole('button', { name: 'Tạo booking offline' }))
    fireEvent.change(screen.getByLabelText('Mã khách hàng *'), {
      target: { value: '41' },
    })
    await user.selectOptions(screen.getByLabelText('Sân *'), '31')
    fireEvent.change(screen.getByLabelText('Ngày sử dụng *'), {
      target: { value: '2099-08-02' },
    })
    fireEvent.change(screen.getByLabelText('Tên liên hệ *'), {
      target: { value: 'Nguyễn Văn An' },
    })
    fireEvent.change(screen.getByLabelText('Số điện thoại liên hệ *'), {
      target: { value: '+84901234567' },
    })
    fireEvent.change(screen.getByLabelText('Ghi chú'), {
      target: { value: 'Thu tiền tại sân' },
    })

    await waitFor(() => {
      expect(getFieldAvailability).toHaveBeenCalledWith(31, '2099-08-02')
    })
    await user.click(await screen.findByRole('button', {
      name: /18:00.*20:00.*400\.000/,
    }))
    await user.click(screen.getByRole('button', {
      name: 'Tạo booking chưa thanh toán',
    }))

    await waitFor(() => {
      expect(createOwnerOfflineBooking).toHaveBeenCalledWith({
        customerId: 41,
        fieldId: 31,
        bookingDate: '2099-08-02',
        slotTemplateId: 81,
        contactName: 'Nguyễn Văn An',
        contactPhone: '+84901234567',
        notes: 'Thu tiền tại sân',
      })
    })
    expect(await screen.findByText(/BK-OFFLINE-202/)).toBeInTheDocument()
  })

  it('clears and reloads a slot when another writer wins the race', async () => {
    const user = userEvent.setup()
    const slot = {
      slotTemplateId: 81,
      bookingDate: '2099-08-02',
      startTime: '18:00:00',
      endTime: '20:00:00',
      durationMinutes: 120,
      priceAmount: 400_000,
      status: 'AVAILABLE' as const,
    }
    vi.mocked(getFieldAvailability)
      .mockResolvedValueOnce([slot])
      .mockResolvedValue([])
    vi.mocked(createOwnerOfflineBooking).mockRejectedValue(new ApiError(
      'Slot is no longer available',
      { status: 409, code: 'OCCUPANCY_CONFLICT' },
    ))

    renderOwnerRoute(
      '/owner/bookings',
      '/owner/bookings',
      <OwnerBookingListPage />,
    )

    await user.click(await screen.findByRole('button', { name: 'Tạo booking offline' }))
    fireEvent.change(screen.getByLabelText('Mã khách hàng *'), {
      target: { value: '41' },
    })
    await user.selectOptions(screen.getByLabelText('Sân *'), '31')
    fireEvent.change(screen.getByLabelText('Ngày sử dụng *'), {
      target: { value: '2099-08-02' },
    })
    fireEvent.change(screen.getByLabelText('Tên liên hệ *'), {
      target: { value: 'Nguyễn Văn An' },
    })
    fireEvent.change(screen.getByLabelText('Số điện thoại liên hệ *'), {
      target: { value: '+84901234567' },
    })
    await user.click(await screen.findByRole('button', {
      name: /18:00.*20:00.*400\.000/,
    }))
    await user.click(screen.getByRole('button', {
      name: 'Tạo booking chưa thanh toán',
    }))

    expect(await screen.findByText(
      'Ca vừa được giữ bởi booking khác. Lịch trống đã được làm mới.',
    )).toBeInTheDocument()
    await waitFor(() => expect(getFieldAvailability).toHaveBeenCalledTimes(2))
    expect(screen.getByRole('button', {
      name: 'Tạo booking chưa thanh toán',
    })).toBeDisabled()
  })

  it('sends backend filters and zero-based pagination from the URL', async () => {
    const user = userEvent.setup()
    renderOwnerRoute(
      '/owner/bookings?stadiumId=21&fieldId=31&date=2026-08-02&status=PENDING_CONFIRMATION&page=2',
      '/owner/bookings',
      <OwnerBookingListPage />,
    )

    await waitFor(() => {
      expect(getOwnerBookings).toHaveBeenCalledWith({
        stadiumId: 21,
        fieldId: 31,
        date: '2026-08-02',
        status: 'PENDING_CONFIRMATION',
        page: 1,
        size: 10,
      })
    })
    expect(await screen.findByText('BK-2026-0101')).toBeInTheDocument()
    expect(screen.getAllByText('Cụm sân Trung Tâm')).toHaveLength(2)
    expect(screen.getAllByText('Sân 5A')).toHaveLength(2)

    await user.selectOptions(screen.getByLabelText('Trạng thái'), 'CONFIRMED')

    await waitFor(() => {
      expect(getOwnerBookings).toHaveBeenLastCalledWith({
        stadiumId: 21,
        fieldId: 31,
        date: '2026-08-02',
        status: 'CONFIRMED',
        page: 0,
        size: 10,
      })
    })
  })
})

describe('owner booking detail actions', () => {
  beforeEach(() => {
    vi.mocked(getOwnerBookingCatalog).mockReset().mockResolvedValue(catalog)
    vi.mocked(getOwnerBooking).mockReset().mockResolvedValue(pendingBooking)
    vi.mocked(confirmOwnerBooking).mockReset()
    vi.mocked(rejectOwnerBooking).mockReset()
    vi.mocked(completeOwnerBooking).mockReset()
  })

  it('submits confirm once and invalidates list, detail, and dashboard caches', async () => {
    let currentBooking = pendingBooking
    const pendingRequest = deferred<Booking>()
    const filters: OwnerBookingFilters = { page: 0, size: 10 }
    const queryClient = new QueryClient({
      defaultOptions: {
        queries: { retry: false },
        mutations: { retry: false },
      },
    })
    queryClient.setQueryData(
      ownerBookingQueryKeys.list(filters),
      pageResponse(filters),
    )
    queryClient.setQueryData(['owner-dashboard', 7, '2026-07-24'], {
      pendingConfirmationCount: 1,
    })
    vi.mocked(getOwnerBooking).mockImplementation(async () => currentBooking)
    vi.mocked(confirmOwnerBooking).mockImplementation(() => pendingRequest.promise)

    renderOwnerRoute(
      '/owner/bookings/101',
      '/owner/bookings/:id',
      <OwnerBookingDetailPage />,
      queryClient,
    )

    await screen.findByRole('heading', { name: 'BK-2026-0101' })
    expect(screen.getByRole('button', { name: 'Xác nhận booking' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Từ chối booking' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Đánh dấu hoàn thành' })).not.toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: 'Xác nhận booking' }))
    const dialog = screen.getByRole('dialog', { name: 'Xác nhận booking' })
    const submitButton = within(dialog).getByRole('button', {
      name: 'Xác nhận booking',
    })
    await act(async () => {
      fireEvent.click(submitButton)
      fireEvent.click(submitButton)
      await Promise.resolve()
    })

    await waitFor(() => {
      expect(confirmOwnerBooking).toHaveBeenCalledTimes(1)
    })
    currentBooking = { ...pendingBooking, status: 'CONFIRMED' }
    await act(async () => {
      pendingRequest.resolve(currentBooking)
    })

    expect(await screen.findByText('Đã xác nhận booking')).toBeInTheDocument()
    await waitFor(() => {
      expect(
        queryClient.getQueryState(ownerBookingQueryKeys.list(filters))?.isInvalidated,
      ).toBe(true)
      expect(
        queryClient.getQueryState(['owner-dashboard', 7, '2026-07-24'])?.isInvalidated,
      ).toBe(true)
      expect(getOwnerBooking).toHaveBeenCalledTimes(2)
    })
    expect(screen.queryByRole('button', { name: 'Đánh dấu hoàn thành' })).not.toBeInTheDocument()
  })

  it('requires a reason and submits reject only once', async () => {
    const user = userEvent.setup()
    let currentBooking = pendingBooking
    const pendingRequest = deferred<Booking>()
    vi.mocked(getOwnerBooking).mockImplementation(async () => currentBooking)
    vi.mocked(rejectOwnerBooking).mockImplementation(() => pendingRequest.promise)

    renderOwnerRoute(
      '/owner/bookings/101',
      '/owner/bookings/:id',
      <OwnerBookingDetailPage />,
    )

    await screen.findByRole('heading', { name: 'BK-2026-0101' })
    fireEvent.click(screen.getByRole('button', { name: 'Từ chối booking' }))
    const dialog = screen.getByRole('dialog', { name: 'Từ chối booking' })
    const submitButton = within(dialog).getByRole('button', {
      name: 'Từ chối booking',
    })
    fireEvent.click(submitButton)

    expect(await within(dialog).findByText(
      'Vui lòng nhập lý do từ chối.',
    )).toBeInTheDocument()
    expect(rejectOwnerBooking).not.toHaveBeenCalled()

    await user.type(
      within(dialog).getByLabelText('Lý do từ chối *'),
      'Khung giờ đang bảo trì',
    )
    await act(async () => {
      fireEvent.click(submitButton)
      fireEvent.click(submitButton)
      await Promise.resolve()
    })

    await waitFor(() => {
      expect(rejectOwnerBooking).toHaveBeenCalledTimes(1)
    })
    expect(rejectOwnerBooking).toHaveBeenCalledWith(
      pendingBooking.id,
      'Khung giờ đang bảo trì',
    )
    currentBooking = { ...pendingBooking, status: 'REJECTED' }
    await act(async () => {
      pendingRequest.resolve(currentBooking)
    })

    expect(await screen.findByText('Đã từ chối booking')).toBeInTheDocument()
    expect(await screen.findByText(
      'Trạng thái Bị từ chối không có thao tác xử lý.',
    )).toBeInTheDocument()
  })

  it('shows a status conflict and refreshes the backend status', async () => {
    let currentBooking = pendingBooking
    vi.mocked(getOwnerBooking).mockImplementation(async () => currentBooking)
    vi.mocked(confirmOwnerBooking).mockImplementation(async () => {
      currentBooking = { ...pendingBooking, status: 'CANCELLED' }
      throw new ApiError('Transition is not allowed', {
        status: 409,
        code: 'BOOKING_STATUS_TRANSITION_NOT_ALLOWED',
      })
    })

    renderOwnerRoute(
      '/owner/bookings/101',
      '/owner/bookings/:id',
      <OwnerBookingDetailPage />,
    )

    await screen.findByRole('heading', { name: 'BK-2026-0101' })
    fireEvent.click(screen.getByRole('button', { name: 'Xác nhận booking' }))
    fireEvent.click(within(
      screen.getByRole('dialog', { name: 'Xác nhận booking' }),
    ).getByRole('button', { name: 'Xác nhận booking' }))

    expect(await screen.findByText(
      'Booking đã đổi trạng thái ở nơi khác. Danh sách, chi tiết và dashboard đã được làm mới.',
    )).toBeInTheDocument()
    expect(await screen.findByText(
      'Trạng thái Đã hủy không có thao tác xử lý.',
    )).toBeInTheDocument()
  })

  it('never offers legacy confirmation on a fixed slot and keeps server financial evidence visible', async () => {
    vi.mocked(getOwnerBooking).mockResolvedValue({
      ...pendingBooking, pricingMode: 'FIXED_SLOT', source: 'ONLINE_BOOKING', allowedActions: [],
      paymentSummary: { method: 'MOCK', status: 'PAID', amount: 400000,
        refunds: [{ id: 2, status: 'REFUND_PENDING', amount: 200000 }] },
    })
    renderOwnerRoute('/owner/bookings/101', '/owner/bookings/:id', <OwnerBookingDetailPage />)
    expect(await screen.findByText(/không phát sinh giao dịch thật/)).toBeVisible()
    expect(screen.getByText(/Đang chờ hoàn mô phỏng.*200.000/)).toBeVisible()
    expect(screen.queryByRole('button', { name: /Xác nhận booking|Từ chối booking|Hủy booking/ })).toBeNull()
  })

  it('denies fixed-slot cash and cancellation when the server action set is empty', async () => {
    vi.mocked(getOwnerBooking).mockResolvedValue({
      ...pendingBooking, pricingMode: 'FIXED_SLOT', source: 'OFFLINE_BOOKING', status: 'CONFIRMED',
      allowedActions: [], ownerActions: { paymentStatus: 'UNPAID', cancel: true, complete: false, markPaid: true },
    })
    renderOwnerRoute('/owner/bookings/101', '/owner/bookings/:id', <OwnerBookingDetailPage />)
    expect(await screen.findByText('Chưa thu tiền')).toBeVisible()
    expect(screen.queryByRole('button', { name: /Ghi nhận thu tiền|Hủy booking|Đánh dấu hoàn thành/ })).toBeNull()
  })

  it('requires receipt details and submits only once when the server allows cash', async () => {
    const booking: OwnerBooking = {
      ...pendingBooking, source: 'OFFLINE_BOOKING', status: 'CONFIRMED',
      ownerActions: { paymentStatus: 'UNPAID', cancel: false, complete: false, markPaid: true },
    }
    vi.mocked(getOwnerBooking).mockResolvedValue(booking)
    vi.mocked(markCashPaid).mockResolvedValue(undefined)
    renderOwnerRoute('/owner/bookings/101', '/owner/bookings/:id', <OwnerBookingDetailPage />)
    fireEvent.click(await screen.findByRole('button', { name: 'Ghi nhận thu tiền' }))
    const submit = screen.getByRole('button', { name: 'Xác nhận đã thu' })
    expect(submit).toBeDisabled()
    fireEvent.change(screen.getByLabelText('Mã biên nhận'), { target: { value: 'A01' } })
    fireEvent.change(screen.getByLabelText('Lý do thu'), { target: { value: 'Thu tại sân' } })
    fireEvent.click(submit)
    fireEvent.click(submit)
    await waitFor(() => expect(markCashPaid).toHaveBeenCalledTimes(1))
    expect(markCashPaid).toHaveBeenCalledWith(101, {
      reason: 'Thu tại sân', reference: 'A01', commandKey: expect.any(String),
    })
    expect(screen.queryByText('Đánh dấu hoàn thành')).not.toBeInTheDocument()
  })

  it('hides offline commands for online bookings even with inconsistent flags', async () => {
    vi.mocked(getOwnerBooking).mockResolvedValue({
      ...pendingBooking, status: 'CONFIRMED', source: 'ONLINE_BOOKING',
      ownerActions: { paymentStatus: 'UNPAID', cancel: false, complete: true, markPaid: true },
    })
    renderOwnerRoute('/owner/bookings/101', '/owner/bookings/:id', <OwnerBookingDetailPage />)
    await screen.findByRole('heading', { name: 'BK-2026-0101' })
    expect(screen.queryByText('Ghi nhận thu tiền')).not.toBeInTheDocument()
    expect(screen.queryByText('Đánh dấu hoàn thành')).not.toBeInTheDocument()
  })

  it('offers complete only with the server offline completion action', async () => {
    const confirmedBooking: OwnerBooking = {
      source: 'OFFLINE_BOOKING',
      ownerActions: { paymentStatus: 'UNPAID', cancel: false, complete: true, markPaid: false },
      ...pendingBooking,
      status: 'CONFIRMED',
    }
    const completedBooking: Booking = {
      ...pendingBooking,
      status: 'COMPLETED',
    }
    vi.mocked(getOwnerBooking)
      .mockReset()
      .mockResolvedValueOnce(confirmedBooking)
      .mockResolvedValue(completedBooking)
    vi.mocked(completeOwnerBooking).mockResolvedValue(completedBooking)

    renderOwnerRoute(
      '/owner/bookings/101',
      '/owner/bookings/:id',
      <OwnerBookingDetailPage />,
    )

    await screen.findByRole('heading', { name: 'BK-2026-0101' })
    expect(screen.queryByRole('button', {
      name: 'Xác nhận booking',
    })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', {
      name: 'Từ chối booking',
    })).not.toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', {
      name: 'Đánh dấu hoàn thành',
    }))
    fireEvent.click(within(
      screen.getByRole('dialog', { name: 'Hoàn tất booking' }),
    ).getByRole('button', { name: 'Đánh dấu hoàn thành' }))

    await waitFor(() => {
      expect(completeOwnerBooking).toHaveBeenCalledTimes(1)
      expect(completeOwnerBooking).toHaveBeenCalledWith(pendingBooking.id)
    })
    expect(await screen.findByText('Đã hoàn tất booking')).toBeInTheDocument()
  })
})
