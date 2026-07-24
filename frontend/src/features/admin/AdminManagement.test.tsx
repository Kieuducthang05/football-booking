import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import {
  act,
  fireEvent,
  render,
  screen,
  waitFor,
} from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import type { AuthContextValue } from '../auth/authContext'
import { useAuth } from '../auth/useAuth'
import {
  approveAdminOwnerRequest,
  approveAdminStadium,
  changeAdminUserStatus,
  getAdminBookings,
  getAdminOwnerRequests,
  getAdminStadiums,
  getAdminUsers,
  rejectAdminOwnerRequest,
  rejectAdminStadium,
} from './api/adminApi'
import { AdminUsersPage } from './pages/AdminUsersPage'
import type { AdminUser } from './types/admin'

vi.mock('../auth/useAuth', () => ({
  useAuth: vi.fn(),
}))

vi.mock('./api/adminApi', () => ({
  approveAdminOwnerRequest: vi.fn(),
  approveAdminStadium: vi.fn(),
  changeAdminUserStatus: vi.fn(),
  getAdminBookings: vi.fn(),
  getAdminOwnerRequests: vi.fn(),
  getAdminStadiums: vi.fn(),
  getAdminUsers: vi.fn(),
  rejectAdminOwnerRequest: vi.fn(),
  rejectAdminStadium: vi.fn(),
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

describe('admin user actions', () => {
  beforeEach(() => {
    mockedUseAuth.mockReturnValue(authValue())
    vi.mocked(getAdminUsers).mockReset().mockResolvedValue(pageWith([customerUser]))
    vi.mocked(changeAdminUserStatus).mockReset()
    vi.mocked(getAdminOwnerRequests).mockReset()
    vi.mocked(approveAdminOwnerRequest).mockReset()
    vi.mocked(rejectAdminOwnerRequest).mockReset()
    vi.mocked(getAdminStadiums).mockReset()
    vi.mocked(approveAdminStadium).mockReset()
    vi.mocked(rejectAdminStadium).mockReset()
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
