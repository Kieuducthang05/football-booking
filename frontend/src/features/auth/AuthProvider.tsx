import { useCallback, useEffect, useMemo, useRef, useState, type PropsWithChildren } from 'react'

import {
  setAccessTokenProvider,
  setAccessTokenRefreshHandler,
  setUnauthorizedHandler,
} from '../../api/apiClient'
import * as authApi from './authApi'
import { AuthContext, type AuthContextValue } from './authContext'
import { clearAuthTokens, readAuthTokens, writeAuthTokens } from './authStorage'
import type { AuthResponse, LoginRequest, UserResponse } from './types'

export function AuthProvider({ children }: PropsWithChildren) {
  const initialTokens = useRef(readAuthTokens())
  const accessTokenRef = useRef<string | null>(initialTokens.current?.accessToken ?? null)
  const refreshTokenRef = useRef<string | null>(initialTokens.current?.refreshToken ?? null)
  const [accessToken, setAccessToken] = useState<string | null>(accessTokenRef.current)
  const [user, setUser] = useState<UserResponse | null>(null)
  const [isLoading, setIsLoading] = useState(true)

  const clearSession = useCallback(() => {
    accessTokenRef.current = null
    refreshTokenRef.current = null
    setAccessToken(null)
    setUser(null)
    clearAuthTokens()
  }, [])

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
    const currentRefreshToken = refreshTokenRef.current

    if (!currentRefreshToken) {
      clearSession()
      return null
    }

    try {
      const response = await authApi.refreshToken(currentRefreshToken)
      applyAuthResponse(response)
      return response.accessToken
    } catch {
      clearSession()
      return null
    }
  }, [applyAuthResponse, clearSession])

  useEffect(() => {
    let cancelled = false

    setAccessTokenProvider(() => accessTokenRef.current)
    setAccessTokenRefreshHandler(refreshSession)
    setUnauthorizedHandler(clearSession)

    async function restoreSession() {
      if (!accessTokenRef.current || !refreshTokenRef.current) {
        if (!cancelled) {
          clearSession()
          setIsLoading(false)
        }
        return
      }

      try {
        const currentUser = await authApi.getCurrentUser()
        if (!cancelled) {
          setUser(currentUser)
        }
      } catch {
        if (!cancelled) {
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
      setAccessTokenProvider(() => null)
      setAccessTokenRefreshHandler(async () => null)
      setUnauthorizedHandler(() => undefined)
    }
  }, [clearSession, refreshSession])

  const login = useCallback(async (request: LoginRequest) => {
    const response = await authApi.login(request)
    applyAuthResponse(response)
    return response.user
  }, [applyAuthResponse])

  const loginWithGoogle = useCallback(async (credential: string) => {
    const response = await authApi.loginWithGoogle({ credential })
    applyAuthResponse(response)
    return response.user
  }, [applyAuthResponse])

  const logout = useCallback(async () => {
    const currentRefreshToken = refreshTokenRef.current

    try {
      if (currentRefreshToken) {
        await authApi.logout(currentRefreshToken)
      }
    } catch {
      // A local logout must still succeed when the server cannot be reached.
    } finally {
      clearSession()
    }
  }, [clearSession])

  const syncUser = useCallback((updatedUser: UserResponse) => {
    setUser((currentUser) => (
      currentUser?.id === updatedUser.id ? updatedUser : currentUser
    ))
  }, [])

  const refreshUser = useCallback(async () => {
    const currentUser = await authApi.getCurrentUser()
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

  return <AuthContext.Provider value={contextValue}>{children}</AuthContext.Provider>
}
