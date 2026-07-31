import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, useLocation } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { apiClient } from '../api/apiClient'
import { navigationByRole } from '../config/navigation'
import type { AuthContextValue } from '../features/auth/authContext'
import { useAuth } from '../features/auth/useAuth'
import { AppRoutes } from './AppRoutes'

vi.mock('../features/auth/useAuth', () => ({
  useAuth: vi.fn(),
}))

const mockedUseAuth = vi.mocked(useAuth)

function LocationProbe() {
  const location = useLocation()
  return <span data-testid="current-location">{location.pathname}{location.search}</span>
}

describe('AppRoutes stadium search access', () => {
  beforeEach(() => {
    mockedUseAuth.mockReturnValue({
      user: null,
      accessToken: null,
      isAuthenticated: false,
      isLoading: false,
      login: vi.fn(),
      logout: vi.fn(),
    } satisfies AuthContextValue)
  })

  afterEach(() => {
    vi.restoreAllMocks()
  })

  it('redirects the home search CTA to login with a notice before starting a search', async () => {
    const user = userEvent.setup()
    const getSpy = vi.spyOn(apiClient, 'get').mockResolvedValue({
      data: {
        status: 'UP',
        service: 'football-booking-api',
        timestamp: '2026-07-28T00:00:00Z',
      },
    })
    const queryClient = new QueryClient({
      defaultOptions: {
        queries: {
          retry: false,
        },
      },
    })

    render(
      <MemoryRouter initialEntries={['/']}>
        <QueryClientProvider client={queryClient}>
          <AppRoutes />
          <LocationProbe />
        </QueryClientProvider>
      </MemoryRouter>,
    )

    await user.click(screen.getByRole('link', { name: 'Tìm sân ngay' }))

    expect(await screen.findByRole('heading', { name: 'Đăng nhập' })).toBeInTheDocument()
    expect(screen.getByRole('status')).toHaveTextContent(
      'Vui lòng đăng nhập để có thể tìm sân.',
    )
    expect(screen.getByTestId('current-location')).toHaveTextContent('/login')
    expect(getSpy).not.toHaveBeenCalledWith('/api/stadiums', expect.anything())
  })

  it('does not expose the removed hourly pricing route', async () => {
    vi.spyOn(apiClient, 'get').mockResolvedValue({
      data: {
        status: 'UP',
        service: 'football-booking-api',
        timestamp: '2026-07-30T00:00:00Z',
      },
    })
    const queryClient = new QueryClient({
      defaultOptions: { queries: { retry: false } },
    })

    render(
      <MemoryRouter initialEntries={['/owner/pricing-hours']}>
        <QueryClientProvider client={queryClient}>
          <AppRoutes />
          <LocationProbe />
        </QueryClientProvider>
      </MemoryRouter>,
    )

    await waitFor(() => {
      expect(screen.getByTestId('current-location')).toHaveTextContent(/^\/$/)
    })
    expect(navigationByRole.owner).toContainEqual({
      label: 'Giờ & lịch ca',
      to: '/owner/schedules',
    })
    expect(navigationByRole.owner).not.toEqual(
      expect.arrayContaining([
        expect.objectContaining({ to: '/owner/pricing-hours' }),
      ]),
    )
  })
})
