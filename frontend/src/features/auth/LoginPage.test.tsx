import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import type { AuthContextValue } from './authContext'
import { LoginPage } from './LoginPage'
import type { UserResponse } from './types'
import { useAuth } from './useAuth'

vi.mock('./useAuth', () => ({
  useAuth: vi.fn(),
}))

const customer: UserResponse = {
  id: 1,
  email: 'customer@example.com',
  fullName: 'Nguyễn Văn A',
  phone: null,
  role: 'CUSTOMER',
  status: 'ACTIVE',
  createdAt: '2026-07-23T00:00:00Z',
}

const mockedUseAuth = vi.mocked(useAuth)

function authValue(overrides: Partial<AuthContextValue> = {}): AuthContextValue {
  return {
    user: null,
    accessToken: null,
    isAuthenticated: false,
    isLoading: false,
    login: vi.fn().mockResolvedValue(customer),
    loginWithGoogle: vi.fn().mockResolvedValue(customer),
    logout: vi.fn().mockResolvedValue(undefined),
    ...overrides,
  }
}

function BookingDestination() {
  const location = useLocation()
  return <div data-testid="booking-destination">{location.pathname}{location.search}</div>
}

describe('LoginPage', () => {
  beforeEach(() => {
    vi.stubEnv('VITE_GOOGLE_CLIENT_ID', '')
    mockedUseAuth.mockReturnValue(authValue())
  })

  afterEach(() => {
    vi.unstubAllEnvs()
  })

  it('submits the backend login DTO after client validation', async () => {
    const user = userEvent.setup()
    const login = vi.fn().mockResolvedValue(customer)
    mockedUseAuth.mockReturnValue(authValue({ login }))

    render(
      <MemoryRouter initialEntries={['/login']}>
        <LoginPage />
      </MemoryRouter>,
    )

    await user.type(screen.getByLabelText('Email *'), 'customer@example.com')
    await user.type(screen.getByLabelText('Mật khẩu *'), 'StrongPass123')
    await user.click(screen.getByRole('button', { name: 'Đăng nhập' }))

    expect(login).toHaveBeenCalledWith({
      email: 'customer@example.com',
      password: 'StrongPass123',
    })
  })

  it('shows field errors and does not call login for an invalid form', async () => {
    const user = userEvent.setup()
    const login = vi.fn().mockResolvedValue(customer)
    mockedUseAuth.mockReturnValue(authValue({ login }))

    render(
      <MemoryRouter initialEntries={['/login']}>
        <LoginPage />
      </MemoryRouter>,
    )

    await user.type(screen.getByLabelText('Email *'), 'not-an-email')
    await user.click(screen.getByRole('button', { name: 'Đăng nhập' }))

    expect(await screen.findByText('Email không đúng định dạng.')).toBeInTheDocument()
    expect(screen.getByText('Vui lòng nhập mật khẩu.')).toBeInTheDocument()
    expect(login).not.toHaveBeenCalled()
  })

  it('always shows Google login and explains the missing client configuration', async () => {
    const user = userEvent.setup()

    render(
      <MemoryRouter initialEntries={['/login']}>
        <LoginPage />
      </MemoryRouter>,
    )

    await user.click(screen.getByRole('button', { name: 'Đăng nhập bằng Google' }))

    expect(screen.getByText(
      'Đăng nhập Google chưa được cấu hình. Hãy thêm VITE_GOOGLE_CLIENT_ID vào frontend/.env.local rồi khởi động lại frontend.',
    )).toBeInTheDocument()
  })

  it('returns to the complete booking URL after login', async () => {
    const user = userEvent.setup()
    const login = vi.fn().mockResolvedValue(customer)
    mockedUseAuth.mockReturnValue(authValue({ login }))

    render(
      <MemoryRouter initialEntries={[{
        pathname: '/login',
        state: {
          from: {
            pathname: '/booking',
            search: '?stadiumId=10&fieldId=21&date=2099-08-01',
          },
        },
      }]}>
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/booking" element={<BookingDestination />} />
        </Routes>
      </MemoryRouter>,
    )

    await user.type(screen.getByLabelText('Email *'), 'customer@example.com')
    await user.type(screen.getByLabelText('Mật khẩu *'), 'StrongPass123')
    await user.click(screen.getByRole('button', { name: 'Đăng nhập' }))

    expect(await screen.findByTestId('booking-destination')).toHaveTextContent(
      '/booking?stadiumId=10&fieldId=21&date=2099-08-01',
    )
  })

  it('explains that login is required for stadium search and returns there after login', async () => {
    const user = userEvent.setup()
    const login = vi.fn().mockResolvedValue(customer)
    mockedUseAuth.mockReturnValue(authValue({ login }))

    render(
      <MemoryRouter initialEntries={[{
        pathname: '/login',
        state: {
          from: {
            pathname: '/fields',
            search: '?city=Da%20Nang',
          },
          loginReason: 'stadium-search',
        },
      }]}>
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/fields" element={<BookingDestination />} />
        </Routes>
      </MemoryRouter>,
    )

    expect(screen.getByRole('status')).toHaveTextContent(
      'Vui lòng đăng nhập để có thể tìm sân.',
    )

    await user.type(screen.getByLabelText('Email *'), 'customer@example.com')
    await user.type(screen.getByLabelText('Mật khẩu *'), 'StrongPass123')
    await user.click(screen.getByRole('button', { name: 'Đăng nhập' }))

    expect(await screen.findByTestId('booking-destination')).toHaveTextContent(
      '/fields?city=Da%20Nang',
    )
  })
})
