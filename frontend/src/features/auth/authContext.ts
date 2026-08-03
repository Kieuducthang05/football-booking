import { createContext } from 'react'

import type { LoginRequest, UserResponse } from './types'

export interface AuthContextValue {
  user: UserResponse | null
  accessToken: string | null
  isAuthenticated: boolean
  isLoading: boolean
  login: (request: LoginRequest) => Promise<UserResponse>
  loginWithGoogle?: (credential: string) => Promise<UserResponse>
  logout: () => Promise<void>
  syncUser?: (user: UserResponse) => void
  refreshUser?: () => Promise<UserResponse>
}

export const AuthContext = createContext<AuthContextValue | null>(null)
