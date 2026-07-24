import { apiClient } from '../../../api/apiClient'
import type {
  FieldPriceRule,
  OperatingHours,
  UpdateOperatingHoursRequest,
  UpsertFieldPriceRequest,
} from '../types/ownerPricing'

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

export async function getFieldPrices(fieldId: number) {
  const response = await apiClient.get<FieldPriceRule[]>(
    `/api/owner/fields/${fieldId}/prices`,
  )
  return response.data
}

export async function createFieldPrice(
  fieldId: number,
  payload: UpsertFieldPriceRequest,
) {
  const response = await apiClient.post<FieldPriceRule>(
    `/api/owner/fields/${fieldId}/prices`,
    payload,
  )
  return response.data
}

export async function updateFieldPrice(
  priceId: number,
  payload: UpsertFieldPriceRequest,
) {
  const response = await apiClient.put<FieldPriceRule>(
    `/api/owner/field-prices/${priceId}`,
    payload,
  )
  return response.data
}

export async function deleteFieldPrice(priceId: number) {
  await apiClient.delete(`/api/owner/field-prices/${priceId}`)
}
