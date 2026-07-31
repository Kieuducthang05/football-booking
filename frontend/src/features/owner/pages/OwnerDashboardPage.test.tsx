import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import type { AuthContextValue } from '../../auth/authContext'
import { useAuth } from '../../auth'
import type { Booking } from '../../bookings/types/booking'
import {
  getLocalDateString,
  getOwnerDashboard,
} from '../api/ownerDashboardApi'
import type { OwnerDashboardData } from '../types/ownerDashboard'
import { OwnerDashboardPage } from './OwnerDashboardPage'

vi.mock('../../auth', () => ({
  useAuth: vi.fn(),
}))

vi.mock('../api/ownerDashboardApi', () => ({
  getLocalDateString: vi.fn(),
  getOwnerDashboard: vi.fn(),
}))

const mockedUseAuth = vi.mocked(useAuth)
const mockedGetLocalDateString = vi.mocked(getLocalDateString)
const mockedGetOwnerDashboard = vi.mocked(getOwnerDashboard)

const recentBooking: Booking = {
  id: 91,
  bookingCode: 'BK-091',
  fieldId: 12,
  bookingDate: '2026-07-24',
  startTime: '18:00:00',
  endTime: '19:30:00',
  unitPrice: 300_000,
  totalPrice: 450_000,
  pricingMode: 'HOURLY_LEGACY',
  slotTemplateId: null,
  durationMinutes: null,
  fixedSlotPrice: null,
  status: 'PENDING_CONFIRMATION',
  contactName: 'Nguyễn Văn A',
  contactPhone: '+84901234567',
  notes: null,
  createdAt: '2026-07-24T08:00:00Z',
  updatedAt: '2026-07-24T08:00:00Z',
}

const dashboardData: OwnerDashboardData = {
  stadiumCount: 2,
  fieldCount: 6,
  todayBookingCount: 4,
  pendingConfirmationCount: 3,
  recentBookings: [recentBooking],
  fieldNames: { 12: 'Sân 7A' },
}

function renderDashboard() {
  const queryClient = new QueryClient({
    defaultOptions: {
      queries: { retry: false, staleTime: 0 },
    },
  })

  render(
    <MemoryRouter>
      <QueryClientProvider client={queryClient}>
        <OwnerDashboardPage />
      </QueryClientProvider>
    </MemoryRouter>,
  )
}

describe('owner dashboard', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mockedGetLocalDateString.mockReturnValue('2026-07-24')
    mockedUseAuth.mockReturnValue({
      user: {
        id: 7,
        email: 'owner@example.com',
        fullName: 'Chủ sân',
        phone: null,
        role: 'OWNER',
        status: 'ACTIVE',
        createdAt: '2026-07-01T00:00:00Z',
      },
      accessToken: 'access-token',
      isAuthenticated: true,
      isLoading: false,
      login: vi.fn(),
      logout: vi.fn(),
    } satisfies AuthContextValue)
  })

  it('renders only values returned by the owner dashboard query', async () => {
    mockedGetOwnerDashboard.mockResolvedValue(dashboardData)
    renderDashboard()

    expect(screen.getByText('Đang tải tổng quan vận hành...')).toBeInTheDocument()
    expect(await screen.findByText('BK-091')).toBeInTheDocument()

    const summary = screen.getByLabelText('Số liệu tổng quan')
    const stadiumCard = within(summary).getByText('Sân bóng').closest('article')
    const fieldCard = within(summary).getByText('Sân thi đấu').closest('article')
    const pendingCard = within(summary).getByText('Chờ xác nhận').closest('article')

    expect(stadiumCard && within(stadiumCard).getByText('2')).toBeInTheDocument()
    expect(fieldCard && within(fieldCard).getByText('6')).toBeInTheDocument()
    expect(pendingCard && within(pendingCard).getByText('3')).toBeInTheDocument()
    expect(screen.getByText('Sân 7A')).toBeInTheDocument()
    expect(screen.getByText('Chưa có API')).toBeInTheDocument()
    expect(screen.getByText('TODO: thêm API thống kê doanh thu')).toBeInTheDocument()
    expect(mockedGetOwnerDashboard).toHaveBeenCalledTimes(1)
    expect(mockedGetOwnerDashboard).toHaveBeenCalledWith('2026-07-24')
  })

  it('shows an error state when dashboard endpoints fail', async () => {
    mockedGetOwnerDashboard.mockRejectedValue(new Error('Không thể kết nối máy chủ.'))
    renderDashboard()

    expect(await screen.findByRole('alert')).toHaveTextContent('Chưa thể tải dashboard')
    expect(screen.getByRole('alert')).toHaveTextContent('Không thể kết nối máy chủ.')
    expect(screen.getByRole('button', { name: 'Thử lại' })).toBeInTheDocument()
  })
})
