import { render, screen } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import * as authApi from './authApi'
import { AuthProvider } from './AuthProvider'
import { readAuthTokens, writeAuthTokens } from './authStorage'
import type { UserResponse } from './types'
import { useAuth } from './useAuth'

vi.mock('./authApi', () => ({
  getCurrentUser: vi.fn(),
  login: vi.fn(),
  logout: vi.fn(),
  refreshToken: vi.fn(),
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

function AuthStateProbe() {
  const { isAuthenticated, isLoading, user } = useAuth()

  if (isLoading) {
    return <span>Loading</span>
  }

  return <span>{isAuthenticated ? user?.email : 'Anonymous'}</span>
}

describe('AuthProvider', () => {
  beforeEach(() => {
    vi.mocked(authApi.getCurrentUser).mockReset()
    vi.mocked(authApi.refreshToken).mockReset()
  })

  it('restores a persisted tab session through /api/auth/me after reload', async () => {
    writeAuthTokens({ accessToken: 'stored-access', refreshToken: 'stored-refresh' })
    vi.mocked(authApi.getCurrentUser).mockResolvedValue(customer)

    render(
      <AuthProvider>
        <AuthStateProbe />
      </AuthProvider>,
    )

    expect(screen.getByText('Loading')).toBeInTheDocument()
    expect(await screen.findByText('customer@example.com')).toBeInTheDocument()
    expect(authApi.getCurrentUser).toHaveBeenCalledOnce()
    expect(readAuthTokens()).toEqual({
      accessToken: 'stored-access',
      refreshToken: 'stored-refresh',
    })
  })
})
