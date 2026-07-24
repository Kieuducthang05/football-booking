import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { useAuth } from '../auth'
import type { AuthContextValue } from '../auth/authContext'
import {
  cancelMyOwnerRequest,
  createOwnerRequest,
  getMyOwnerRequest,
} from './api/ownerRequestApi'
import { BecomeOwnerPage } from './pages/BecomeOwnerPage'
import type { OwnerRequestResponse } from './types/ownerRequestTypes'

vi.mock('../auth', () => ({
  useAuth: vi.fn(),
}))

vi.mock('./api/ownerRequestApi', () => ({
  cancelMyOwnerRequest: vi.fn(),
  createOwnerRequest: vi.fn(),
  getMyOwnerRequest: vi.fn(),
}))

const mockedUseAuth = vi.mocked(useAuth)
const mockedGetMyOwnerRequest = vi.mocked(getMyOwnerRequest)
const mockedCreateOwnerRequest = vi.mocked(createOwnerRequest)
const mockedCancelMyOwnerRequest = vi.mocked(cancelMyOwnerRequest)

function renderPage() {
  const queryClient = new QueryClient({
    defaultOptions: {
      queries: { retry: false, staleTime: 0 },
      mutations: { retry: false },
    },
  })

  return render(
    <MemoryRouter>
      <QueryClientProvider client={queryClient}>
        <BecomeOwnerPage />
      </QueryClientProvider>
    </MemoryRouter>,
  )
}

describe('BecomeOwnerPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mockedUseAuth.mockReturnValue({
      user: {
        id: 1,
        email: 'customer@example.com',
        fullName: 'Nguyễn Văn Customer',
        phone: '0901234567',
        role: 'CUSTOMER',
        status: 'ACTIVE',
        createdAt: '2026-07-24T00:00:00Z',
      },
      accessToken: 'access-token',
      isAuthenticated: true,
      isLoading: false,
      login: vi.fn(),
      logout: vi.fn(),
    } satisfies AuthContextValue)
  })

  it('renders existing owner info banner when user role is OWNER', async () => {
    mockedUseAuth.mockReturnValue({
      user: {
        id: 2,
        email: 'owner@example.com',
        fullName: 'Trần Văn Owner',
        phone: '0909999999',
        role: 'OWNER',
        status: 'ACTIVE',
        createdAt: '2026-07-24T00:00:00Z',
      },
      accessToken: 'access-token',
      isAuthenticated: true,
      isLoading: false,
      login: vi.fn(),
      logout: vi.fn(),
    } satisfies AuthContextValue)

    renderPage()

    expect(screen.getByText('Tài khoản của bạn hiện tại đã có quyền Quản lý sân bóng.')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Đến trang quản lý sân' })).toHaveAttribute('href', '/owner')
  })

  it('renders form and submits new owner request when user has no existing request', async () => {
    const user = userEvent.setup()
    mockedGetMyOwnerRequest.mockResolvedValue(null)
    const mockCreatedResponse: OwnerRequestResponse = {
      id: 10,
      userId: 1,
      businessName: 'Sân bóng Hà Nội',
      contactPhone: '0901234567',
      verificationDocuments: ['https://example.com/doc1.pdf'],
      status: 'PENDING',
      createdAt: '2026-07-24T10:00:00Z',
      updatedAt: '2026-07-24T10:00:00Z',
    }
    mockedCreateOwnerRequest.mockResolvedValue(mockCreatedResponse)

    renderPage()

    const businessNameInput = await screen.findByLabelText(/Tên cơ sở kinh doanh/i)
    const phoneInput = screen.getByLabelText(/Số điện thoại liên hệ/i)
    const docsInput = screen.getByLabelText(/Đường dẫn giấy tờ/i)

    await user.type(businessNameInput, 'Sân bóng Hà Nội')
    await user.clear(phoneInput)
    await user.type(phoneInput, '0901234567')
    await user.type(docsInput, 'https://example.com/doc1.pdf')

    await user.click(screen.getByRole('button', { name: 'Gửi yêu cầu đăng ký' }))

    expect(mockedCreateOwnerRequest).toHaveBeenCalledWith({
      businessName: 'Sân bóng Hà Nội',
      contactPhone: '0901234567',
      verificationDocuments: ['https://example.com/doc1.pdf'],
    })
  })

  it('displays PENDING status and handles cancellation', async () => {
    const user = userEvent.setup()
    const pendingRequest: OwnerRequestResponse = {
      id: 15,
      userId: 1,
      businessName: 'Sân bóng Bình Thạnh',
      contactPhone: '0901234567',
      verificationDocuments: ['https://example.com/license.pdf'],
      status: 'PENDING',
      createdAt: '2026-07-24T12:00:00Z',
      updatedAt: '2026-07-24T12:00:00Z',
    }
    mockedGetMyOwnerRequest.mockResolvedValue(pendingRequest)
    mockedCancelMyOwnerRequest.mockResolvedValue({
      ...pendingRequest,
      status: 'CANCELLED',
    })

    renderPage()

    expect(await screen.findByText('Yêu cầu của bạn đang chờ phê duyệt')).toBeInTheDocument()
    expect(screen.getByText('Sân bóng Bình Thạnh')).toBeInTheDocument()

    const cancelButton = screen.getByRole('button', { name: 'Hủy yêu cầu đăng ký' })
    await user.click(cancelButton)

    expect(screen.getByText('Xác nhận hủy yêu cầu')).toBeInTheDocument()

    const confirmButton = screen.getByRole('button', { name: 'Hủy yêu cầu' })
    await user.click(confirmButton)

    await waitFor(() => {
      expect(mockedCancelMyOwnerRequest).toHaveBeenCalled()
    })
  })

  it('displays REJECTED status and allows resubmitting a new request', async () => {
    const user = userEvent.setup()
    const rejectedRequest: OwnerRequestResponse = {
      id: 20,
      userId: 1,
      businessName: 'Sân bóng Cầu Giấy',
      contactPhone: '0901234567',
      verificationDocuments: ['https://example.com/old_doc.pdf'],
      status: 'REJECTED',
      rejectionReason: 'Giấy tờ minh chứng chưa rõ nét',
      createdAt: '2026-07-24T08:00:00Z',
      updatedAt: '2026-07-24T09:00:00Z',
    }
    mockedGetMyOwnerRequest.mockResolvedValue(rejectedRequest)

    renderPage()

    expect(await screen.findByText('Yêu cầu đăng ký bị từ chối')).toBeInTheDocument()
    expect(screen.getByText('Giấy tờ minh chứng chưa rõ nét')).toBeInTheDocument()

    const resubmitButton = screen.getByRole('button', { name: 'Gửi lại yêu cầu đăng ký mới' })
    await user.click(resubmitButton)

    expect(screen.getByLabelText(/Tên cơ sở kinh doanh/i)).toHaveValue('Sân bóng Cầu Giấy')
  })
})
