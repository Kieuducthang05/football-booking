import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import {
  act,
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import type { AuthContextValue } from '../auth/authContext'
import { useAuth } from '../auth/useAuth'
import {
  approveAdminStadiumApplication,
  changeAdminUserStatus,
  getAdminBookings,
  getAdminStadiumApplications,
  getAdminStadiums,
  getAdminUsers,
  rejectAdminStadiumApplication,
} from './api/adminApi'
import { AdminUsersPage } from './pages/AdminUsersPage'
import { AdminStadiumApplicationsPage } from './pages/AdminStadiumApplicationsPage'
import type { AdminStadiumApplication, AdminUser } from './types/admin'

vi.mock('../auth/useAuth', () => ({
  useAuth: vi.fn(),
}))

vi.mock('./api/adminApi', () => ({
  approveAdminStadiumApplication: vi.fn(),
  changeAdminUserStatus: vi.fn(),
  getAdminBookings: vi.fn(),
  getAdminStadiumApplications: vi.fn(),
  getAdminStadiums: vi.fn(),
  getAdminUsers: vi.fn(),
  rejectAdminStadiumApplication: vi.fn(),
}))

const mockedUseAuth = vi.mocked(useAuth)
const adminUser: AdminUser = {
  id: 1,
  email: 'admin@example.com',
  phone: null,
  fullName: 'Quản trị viên',
  role: 'ADMIN',
  status: 'ACTIVE',
  createdAt: '2026-07-01T00:00:00Z',
  updatedAt: '2026-07-01T00:00:00Z',
}
const customerUser: AdminUser = {
  id: 2,
  email: 'customer@example.com',
  phone: '+84901234567',
  fullName: 'Khách hàng thử nghiệm',
  role: 'CUSTOMER',
  status: 'ACTIVE',
  createdAt: '2026-07-02T00:00:00Z',
  updatedAt: '2026-07-02T00:00:00Z',
}

function authValue(): AuthContextValue {
  return {
    user: {
      id: adminUser.id,
      email: adminUser.email,
      fullName: adminUser.fullName,
      phone: null,
      role: 'ADMIN',
      status: 'ACTIVE',
      createdAt: adminUser.createdAt,
    },
    accessToken: null,
    isAuthenticated: true,
    isLoading: false,
    login: vi.fn(),
    logout: vi.fn(),
  }
}

function pageWith(users: AdminUser[]) {
  return {
    content: users,
    page: 0,
    size: 10,
    totalElements: users.length,
    totalPages: 1,
    first: true,
    last: true,
  }
}

function deferred<T>() {
  let resolve!: (value: T) => void
  const promise = new Promise<T>((resolvePromise) => {
    resolve = resolvePromise
  })
  return { promise, resolve }
}

function renderUsersPage() {
  const queryClient = new QueryClient({
    defaultOptions: {
      queries: { retry: false },
      mutations: { retry: false },
    },
  })

  render(
    <QueryClientProvider client={queryClient}>
      <AdminUsersPage />
    </QueryClientProvider>,
  )
}

function renderStadiumApplicationsPage() {
  const queryClient = new QueryClient({
    defaultOptions: {
      queries: { retry: false },
      mutations: { retry: false },
    },
  })

  render(
    <MemoryRouter>
      <QueryClientProvider client={queryClient}>
        <AdminStadiumApplicationsPage />
      </QueryClientProvider>
    </MemoryRouter>,
  )
}

const customerApplication: AdminStadiumApplication = {
  id: 101,
  userId: 21,
  applicantRole: 'CUSTOMER',
  businessName: 'Sân Trung Tâm',
  contactPhone: '+84901234567',
  verificationDocuments: [],
  status: 'PENDING',
  createdAt: '2026-07-25T08:00:00Z',
  updatedAt: '2026-07-25T08:00:00Z',
}

const ownerApplication: AdminStadiumApplication = {
  id: 102,
  userId: 22,
  applicantRole: 'OWNER',
  businessName: 'Sân Quận 7',
  contactPhone: '+84907654321',
  verificationDocuments: [],
  status: 'PENDING',
  createdAt: '2026-07-25T09:00:00Z',
  updatedAt: '2026-07-25T09:00:00Z',
}

describe('admin user actions', () => {
  beforeEach(() => {
    mockedUseAuth.mockReturnValue(authValue())
    vi.mocked(getAdminUsers).mockReset().mockResolvedValue(pageWith([customerUser]))
    vi.mocked(changeAdminUserStatus).mockReset()
    vi.mocked(getAdminStadiumApplications).mockReset()
    vi.mocked(approveAdminStadiumApplication).mockReset()
    vi.mocked(rejectAdminStadiumApplication).mockReset()
    vi.mocked(getAdminStadiums).mockReset()
    vi.mocked(getAdminBookings).mockReset()
  })

  it('confirms a block action once, sends the OpenAPI DTO and invalidates the list', async () => {
    const user = userEvent.setup()
    const pendingRequest = deferred<AdminUser>()
    vi.mocked(changeAdminUserStatus).mockReturnValue(pendingRequest.promise)
    renderUsersPage()

    expect(await screen.findByText(customerUser.email)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Khóa' }))

    const dialog = screen.getByRole('dialog')
    await user.type(
      screen.getByRole('textbox', { name: 'Lý do (không bắt buộc)' }),
      'Phát hiện hành vi bất thường',
    )
    const confirmButton = screen.getByRole('button', { name: 'Khóa tài khoản' })
    await user.click(confirmButton)
    fireEvent.click(confirmButton)

    expect(changeAdminUserStatus).toHaveBeenCalledTimes(1)
    expect(changeAdminUserStatus).toHaveBeenCalledWith(
      customerUser.id,
      'BLOCKED',
      'Phát hiện hành vi bất thường',
    )
    expect(dialog).toBeInTheDocument()
    expect(confirmButton).toBeDisabled()

    await act(async () => {
      pendingRequest.resolve({
        ...customerUser,
        status: 'BLOCKED',
        updatedAt: '2026-07-24T00:00:00Z',
      })
      await pendingRequest.promise
    })

    expect(await screen.findByRole('status')).toHaveTextContent(
      'Khách hàng thử nghiệm đã được khóa.',
    )
    await waitFor(() => expect(getAdminUsers).toHaveBeenCalledTimes(2))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  it('disables the self-block action for the current admin', async () => {
    vi.mocked(getAdminUsers).mockResolvedValue(pageWith([adminUser]))
    renderUsersPage()

    expect(await screen.findByText(adminUser.email)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Khóa' })).toBeDisabled()
    expect(changeAdminUserStatus).not.toHaveBeenCalled()
  })
})

describe('admin stadium application actions', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    vi.mocked(getAdminStadiumApplications).mockResolvedValue([
      customerApplication,
      ownerApplication,
    ])
  })

  it('shows both application types and approves a customer first location', async () => {
    const user = userEvent.setup()
    vi.mocked(approveAdminStadiumApplication).mockResolvedValue({
      ...customerApplication,
      applicantRole: 'OWNER',
      status: 'APPROVED',
    })
    renderStadiumApplicationsPage()

    const customerName = await screen.findByText(customerApplication.businessName)
    expect(screen.getByText('Địa điểm đầu tiên')).toBeInTheDocument()
    expect(screen.getByText('Địa điểm bổ sung')).toBeInTheDocument()

    const customerRow = customerName.closest('tr')
    expect(customerRow).not.toBeNull()
    await user.click(within(customerRow!).getByRole('button', { name: 'Phê duyệt' }))
    const dialog = screen.getByRole('dialog')
    await user.click(within(dialog).getByRole('button', { name: 'Phê duyệt' }))

    await waitFor(() => {
      expect(approveAdminStadiumApplication).toHaveBeenCalledTimes(1)
      expect(vi.mocked(approveAdminStadiumApplication).mock.calls[0]?.[0])
        .toBe(customerApplication.id)
    })
    expect(await screen.findByRole('status')).toHaveTextContent(
      'Hồ sơ Sân Trung Tâm đã được phê duyệt.',
    )
  })

  it('rejects an owner additional-location application with the required reason', async () => {
    const user = userEvent.setup()
    vi.mocked(rejectAdminStadiumApplication).mockResolvedValue({
      ...ownerApplication,
      status: 'REJECTED',
      rejectionReason: 'Minh chứng chưa đầy đủ',
    })
    renderStadiumApplicationsPage()

    const ownerName = await screen.findByText(ownerApplication.businessName)
    const ownerRow = ownerName.closest('tr')
    expect(ownerRow).not.toBeNull()
    await user.click(within(ownerRow!).getByRole('button', { name: 'Từ chối' }))
    const dialog = screen.getByRole('dialog')
    await user.type(
      within(dialog).getByRole('textbox', { name: 'Lý do từ chối' }),
      'Minh chứng chưa đầy đủ',
    )
    await user.click(within(dialog).getByRole('button', { name: 'Từ chối' }))

    await waitFor(() => {
      expect(rejectAdminStadiumApplication).toHaveBeenCalledWith(
        ownerApplication.id,
        'Minh chứng chưa đầy đủ',
      )
    })
    expect(await screen.findByRole('status')).toHaveTextContent(
      'Hồ sơ Sân Quận 7 đã được từ chối.',
    )
  })
})
