import { useQueryClient } from '@tanstack/react-query'
import { Fragment, useCallback, useEffect, useMemo, useRef, useState, type PropsWithChildren } from 'react'

import {
  setAccessTokenProvider,
  setAccessTokenRefreshHandler,
  setUnauthorizedHandler,
  advanceAuthSession,
  getAuthSessionGeneration,
} from '../../api/apiClient'
import * as authApi from './authApi'
import { AuthContext, type AuthContextValue } from './authContext'
import { clearAuthTokens, readAuthTokens, writeAuthTokens } from './authStorage'
import type { AuthResponse, LoginRequest, UserResponse } from './types'

export function AuthProvider({ children }: PropsWithChildren) {
  const queryClient = useQueryClient()
  const initialTokens = useRef(readAuthTokens())
  const accessTokenRef = useRef<string | null>(initialTokens.current?.accessToken ?? null)
  const refreshTokenRef = useRef<string | null>(initialTokens.current?.refreshToken ?? null)
  const [accessToken, setAccessToken] = useState<string | null>(accessTokenRef.current)
  const [user, setUser] = useState<UserResponse | null>(null)
  const [isLoading, setIsLoading] = useState(true)
  const [sessionKey, setSessionKey] = useState(0)

  const clearSession = useCallback(() => {
    advanceAuthSession()
    accessTokenRef.current = null
    refreshTokenRef.current = null
    setAccessToken(null)
    setUser(null)
    clearAuthTokens()
    queryClient.clear()
    setSessionKey((key) => key + 1)
    setIsLoading(false)
  }, [queryClient])

  const applyAuthResponse = useCallback((response: AuthResponse) => {
    accessTokenRef.current = response.accessToken
    refreshTokenRef.current = response.refreshToken
    setAccessToken(response.accessToken)
    setUser(response.user)
    writeAuthTokens({
      accessToken: response.accessToken,
      refreshToken: response.refreshToken,
    })
  }, [])

  const refreshSession = useCallback(async () => {
    const generation = getAuthSessionGeneration()
    const currentRefreshToken = refreshTokenRef.current

    if (!currentRefreshToken) {
      clearSession()
      return null
    }

    try {
      const response = await authApi.refreshToken(currentRefreshToken)
      if (generation !== getAuthSessionGeneration()) return null
      applyAuthResponse(response)
      return response.accessToken
    } catch {
      if (generation === getAuthSessionGeneration()) clearSession()
      return null
    }
  }, [applyAuthResponse, clearSession])

  useEffect(() => {
    let cancelled = false
    setSessionKey((key) => key + 1)

    setAccessTokenProvider(() => accessTokenRef.current)
    setAccessTokenRefreshHandler(refreshSession)
    setUnauthorizedHandler(clearSession)

    async function restoreSession() {
      const generation = getAuthSessionGeneration()
      if (!accessTokenRef.current || !refreshTokenRef.current) {
        if (!cancelled && generation === getAuthSessionGeneration()) {
          clearSession()
          setIsLoading(false)
        }
        return
      }

      try {
        const currentUser = await authApi.getCurrentUser()
        if (!cancelled && generation === getAuthSessionGeneration()) {
          setUser(currentUser)
        }
      } catch {
        if (!cancelled && generation === getAuthSessionGeneration()) {
          clearSession()
        }
      } finally {
        if (!cancelled) {
          setIsLoading(false)
        }
      }
    }

    void restoreSession()

    return () => {
      cancelled = true
      advanceAuthSession()
      setAccessTokenProvider(() => null)
      setAccessTokenRefreshHandler(async () => null)
      setUnauthorizedHandler(() => undefined)
    }
  }, [clearSession, refreshSession])

  const login = useCallback(async (request: LoginRequest) => {
    const generation = advanceAuthSession()
    const response = await authApi.login(request)
    if (generation !== getAuthSessionGeneration()) throw new Error('Phiên đăng nhập đã thay đổi.')
    clearSession()
    applyAuthResponse(response)
    return response.user
  }, [applyAuthResponse, clearSession])

  const loginWithGoogle = useCallback(async (credential: string) => {
    const generation = advanceAuthSession()
    const response = await authApi.loginWithGoogle({ credential })
    if (generation !== getAuthSessionGeneration()) throw new Error('Phiên đăng nhập đã thay đổi.')
    clearSession()
    applyAuthResponse(response)
    return response.user
  }, [applyAuthResponse, clearSession])

  const logout = useCallback(async () => {
    const currentRefreshToken = refreshTokenRef.current
    // Dispatch with the current token before clearing it, but never wait to clear local data.
    const revoke = currentRefreshToken ? authApi.logout(currentRefreshToken) : Promise.resolve()
    clearSession()

    try {
      await revoke
    } catch {
      // A local logout must still succeed when the server cannot be reached.
    }
  }, [clearSession])

  const syncUser = useCallback((updatedUser: UserResponse) => {
    setUser((currentUser) => (
      currentUser?.id === updatedUser.id ? updatedUser : currentUser
    ))
  }, [])

  const refreshUser = useCallback(async () => {
    const generation = getAuthSessionGeneration()
    const currentUser = await authApi.getCurrentUser()
    if (generation !== getAuthSessionGeneration()) throw new Error('Phiên đăng nhập đã thay đổi.')
    setUser(currentUser)
    return currentUser
  }, [])

  const contextValue = useMemo<AuthContextValue>(() => ({
    user,
    accessToken,
    isAuthenticated: Boolean(user && accessToken),
    isLoading,
    login,
    loginWithGoogle,
    logout,
    syncUser,
    refreshUser,
  }), [accessToken, isLoading, login, loginWithGoogle, logout, refreshUser, syncUser, user])

  return (
    <AuthContext.Provider value={contextValue}>
      <Fragment key={sessionKey}>{children}</Fragment>
    </AuthContext.Provider>
  )
}
