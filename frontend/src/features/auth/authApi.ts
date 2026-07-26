import { apiClient } from '../../api/apiClient'
import type {
  AuthResponse,
  ForgotPasswordRequest,
  GoogleLoginRequest,
  LoginRequest,
  MessageResponse,
  RefreshTokenRequest,
  RegisterRequest,
  ResetPasswordRequest,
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

export async function loginWithGoogle(request: GoogleLoginRequest): Promise<AuthResponse> {
  const response = await apiClient.post<AuthResponse>(
    '/api/auth/google',
    request,
    publicAuthRequest,
  )
  return response.data
}

export async function forgotPassword(request: ForgotPasswordRequest): Promise<MessageResponse> {
  const response = await apiClient.post<MessageResponse>(
    '/api/auth/forgot-password',
    request,
    publicAuthRequest,
  )
  return response.data
}

export async function resetPassword(request: ResetPasswordRequest): Promise<void> {
  await apiClient.post(
    '/api/auth/reset-password',
    request,
    publicAuthRequest,
  )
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
