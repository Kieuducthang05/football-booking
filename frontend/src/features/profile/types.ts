import type { UserRole, UserStatus } from '../auth'

export interface Profile {
  id: number
  email: string
  fullName: string
  phone: string | null
  avatarUrl: string | null
  role: UserRole
  status: UserStatus
  createdAt: string
  updatedAt: string
}

export interface UpdateProfileRequest {
  fullName: string
  phone: string | null
  avatarUrl: string | null
}

export interface ChangePasswordRequest {
  currentPassword: string
  newPassword: string
}
