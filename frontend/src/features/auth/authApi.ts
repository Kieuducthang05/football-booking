import { apiClient } from '../../api/apiClient'
import type {
  AuthResponse,
  LoginRequest,
  RefreshTokenRequest,
  RegisterRequest,
  UserResponse,
} from './types'

const publicAuthRequest = { skipAuthRefresh: true } as const

export async function register(request: RegisterRequest): Promise<UserResponse> {
  const response = await apiClient.post<UserResponse>(
    '/api/auth/register',
    request,
    publicAuthRequest,
  )
  return response.data
}

export async function login(request: LoginRequest): Promise<AuthResponse> {
  const response = await apiClient.post<AuthResponse>(
    '/api/auth/login',
    request,
    publicAuthRequest,
  )
  return response.data
}

export async function getCurrentUser(): Promise<UserResponse> {
  const response = await apiClient.get<UserResponse>('/api/auth/me')
  return response.data
}

export async function refreshToken(refreshTokenValue: string): Promise<AuthResponse> {
  const request: RefreshTokenRequest = { refreshToken: refreshTokenValue }
  const response = await apiClient.post<AuthResponse>(
    '/api/auth/refresh-token',
    request,
    publicAuthRequest,
  )
  return response.data
}

export async function logout(refreshTokenValue: string): Promise<void> {
  const request: RefreshTokenRequest = { refreshToken: refreshTokenValue }
  await apiClient.post('/api/auth/logout', request, publicAuthRequest)
}
