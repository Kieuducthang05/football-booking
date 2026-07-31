import { apiClient } from '../../../api/apiClient'
import type {
  OperatingHours,
  UpdateOperatingHoursRequest,
} from '../types/ownerOperatingHours'

export async function getOwnerOperatingHours(stadiumId: number) {
  const response = await apiClient.get<OperatingHours[]>(
    `/api/owner/stadiums/${stadiumId}/operating-hours`,
  )
  return response.data
}

export async function replaceOwnerOperatingHours(
  stadiumId: number,
  payload: UpdateOperatingHoursRequest,
) {
  const response = await apiClient.put<OperatingHours[]>(
    `/api/owner/stadiums/${stadiumId}/operating-hours`,
    payload,
  )
  return response.data
}
