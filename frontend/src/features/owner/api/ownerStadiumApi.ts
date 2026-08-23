import { apiClient } from '../../../api/apiClient'
import type {
  OwnerField,
  OwnerFieldStatus,
  OwnerStadium,
  OwnerStadiumStatus,
  UpdateOwnerStadiumRequest,
  UpsertOwnerFieldRequest,
} from '../types/ownerStadium'

export async function getOwnerStadiums() {
  const response = await apiClient.get<OwnerStadium[]>('/api/owner/stadiums')
  return response.data
}

export async function getOwnerStadium(stadiumId: number) {
  const response = await apiClient.get<OwnerStadium>(
    `/api/owner/stadiums/${stadiumId}`,
  )
  return response.data
}

export async function updateOwnerStadium(
  stadiumId: number,
  payload: UpdateOwnerStadiumRequest,
) {
  const response = await apiClient.put<OwnerStadium>(
    `/api/owner/stadiums/${stadiumId}`,
    payload,
  )
  return response.data
}

export async function replaceOwnerStadiumCoverImage(
  stadiumId: number,
  image: File,
) {
  const formData = new FormData()
  formData.append('image', image)
  const response = await apiClient.put<OwnerStadium>(
    `/api/owner/stadiums/${stadiumId}/cover-image`,
    formData,
    { headers: { 'Content-Type': 'multipart/form-data' } },
  )
  return response.data
}

export async function removeOwnerStadiumCoverImage(stadiumId: number) {
  await apiClient.delete(`/api/owner/stadiums/${stadiumId}/cover-image`)
}

export async function replaceOwnerStadiumDiagram(
  stadiumId: number,
  image: File,
) {
  const formData = new FormData()
  formData.append('image', image)
  const response = await apiClient.put<OwnerStadium>(
    `/api/owner/stadiums/${stadiumId}/diagram`,
    formData,
    { headers: { 'Content-Type': 'multipart/form-data' } },
  )
  return response.data
}

export async function removeOwnerStadiumDiagram(stadiumId: number) {
  await apiClient.delete(`/api/owner/stadiums/${stadiumId}/diagram`)
}

export async function changeOwnerStadiumStatus(
  stadiumId: number,
  status: OwnerStadiumStatus,
) {
  const response = await apiClient.patch<OwnerStadium>(
    `/api/owner/stadiums/${stadiumId}/status`,
    { status },
  )
  return response.data
}

export async function deactivateOwnerStadium(stadiumId: number) {
  await apiClient.delete(`/api/owner/stadiums/${stadiumId}`)
}

export async function getOwnerFields(stadiumId: number) {
  const response = await apiClient.get<OwnerField[]>(
    `/api/owner/stadiums/${stadiumId}/fields`,
  )
  return response.data
}

export async function createOwnerField(
  stadiumId: number,
  payload: UpsertOwnerFieldRequest,
) {
  const response = await apiClient.post<OwnerField>(
    `/api/owner/stadiums/${stadiumId}/fields`,
    payload,
  )
  return response.data
}

export async function updateOwnerField(
  fieldId: number,
  payload: UpsertOwnerFieldRequest,
) {
  const response = await apiClient.put<OwnerField>(
    `/api/owner/fields/${fieldId}`,
    payload,
  )
  return response.data
}

export async function changeOwnerFieldStatus(
  fieldId: number,
  status: OwnerFieldStatus,
) {
  const response = await apiClient.patch<OwnerField>(
    `/api/owner/fields/${fieldId}/status`,
    { status },
  )
  return response.data
}

export async function deactivateOwnerField(fieldId: number) {
  await apiClient.delete(`/api/owner/fields/${fieldId}`)
}
