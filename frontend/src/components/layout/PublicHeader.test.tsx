import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, useLocation } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'

import { useAuth } from '../../features/auth'
import { PublicHeader } from './PublicHeader'

vi.mock('../../features/auth', () => ({
  useAuth: vi.fn(),
}))

vi.mock('../../features/chat/components/ChatUnreadLink', () => ({
  ChatUnreadLink: () => <a href="/messages">Tin nhắn</a>,
}))

vi.mock('../../features/notifications/components/NotificationBell', () => ({
  NotificationBell: () => <a href="/notifications">Thông báo</a>,
}))

const mockedUseAuth = vi.mocked(useAuth)

function LocationDisplay() {
  const location = useLocation()
  return <output aria-label="Đường dẫn hiện tại">{location.pathname}</output>
}

describe('PublicHeader account menu', () => {
  it('shows the signed-in identity and supports logout from the mobile menu', async () => {
    const userEventApi = userEvent.setup()
    const logout = vi.fn().mockResolvedValue(undefined)
    mockedUseAuth.mockReturnValue({
      user: {
        id: 1,
        email: 'hung@example.com',
        fullName: 'Hoàng Văn Hùng',
        phone: null,
        role: 'CUSTOMER',
        status: 'ACTIVE',
        createdAt: '2026-08-16T00:00:00Z',
      },
      accessToken: 'access-token',
      isAuthenticated: true,
      isLoading: false,
      login: vi.fn(),
      loginWithGoogle: vi.fn(),
      logout,
    })

    render(
      <MemoryRouter>
        <PublicHeader />
      </MemoryRouter>,
    )

    const trigger = screen.getByRole('button', {
      name: 'Mở menu tài khoản của Hoàng Văn Hùng',
    })
    expect(trigger).toHaveAttribute('aria-expanded', 'false')

    await userEventApi.click(trigger)

    const menu = screen.getByRole('menu')
    expect(trigger).toHaveAttribute('aria-expanded', 'true')
    expect(within(menu).getByText('Hoàng Văn Hùng')).toBeInTheDocument()
    expect(within(menu).getByText('hung@example.com')).toBeInTheDocument()

    await userEventApi.click(within(menu).getByRole('menuitem', { name: 'Đăng xuất' }))

    expect(logout).toHaveBeenCalledOnce()
    expect(screen.queryByRole('menu')).not.toBeInTheDocument()
  })

  it('opens mobile navigation without a duplicate messages item and closes after navigation', async () => {
    const userEventApi = userEvent.setup()
    mockedUseAuth.mockReturnValue({
      user: {
        id: 1,
        email: 'hung@example.com',
        fullName: 'Hoàng Văn Hùng',
        phone: null,
        role: 'CUSTOMER',
        status: 'ACTIVE',
        createdAt: '2026-08-16T00:00:00Z',
      },
      accessToken: 'access-token',
      isAuthenticated: true,
      isLoading: false,
      login: vi.fn(),
      loginWithGoogle: vi.fn(),
      logout: vi.fn().mockResolvedValue(undefined),
    })

    render(
      <MemoryRouter>
        <PublicHeader />
        <LocationDisplay />
      </MemoryRouter>,
    )

    const trigger = screen.getByRole('button', { name: 'Mở menu điều hướng' })
    await userEventApi.click(trigger)

    const mobileNavigation = document.getElementById('mobile-navigation-panel')
    expect(mobileNavigation).not.toBeNull()
    expect(within(mobileNavigation as HTMLElement).queryByRole('link', { name: 'Tin nhắn' })).not.toBeInTheDocument()

    await userEventApi.click(within(mobileNavigation as HTMLElement).getByRole('link', { name: 'Tìm sân' }))

    expect(screen.getByLabelText('Đường dẫn hiện tại')).toHaveTextContent('/fields')
    expect(document.getElementById('mobile-navigation-panel')).not.toBeInTheDocument()
  })
})
