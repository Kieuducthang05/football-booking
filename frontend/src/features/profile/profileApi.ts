import { apiClient } from '../../api/apiClient'
import type {
  ChangePasswordRequest,
  Profile,
  UpdateProfileRequest,
  UploadedAvatar,
} from './types'

export async function getProfile() {
  const response = await apiClient.get<Profile>('/api/users/me')

  return response.data
}

export async function updateProfile(request: UpdateProfileRequest) {
  const response = await apiClient.patch<Profile>('/api/users/me', request)

  return response.data
}

export async function uploadAvatar(file: File) {
  const formData = new FormData()
  formData.append('file', file)

  const response = await apiClient.post<UploadedAvatar>('/api/files', formData, {
    params: { purpose: 'AVATAR' },
    headers: { 'Content-Type': 'multipart/form-data' },
  })

  return response.data
}

export async function deleteTemporaryAvatar(fileId: number) {
  await apiClient.delete(`/api/files/${fileId}`)
}

export async function changePassword(request: ChangePasswordRequest) {
  await apiClient.patch('/api/users/me/password', request)
}
