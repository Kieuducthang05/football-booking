export type UserRole = 'CUSTOMER' | 'OWNER' | 'OWNER_STAFF' | 'ADMIN'

export type UserStatus = 'ACTIVE' | 'BLOCKED' | 'DELETED'

export interface RegisterRequest {
  email: string
  password: string
  fullName: string
  phone?: string
}

export interface LoginRequest {
  email: string
  password: string
}

export interface GoogleLoginRequest {
  credential: string
}

export interface ForgotPasswordRequest {
  email: string
}

export interface ResetPasswordRequest {
  email: string
  code: string
  newPassword: string
}

export interface MessageResponse {
  message: string
}

export interface RefreshTokenRequest {
  refreshToken: string
}

export interface UserResponse {
  id: number
  email: string
  fullName: string
  phone: string | null
  role: UserRole
  status: UserStatus
  createdAt: string
}

export interface AuthResponse {
  accessToken: string
  refreshToken: string
  tokenType: string
  expiresIn: number
  user: UserResponse
}
