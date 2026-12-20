import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, useLocation } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import { ApiError } from '../../api/apiError'
import { useAuth } from '../auth'
import type { AuthContextValue } from '../auth/authContext'
import { ChangePasswordPage } from './ChangePasswordPage'
import { ProfilePage } from './ProfilePage'
import {
  changePassword,
  deleteTemporaryAvatar,
  getProfile,
  updateProfile,
  uploadAvatar,
} from './profileApi'
import type { Profile } from './types'

vi.mock('../auth', () => ({
  useAuth: vi.fn(),
}))

vi.mock('./profileApi', () => ({
  changePassword: vi.fn(),
  deleteTemporaryAvatar: vi.fn(),
  getProfile: vi.fn(),
  updateProfile: vi.fn(),
  uploadAvatar: vi.fn(),
}))

const mockedUseAuth = vi.mocked(useAuth)
const mockedChangePassword = vi.mocked(changePassword)
const mockedDeleteTemporaryAvatar = vi.mocked(deleteTemporaryAvatar)
const mockedGetProfile = vi.mocked(getProfile)
const mockedUpdateProfile = vi.mocked(updateProfile)
const mockedUploadAvatar = vi.mocked(uploadAvatar)
const syncUser = vi.fn()
const logout = vi.fn()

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

function NavigationProbe() {
  const location = useLocation()
  return <output data-testid="destination">{location.pathname} {JSON.stringify(location.state)}</output>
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
        <NavigationProbe />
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
      logout,
      syncUser,
    } satisfies AuthContextValue)
    mockedGetProfile.mockResolvedValue(profile)
    mockedDeleteTemporaryAvatar.mockResolvedValue(undefined)
    Object.defineProperty(URL, 'createObjectURL', {
      configurable: true,
      value: vi.fn(() => 'blob:avatar-preview'),
    })
    Object.defineProperty(URL, 'revokeObjectURL', {
      configurable: true,
      value: vi.fn(),
    })
  })

  it.each([null, '/api/public/avatars/7', 'https://images.example.test/avatar.jpg'])(
    'updates profile fields without resubmitting the existing avatar %s',
    async (avatarUrl) => {
      const user = userEvent.setup()
      mockedGetProfile.mockResolvedValue({ ...profile, avatarUrl })
      const updatedProfile = {
        ...profile,
        avatarUrl,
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
      expect(fullNameInput).toHaveValue(profile.fullName)
      await user.clear(fullNameInput)
      await user.type(fullNameInput, updatedProfile.fullName)
      const phoneInput = screen.getByLabelText('Số điện thoại')
      await user.clear(phoneInput)
      await user.type(phoneInput, updatedProfile.phone)
      await user.click(screen.getByRole('button', { name: 'Lưu thay đổi' }))

      expect(await screen.findByText('Hồ sơ đã được cập nhật.')).toBeInTheDocument()
      expect(mockedUpdateProfile.mock.calls[0]?.[0]).toEqual({
        fullName: 'Nguyễn Văn B',
        phone: '+84909999999',
      })
      expect(syncUser).toHaveBeenCalledWith(updatedProfile)
    },
  )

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

  it.each([null, '/api/public/avatars/7'])(
    'attaches a new avatar without resubmitting existing profile values or avatar %s',
    async (avatarUrl) => {
      const user = userEvent.setup()
      mockedGetProfile.mockResolvedValue({ ...profile, avatarUrl })
      const avatar = new File(
        [new Uint8Array([0xff, 0xd8, 0xff])],
        'avatar.jpg',
        { type: 'image/jpeg' },
      )
      mockedUploadAvatar.mockResolvedValue({
        id: 42,
        purpose: 'AVATAR',
        status: 'TEMPORARY',
        originalFileName: 'avatar.jpg',
        contentType: 'image/jpeg',
        fileSize: avatar.size,
        contentUrl: '/api/files/42/content',
      })
      mockedUpdateProfile.mockResolvedValue({
        ...profile,
        avatarUrl: '/api/public/avatars/42',
      })
      renderPage('profile')

      await screen.findByLabelText('Họ và tên *', {}, { timeout: 3_000 })
      expect(screen.queryByLabelText('Đường dẫn ảnh đại diện')).not.toBeInTheDocument()
      expect(screen.queryByText('Hoặc tải ảnh từ thiết bị')).not.toBeInTheDocument()

      await user.click(screen.getByRole('button', { name: 'Mở tùy chọn ảnh đại diện' }))
      expect(screen.getByRole('button', { name: 'Xem ảnh đại diện' })).toBeInTheDocument()
      expect(screen.getByRole('button', { name: 'Đổi ảnh đại diện' })).toBeInTheDocument()
      await user.click(screen.getByRole('button', { name: 'Đổi ảnh đại diện' }))
      await user.upload(screen.getByLabelText('Chọn ảnh đại diện từ thiết bị'), avatar)

      expect(screen.getByAltText('Xem trước ảnh đại diện mới'))
        .toHaveAttribute('src', 'blob:avatar-preview')
      await user.click(screen.getByRole('button', { name: 'Lưu ảnh đại diện' }))

      expect(mockedUploadAvatar).toHaveBeenCalledWith(avatar)
      expect(mockedUpdateProfile.mock.calls[0]?.[0]).toEqual({
        avatarFileId: 42,
      })
      expect(syncUser).toHaveBeenCalledWith(expect.objectContaining({
        avatarUrl: '/api/public/avatars/42',
      }))
      expect(await screen.findByText('Ảnh đại diện đã được cập nhật.')).toBeInTheDocument()
    },
  )

  it('opens the current avatar in a viewer from the avatar actions', async () => {
    const user = userEvent.setup()
    mockedGetProfile.mockResolvedValue({
      ...profile,
      avatarUrl: '/api/public/avatars/7',
    })
    renderPage('profile')

    await user.click(await screen.findByRole(
      'button',
      { name: 'Mở tùy chọn ảnh đại diện' },
      { timeout: 3_000 },
    ))
    await user.click(screen.getByRole('button', { name: 'Xem ảnh đại diện' }))

    expect(screen.getByRole('dialog', { name: 'Xem ảnh đại diện' })).toBeInTheDocument()
    expect(screen.getAllByAltText(`Ảnh đại diện của ${profile.fullName}`)).toHaveLength(2)
  })

  it('clears password fields, ends the session and requests login after password change', async () => {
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
    await waitFor(() => expect(screen.getByTestId('destination')).toHaveTextContent('/login'))
    expect(screen.getByTestId('destination')).toHaveTextContent('passwordChanged')
    expect(logout).toHaveBeenCalledOnce()
    expect(currentPassword).toHaveValue('')
    expect(newPassword).toHaveValue('')
    expect(confirmPassword).toHaveValue('')
  })
})
