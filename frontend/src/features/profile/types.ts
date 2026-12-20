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
  fullName?: string
  phone?: string | null
  avatarUrl?: string | null
  avatarFileId?: number
}

export interface UploadedAvatar {
  id: number
  purpose: 'AVATAR'
  status: 'TEMPORARY'
  originalFileName: string
  contentType: string
  fileSize: number
  contentUrl: string
}

export interface ChangePasswordRequest {
  currentPassword: string
  newPassword: string
}
