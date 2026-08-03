import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { useAuth } from '../auth'
import type { AuthContextValue } from '../auth/authContext'
import {
  cancelMyStadiumApplication,
  createStadiumApplication,
  getMyStadiumApplication,
} from './api/stadiumApplicationApi'
import { StadiumApplicationPage } from './pages/StadiumApplicationPage'
import type { StadiumApplicationResponse } from './types/stadiumApplicationTypes'

vi.mock('../auth', () => ({
  useAuth: vi.fn(),
}))

vi.mock('./api/stadiumApplicationApi', () => ({
  cancelMyStadiumApplication: vi.fn(),
  createStadiumApplication: vi.fn(),
  deleteStadiumApplicationEvidence: vi.fn(),
  getMyStadiumApplication: vi.fn(),
  uploadStadiumApplicationEvidence: vi.fn(),
}))

const mockedUseAuth = vi.mocked(useAuth)
const mockedGetMyStadiumApplication = vi.mocked(getMyStadiumApplication)
const mockedCreateStadiumApplication = vi.mocked(createStadiumApplication)
const mockedCancelMyStadiumApplication = vi.mocked(cancelMyStadiumApplication)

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
        <StadiumApplicationPage />
      </QueryClientProvider>
    </MemoryRouter>,
  )
}

