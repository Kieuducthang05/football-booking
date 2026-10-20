import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, fireEvent, render, screen } from '@testing-library/react'
import { StrictMode, useState } from 'react'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import * as authApi from './authApi'
import { AuthProvider } from './AuthProvider'
import { readAuthTokens, writeAuthTokens } from './authStorage'
import type { AuthResponse, UserResponse } from './types'
import type { AuthContextValue } from './authContext'
import { refreshAccessTokenOnce } from '../../api/apiClient'
import { useAuth } from './useAuth'
import { PostComposer } from '../community/components/PostComposer'

vi.mock('./authApi', () => ({
  getCurrentUser: vi.fn(),
  login: vi.fn(),
  loginWithGoogle: vi.fn(),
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
  currentAuth = useAuth()
  const { isAuthenticated, isLoading, user } = currentAuth
  const [privateDraft, setPrivateDraft] = useState('')

  if (isLoading) {
    return <span>Loading</span>
  }

  return <><span>{isAuthenticated ? user?.email : 'Anonymous'}</span>
    <button onClick={() => setPrivateDraft('private-draft')}>Draft</button><span>{privateDraft}</span>
    {isAuthenticated && <PostComposer />}</>
}

let currentAuth: AuthContextValue
const otherUser = { ...customer, id: 2, email: 'other@example.com' }
function authResponse(user = customer, token = 'fresh'): AuthResponse {
  return { user, accessToken: `${token}-access`, refreshToken: `${token}-refresh`, tokenType: 'Bearer', expiresIn: 900 }
}
function deferred<T>() {
  let resolve!: (value: T) => void
  let reject!: (reason: Error) => void
  const promise = new Promise<T>((done, fail) => { resolve = done; reject = fail })
  return { promise, resolve, reject }
}
function renderAuth(strict = false) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const tree = <QueryClientProvider client={client}><AuthProvider><AuthStateProbe /></AuthProvider></QueryClientProvider>
  render(strict ? <StrictMode>{tree}</StrictMode> : tree)
  return client
}
async function restoreCustomer() {
  writeAuthTokens({ accessToken: 'stored-access', refreshToken: 'stored-refresh' })
  vi.mocked(authApi.getCurrentUser).mockResolvedValue(customer)
  const client = renderAuth()
  await screen.findByText(customer.email)
  return client
}
async function loginOther() {
  vi.mocked(authApi.login).mockResolvedValue(authResponse(otherUser, 'other'))
  await act(() => currentAuth.login({ email: otherUser.email, password: 'test-password' }))
}

describe('AuthProvider', () => {
  beforeEach(() => {
    vi.resetAllMocks()
  })

  it('removes persisted community drafts before another account opens the composer', async () => {
    await restoreCustomer()
    fireEvent.change(screen.getByRole('textbox'), { target: { value: 'private draft from A' } })
    expect(sessionStorage.getItem('community:post-draft')).toBe('private draft from A')
    sessionStorage.setItem('unrelated-setting', 'keep')
    const pending = deferred<void>()
    vi.mocked(authApi.logout).mockReturnValue(pending.promise)
    let logout!: Promise<void>
    act(() => { logout = currentAuth.logout() })
    expect(sessionStorage.getItem('community:post-draft')).toBeNull()
    await loginOther()
    expect(screen.getByRole('textbox')).toHaveValue('')
    expect(sessionStorage.getItem('unrelated-setting')).toBe('keep')
    await act(async () => { pending.resolve(); await logout })
  })

  it('preserves the persisted community draft during token rotation', async () => {
    await restoreCustomer()
    fireEvent.change(screen.getByRole('textbox'), { target: { value: 'own draft' } })
    vi.mocked(authApi.refreshToken).mockResolvedValue(authResponse())
    await act(async () => { await refreshAccessTokenOnce() })
    expect(sessionStorage.getItem('community:post-draft')).toBe('own draft')
    expect(screen.getByRole('textbox')).toHaveValue('own draft')
  })

  it.each(['password', 'google'])('clears persisted drafts on direct %s account switching', async (method) => {
    await restoreCustomer()
    fireEvent.change(screen.getByRole('textbox'), { target: { value: 'A only' } })
    if (method === 'password') {
      await loginOther()
    } else {
      vi.mocked(authApi.loginWithGoogle).mockResolvedValue(authResponse(otherUser, 'google'))
      await act(() => currentAuth.loginWithGoogle!('credential'))
    }
    expect(screen.getByRole('textbox')).toHaveValue('')
    expect(sessionStorage.getItem('community:post-draft')).toBeNull()
  })

  it('restores a persisted tab session through /api/auth/me after reload', async () => {
    writeAuthTokens({ accessToken: 'stored-access', refreshToken: 'stored-refresh' })
    vi.mocked(authApi.getCurrentUser).mockResolvedValue(customer)

    renderAuth()

    expect(screen.getByText('Loading')).toBeInTheDocument()
    expect(await screen.findByText('customer@example.com')).toBeInTheDocument()
    expect(authApi.getCurrentUser).toHaveBeenCalledOnce()
    expect(readAuthTokens()).toEqual({
      accessToken: 'stored-access',
      refreshToken: 'stored-refresh',
    })
  })

  it('does not restore a session from a refresh completed after logout', async () => {
    await restoreCustomer()
    const refresh = deferred<AuthResponse>()
    vi.mocked(authApi.refreshToken).mockReturnValue(refresh.promise)
    const pending = refreshAccessTokenOnce()
    await act(() => currentAuth.logout())
    await act(async () => { refresh.resolve(authResponse()); expect(await pending).toBeNull() })
    expect(screen.getByText('Anonymous')).toBeInTheDocument()
    expect(readAuthTokens()).toBeNull()
  })

  it.each(['success', 'failure'])('ignores an old refresh %s after another account logs in', async (result) => {
    await restoreCustomer()
    const refresh = deferred<AuthResponse>()
    vi.mocked(authApi.refreshToken).mockReturnValue(refresh.promise)
    const pending = refreshAccessTokenOnce()
    await loginOther()
    await act(async () => {
      if (result === 'success') refresh.resolve(authResponse())
      else refresh.reject(new Error('Old refresh rejected'))
      expect(await pending).toBeNull()
    })
    expect(screen.getByText(otherUser.email)).toBeInTheDocument()
    expect(readAuthTokens()?.accessToken).toBe('other-access')
  })

  it.each(['password', 'google'])('ignores delayed %s login after logout', async (method) => {
    renderAuth()
    const response = deferred<AuthResponse>()
    vi.mocked(authApi.login).mockReturnValue(response.promise)
    vi.mocked(authApi.loginWithGoogle).mockReturnValue(response.promise)
    const pending = method === 'password'
      ? currentAuth.login({ email: customer.email, password: 'test-password' })
      : currentAuth.loginWithGoogle!('google-test-credential')
    const rejected = expect(pending).rejects.toThrow('Phiên đăng nhập đã thay đổi.')
    await act(() => currentAuth.logout())
    await act(async () => { response.resolve(authResponse()); await rejected })
    expect(readAuthTokens()).toBeNull()
    expect(screen.getByText('Anonymous')).toBeInTheDocument()
  })

  it('ignores stale restore and profile responses after switching accounts', async () => {
    writeAuthTokens({ accessToken: 'stored-access', refreshToken: 'stored-refresh' })
    const restore = deferred<UserResponse>()
    const profile = deferred<UserResponse>()
    vi.mocked(authApi.getCurrentUser).mockReturnValueOnce(restore.promise).mockReturnValueOnce(profile.promise)
    renderAuth()
    const pendingProfile = currentAuth.refreshUser!()
    const rejected = expect(pendingProfile).rejects.toThrow('Phiên đăng nhập đã thay đổi.')
    await loginOther()
    await act(async () => { restore.resolve(customer); profile.resolve(customer); await rejected })
    expect(screen.getByText(otherUser.email)).toBeInTheDocument()
  })

  it('clears cached queries, mutations and local drafts immediately, even when logout is pending', async () => {
    const client = await restoreCustomer()
    client.setQueryData(['bookings'], { secret: 'customer-booking' })
    client.getMutationCache().build(client, { mutationKey: ['private-upload'] }, { data: 'private-url', status: 'success', variables: undefined, context: undefined, error: null, failureCount: 0, failureReason: null, isPaused: false, submittedAt: 0 })
    const queryResult = deferred<string>()
    const pendingQuery = client.fetchQuery({ queryKey: ['admin-data'], queryFn: () => queryResult.promise }).catch(() => undefined)
    act(() => screen.getByText('Draft').click())
    expect(screen.getByText('private-draft')).toBeInTheDocument()
    const logout = deferred<void>()
    vi.mocked(authApi.logout).mockReturnValue(logout.promise)
    let pendingLogout!: Promise<void>
    act(() => { pendingLogout = currentAuth.logout() })
    expect(screen.getByText('Anonymous')).toBeInTheDocument()
    expect(screen.queryByText('private-draft')).not.toBeInTheDocument()
    expect(readAuthTokens()).toBeNull()
    expect(client.getQueryCache().getAll()).toHaveLength(0)
    expect(client.getMutationCache().getAll()).toHaveLength(0)
    await loginOther()
    await act(async () => { logout.resolve(); queryResult.resolve('old-secret'); await pendingLogout; await pendingQuery })
    expect(screen.getByText(otherUser.email)).toBeInTheDocument()
    expect(client.getQueryData(['admin-data'])).toBeUndefined()
  })

  it('keeps cache and local state during ordinary token rotation', async () => {
    const client = await restoreCustomer()
    client.setQueryData(['bookings'], 'own-booking')
    act(() => screen.getByText('Draft').click())
    vi.mocked(authApi.refreshToken).mockResolvedValue(authResponse())
    await act(async () => { expect(await refreshAccessTokenOnce()).toBe('fresh-access') })
    expect(client.getQueryData(['bookings'])).toBe('own-booking')
    expect(screen.getByText('private-draft')).toBeInTheDocument()
  })

  it('restores the session in StrictMode without accepting the discarded setup response', async () => {
    writeAuthTokens({ accessToken: 'stored-access', refreshToken: 'stored-refresh' })
    const discarded = deferred<UserResponse>()
    vi.mocked(authApi.getCurrentUser).mockReturnValueOnce(discarded.promise).mockResolvedValueOnce(customer)
    renderAuth(true)
    await screen.findByText(customer.email)
    await act(async () => { discarded.resolve(otherUser) })
    expect(screen.queryByText(otherUser.email)).not.toBeInTheDocument()
  })
})
