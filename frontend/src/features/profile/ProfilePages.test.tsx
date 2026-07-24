import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../../api/apiError'
import { useAuth } from '../auth'
import type { AuthContextValue } from '../auth/authContext'
import { ChangePasswordPage } from './ChangePasswordPage'
import { ProfilePage } from './ProfilePage'
import {
  changePassword,
  getProfile,
  updateProfile,
} from './profileApi'
import type { Profile } from './types'

vi.mock('../auth', () => ({
  useAuth: vi.fn(),
}))

vi.mock('./profileApi', () => ({
  changePassword: vi.fn(),
  getProfile: vi.fn(),
  updateProfile: vi.fn(),
}))

const mockedUseAuth = vi.mocked(useAuth)
const mockedChangePassword = vi.mocked(changePassword)
const mockedGetProfile = vi.mocked(getProfile)
const mockedUpdateProfile = vi.mocked(updateProfile)
const syncUser = vi.fn()

const profile: Profile = {
  id: 7,
  email: 'customer@example.com',
  fullName: 'Nguyễn Văn A',
  phone: '+84901234567',
  avatarUrl: null,
  role: 'CUSTOMER',
  status: 'ACTIVE',
  createdAt: '2026-07-23T00:00:00Z',
  updatedAt: '2026-07-23T00:00:00Z',
}

function renderPage(page: 'profile' | 'password') {
  const queryClient = new QueryClient({
    defaultOptions: {
      queries: { retry: false, staleTime: 0 },
      mutations: { retry: false },
    },
  })

  render(
    <MemoryRouter>
      <QueryClientProvider client={queryClient}>
        {page === 'profile' ? <ProfilePage /> : <ChangePasswordPage />}
      </QueryClientProvider>
    </MemoryRouter>,
  )
}

describe('profile pages', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mockedUseAuth.mockReturnValue({
      user: null,
      accessToken: 'access-token',
      isAuthenticated: true,
      isLoading: false,
      login: vi.fn(),
      logout: vi.fn(),
      syncUser,
    } satisfies AuthContextValue)
    mockedGetProfile.mockResolvedValue(profile)
  })

  it('submits the exact update profile DTO and refreshes cached identity', async () => {
    const user = userEvent.setup()
    const updatedProfile = {
      ...profile,
      fullName: 'Nguyễn Văn B',
      phone: '+84909999999',
    }
    mockedUpdateProfile.mockResolvedValue(updatedProfile)
    renderPage('profile')

    const fullNameInput = await screen.findByLabelText(
      'Họ và tên *',
      {},
      { timeout: 3_000 },
    )
    await user.clear(fullNameInput)
    await user.type(fullNameInput, updatedProfile.fullName)
    const phoneInput = screen.getByLabelText('Số điện thoại')
    await user.clear(phoneInput)
    await user.type(phoneInput, updatedProfile.phone)
    await user.click(screen.getByRole('button', { name: 'Lưu thay đổi' }))

    expect(mockedUpdateProfile.mock.calls[0]?.[0]).toEqual({
      fullName: 'Nguyễn Văn B',
      phone: '+84909999999',
      avatarUrl: null,
    })
    expect(await screen.findByText('Hồ sơ đã được cập nhật.')).toBeInTheDocument()
    expect(syncUser).toHaveBeenCalledWith(updatedProfile)
  })

  it('shows PHONE_ALREADY_EXISTS on the phone field', async () => {
    const user = userEvent.setup()
    mockedUpdateProfile.mockRejectedValue(new ApiError('Phone is already registered', {
      status: 409,
      code: 'PHONE_ALREADY_EXISTS',
    }))
    renderPage('profile')

    const phoneInput = await screen.findByLabelText(
      'Số điện thoại',
      {},
      { timeout: 3_000 },
    )
    await user.clear(phoneInput)
    await user.type(phoneInput, '+84908888888')
    await user.click(screen.getByRole('button', { name: 'Lưu thay đổi' }))

    expect(await screen.findByText(
      'Số điện thoại này đã được sử dụng bởi tài khoản khác.',
    )).toBeInTheDocument()
  })

  it('sends only the password DTO and clears password fields after success', async () => {
    const user = userEvent.setup()
    mockedChangePassword.mockResolvedValue(undefined)
    renderPage('password')

    const currentPassword = screen.getByLabelText('Mật khẩu hiện tại *')
    const newPassword = screen.getByLabelText('Mật khẩu mới *')
    const confirmPassword = screen.getByLabelText('Xác nhận mật khẩu mới *')
    await user.type(currentPassword, 'OldPassword123')
    await user.type(newPassword, 'NewPassword123')
    await user.type(confirmPassword, 'NewPassword123')
    await user.click(screen.getByRole('button', { name: 'Đổi mật khẩu' }))

    expect(mockedChangePassword.mock.calls[0]?.[0]).toEqual({
      currentPassword: 'OldPassword123',
      newPassword: 'NewPassword123',
    })
    expect(await screen.findByText(/Các ô mật khẩu đã được xóa/)).toBeInTheDocument()
    expect(currentPassword).toHaveValue('')
    expect(newPassword).toHaveValue('')
    expect(confirmPassword).toHaveValue('')
  })
})