describe('StadiumApplicationPage', () => {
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

  it('lets an OWNER open the same form to register an additional location', async () => {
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
    mockedGetMyStadiumApplication.mockResolvedValue(null)

    renderPage()

    expect(await screen.findByRole('heading', { name: 'Đăng ký thêm địa điểm' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Hồ sơ đăng ký địa điểm' })).toBeInTheDocument()
  })

  it('refreshes the current customer after approval so owner navigation becomes available', async () => {
    const promotedUser = {
      id: 1,
      email: 'customer@example.com',
      fullName: 'Nguyễn Văn Customer',
      phone: '0901234567',
      role: 'OWNER' as const,
      status: 'ACTIVE' as const,
      createdAt: '2026-07-24T00:00:00Z',
    }
    const refreshUser = vi.fn().mockResolvedValue(promotedUser)
    mockedUseAuth.mockReturnValue({
      user: { ...promotedUser, role: 'CUSTOMER' },
      accessToken: 'access-token',
      isAuthenticated: true,
      isLoading: false,
      login: vi.fn(),
      logout: vi.fn(),
      refreshUser,
    } satisfies AuthContextValue)
    mockedGetMyStadiumApplication.mockResolvedValue({
      id: 9,
      userId: 1,
      applicantRole: 'OWNER',
      businessName: 'Sân đã duyệt',
      contactPhone: '0901234567',
      verificationDocuments: ['https://example.com/license.pdf'],
      status: 'APPROVED',
      createdAt: '2026-07-24T10:00:00Z',
      updatedAt: '2026-07-24T11:00:00Z',
    })

    renderPage()

    expect(await screen.findByText('Hồ sơ đã được phê duyệt')).toBeInTheDocument()
    await waitFor(() => expect(refreshUser).toHaveBeenCalledTimes(1))
  })

  it('completes all four steps and submits the stadium application', async () => {
    const user = userEvent.setup()
    mockedGetMyStadiumApplication.mockResolvedValue(null)
    const mockCreatedResponse: StadiumApplicationResponse = {
      id: 10,
      userId: 1,
      applicantRole: 'CUSTOMER',
      businessName: 'Sân bóng Hà Nội',
      contactPhone: '0901234567',
      verificationDocuments: ['https://example.com/doc1.pdf'],
      status: 'PENDING',
      createdAt: '2026-07-24T10:00:00Z',
      updatedAt: '2026-07-24T10:00:00Z',
    }
    mockedCreateStadiumApplication.mockResolvedValue(mockCreatedResponse)

    renderPage()

    await user.type(await screen.findByLabelText(/^Tên cơ sở kinh doanh/), 'Sân bóng Hà Nội')
    await user.click(screen.getByRole('button', { name: 'Tiếp tục' }))

    expect(screen.queryByLabelText(/^Quận hoặc huyện/)).not.toBeInTheDocument()
    await user.type(screen.getByLabelText(/Số nhà, tên đường/i), '10 đường Trần Phú')
    await user.type(screen.getByLabelText(/^Phường hoặc xã/), 'Phường Mộ Lao')
    await user.type(screen.getByLabelText(/^Tỉnh hoặc thành phố/), 'Hà Nội')
    await user.type(screen.getByLabelText(/Đường dẫn Google Maps/i), 'https://maps.google.com/?q=Ha+Noi')
    await user.click(screen.getByRole('button', { name: 'Tiếp tục' }))

    await user.click(screen.getByRole('tab', { name: 'Thêm bằng đường dẫn' }))
    await user.type(screen.getByLabelText('Tên tài liệu'), 'Giấy phép kinh doanh')
    await user.type(screen.getByLabelText('Đường dẫn HTTPS'), 'https://example.com/doc1.pdf')
    await user.click(screen.getByRole('button', { name: 'Thêm đường dẫn' }))
    await user.click(screen.getByRole('button', { name: 'Tiếp tục' }))

    await user.click(screen.getByRole('checkbox', { name: /Tôi xác nhận thông tin/i }))
    await user.click(screen.getByRole('button', { name: 'Gửi yêu cầu xét duyệt' }))

    expect(mockedCreateStadiumApplication).toHaveBeenCalledWith({
      businessName: 'Sân bóng Hà Nội',
      representativeName: 'Nguyễn Văn Customer',
      contactPhone: '0901234567',
      contactEmail: 'customer@example.com',
      addressLine: '10 đường Trần Phú',
      ward: 'Phường Mộ Lao',
      city: 'Hà Nội',
      googleMapsUrl: 'https://maps.google.com/?q=Ha+Noi',
      verificationDocuments: [],
      evidences: [{
        sourceType: 'LINK',
        category: 'OTHER',
        title: 'Giấy phép kinh doanh',
        externalUrl: 'https://example.com/doc1.pdf',
      }],
    })
  }, 20_000)

  it('displays PENDING status and handles cancellation', async () => {
    const user = userEvent.setup()
    const pendingRequest: StadiumApplicationResponse = {
      id: 15,
      userId: 1,
      applicantRole: 'CUSTOMER',
      businessName: 'Sân bóng Bình Thạnh',
      contactPhone: '0901234567',
      verificationDocuments: ['https://example.com/license.pdf'],
      status: 'PENDING',
      createdAt: '2026-07-24T12:00:00Z',
      updatedAt: '2026-07-24T12:00:00Z',
    }
    mockedGetMyStadiumApplication.mockResolvedValue(pendingRequest)
    mockedCancelMyStadiumApplication.mockResolvedValue({
      ...pendingRequest,
      status: 'CANCELLED',
    })

    renderPage()

    expect(await screen.findByText('Hồ sơ đã được gửi thành công')).toBeInTheDocument()
    expect(screen.getByText('Sân bóng Bình Thạnh')).toBeInTheDocument()

    const cancelButton = screen.getByRole('button', { name: 'Hủy hồ sơ đăng ký' })
    await user.click(cancelButton)

    expect(screen.getByText('Xác nhận hủy hồ sơ')).toBeInTheDocument()

    const confirmButton = screen.getByRole('button', { name: 'Hủy hồ sơ' })
    await user.click(confirmButton)

    await waitFor(() => {
      expect(mockedCancelMyStadiumApplication).toHaveBeenCalled()
    })
  })

  it('displays REJECTED status and allows resubmitting a new request', async () => {
    const user = userEvent.setup()
    const rejectedRequest: StadiumApplicationResponse = {
      id: 20,
      userId: 1,
      applicantRole: 'CUSTOMER',
      businessName: 'Sân bóng Cầu Giấy',
      contactPhone: '0901234567',
      verificationDocuments: ['https://example.com/old_doc.pdf'],
      status: 'REJECTED',
      rejectionReason: 'Giấy tờ minh chứng chưa rõ nét',
      createdAt: '2026-07-24T08:00:00Z',
      updatedAt: '2026-07-24T09:00:00Z',
    }
    mockedGetMyStadiumApplication.mockResolvedValue(rejectedRequest)

    renderPage()

    expect(await screen.findByText('Hồ sơ cần được cập nhật')).toBeInTheDocument()
    expect(screen.getByText('Giấy tờ minh chứng chưa rõ nét')).toBeInTheDocument()

    const resubmitButton = screen.getByRole('button', { name: 'Cập nhật và gửi lại hồ sơ' })
    await user.click(resubmitButton)

    expect(screen.getByLabelText(/^Tên cơ sở kinh doanh/)).toHaveValue('Sân bóng Cầu Giấy')
  })

  it('does not render mojibake text and blocks moving on when required fields are missing', async () => {
    const user = userEvent.setup()
    mockedGetMyStadiumApplication.mockResolvedValue(null)

    const { container } = renderPage()

    await screen.findByText('Hồ sơ đăng ký địa điểm')
    expect(container.textContent).not.toMatch(/Ã|Ä|Æ|áº|á»|â€/)

    await user.clear(screen.getByLabelText(/^Tên người đại diện/))
    await user.click(screen.getByRole('button', { name: 'Tiếp tục' }))

    expect(await screen.findByText('Tên người đại diện phải có ít nhất 2 ký tự.')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Thông tin cơ sở' })).toBeInTheDocument()
  })
})
