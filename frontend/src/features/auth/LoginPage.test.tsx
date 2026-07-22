import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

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
    logout: vi.fn().mockResolvedValue(undefined),
    ...overrides,
  }
}

describe('LoginPage', () => {
  beforeEach(() => {
    mockedUseAuth.mockReturnValue(authValue())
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
})
