import { render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import type { AuthContextValue } from '../features/auth/authContext'
import type { UserResponse, UserRole } from '../features/auth/types'
import { useAuth } from '../features/auth/useAuth'
import { ProtectedRoute } from './ProtectedRoute'
import { RoleRoute } from './RoleRoute'

vi.mock('../features/auth/useAuth', () => ({
  useAuth: vi.fn(),
}))

const mockedUseAuth = vi.mocked(useAuth)

function userWithRole(role: UserRole): UserResponse {
  return {
    id: 1,
    email: `${role.toLowerCase()}@example.com`,
    fullName: 'Test User',
    phone: null,
    role,
    status: 'ACTIVE',
    createdAt: '2026-07-23T00:00:00Z',
  }
}

function authValue(role?: UserRole): AuthContextValue {
  const user = role ? userWithRole(role) : null
  return {
    user,
    accessToken: user ? 'access-token' : null,
    isAuthenticated: Boolean(user),
    isLoading: false,
    login: vi.fn(),
    logout: vi.fn(),
  }
}

function LoginDestination() {
  const location = useLocation()
  const state = location.state as { loginReason?: string } | null

  return (
    <div>
      <span>Login page</span>
      {state?.loginReason && <span>{state.loginReason}</span>}
    </div>
  )
}

function renderProtectedRoute(
  path = '/private',
  loginReason?: 'stadium-search',
) {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <Routes>
        <Route path="/login" element={<LoginDestination />} />
        <Route element={<ProtectedRoute loginReason={loginReason} />}>
          <Route path="/private" element={<div>Private page</div>} />
          <Route path="/fields" element={<div>Stadium search page</div>} />
        </Route>
      </Routes>
    </MemoryRouter>,
  )
}

function renderRoleRoute(role: UserRole, path: '/owner' | '/admin') {
  mockedUseAuth.mockReturnValue(authValue(role))
  return render(
    <MemoryRouter initialEntries={[path]}>
      <Routes>
        <Route path="/forbidden" element={<div>Forbidden page</div>} />
        <Route element={<RoleRoute allowedRoles={['OWNER']} />}>
          <Route path="/owner" element={<div>Owner page</div>} />
        </Route>
        <Route element={<RoleRoute allowedRoles={['ADMIN']} />}>
          <Route path="/admin" element={<div>Admin page</div>} />
        </Route>
      </Routes>
    </MemoryRouter>,
  )
}

describe('route guards', () => {
  beforeEach(() => {
    mockedUseAuth.mockReturnValue(authValue())
  })

  it('redirects an unauthenticated visitor to login', () => {
    renderProtectedRoute()

    expect(screen.getByText('Login page')).toBeInTheDocument()
    expect(screen.queryByText('Private page')).not.toBeInTheDocument()
  })

  it('preserves the stadium-search reason when login is required', () => {
    renderProtectedRoute('/fields', 'stadium-search')

    expect(screen.getByText('Login page')).toBeInTheDocument()
    expect(screen.getByText('stadium-search')).toBeInTheDocument()
    expect(screen.queryByText('Stadium search page')).not.toBeInTheDocument()
  })

  it('allows an authenticated visitor through a protected route', () => {
    mockedUseAuth.mockReturnValue(authValue('CUSTOMER'))
    renderProtectedRoute()

    expect(screen.getByText('Private page')).toBeInTheDocument()
  })

  it('prevents a customer from opening the owner route', () => {
    renderRoleRoute('CUSTOMER', '/owner')

    expect(screen.getByText('Forbidden page')).toBeInTheDocument()
    expect(screen.queryByText('Owner page')).not.toBeInTheDocument()
  })

  it('allows an owner to open the owner route', () => {
    renderRoleRoute('OWNER', '/owner')

    expect(screen.getByText('Owner page')).toBeInTheDocument()
  })

  it('prevents owner staff from opening the owner route', () => {
    renderRoleRoute('OWNER_STAFF', '/owner')

    expect(screen.getByText('Forbidden page')).toBeInTheDocument()
    expect(screen.queryByText('Owner page')).not.toBeInTheDocument()
  })

  it('prevents an owner from opening the admin route', () => {
    renderRoleRoute('OWNER', '/admin')

    expect(screen.getByText('Forbidden page')).toBeInTheDocument()
    expect(screen.queryByText('Admin page')).not.toBeInTheDocument()
  })

  it('allows an admin to open the admin route', () => {
    renderRoleRoute('ADMIN', '/admin')

    expect(screen.getByText('Admin page')).toBeInTheDocument()
  })
})
