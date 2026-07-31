import { apiClient } from '../../../api/apiClient'
import type {
  CreateSlotPlanRequest,
  GenerateSlotPreviewRequest,
  SlotOverride,
  SlotPlanDetail,
  SlotPlanPreview,
  SlotPlanSummary,
  UpdateSlotPlanRequest,
  UpsertSlotOverrideRequest,
} from '../types/ownerSlotPlan'

const plansUrl = (fieldId: number) => (
  `/api/owner/fields/${fieldId}/slot-plans`
)
const overridesUrl = (fieldId: number) => (
  `/api/owner/fields/${fieldId}/slot-overrides`
)

export async function previewSlotPlan(
  fieldId: number,
  payload: GenerateSlotPreviewRequest,
) {
  const response = await apiClient.post<SlotPlanPreview>(
    `${plansUrl(fieldId)}/preview`,
    payload,
  )
  return response.data
}

export async function getSlotPlans(fieldId: number) {
  const response = await apiClient.get<SlotPlanSummary[]>(plansUrl(fieldId))
  return response.data
}

export async function getSlotPlan(fieldId: number, planId: number) {
  const response = await apiClient.get<SlotPlanDetail>(
    `${plansUrl(fieldId)}/${planId}`,
  )
  return response.data
}

export async function createSlotPlan(
  fieldId: number,
  payload: CreateSlotPlanRequest,
) {
  const response = await apiClient.post<SlotPlanDetail>(
    plansUrl(fieldId),
    payload,
  )
  return response.data
}

export async function updateSlotPlan(
  fieldId: number,
  planId: number,
  payload: UpdateSlotPlanRequest,
) {
  const response = await apiClient.put<SlotPlanDetail>(
    `${plansUrl(fieldId)}/${planId}`,
    payload,
  )
  return response.data
}

export async function publishSlotPlan(fieldId: number, planId: number) {
  const response = await apiClient.post<SlotPlanDetail>(
    `${plansUrl(fieldId)}/${planId}/publish`,
  )
  return response.data
}

export async function deactivateSlotPlan(
  fieldId: number,
  planId: number,
  version: number,
) {
  const response = await apiClient.patch<SlotPlanDetail>(
    `${plansUrl(fieldId)}/${planId}/status`,
    { status: 'INACTIVE', version },
  )
  return response.data
}

export async function deleteSlotPlan(fieldId: number, planId: number) {
  await apiClient.delete(`${plansUrl(fieldId)}/${planId}`)
}

export async function createSlotPlanVersion(
  fieldId: number,
  planId: number,
  name: string,
  effectiveFrom: string,
) {
  const response = await apiClient.post<SlotPlanDetail>(
    `${plansUrl(fieldId)}/${planId}/versions`,
    { name, effectiveFrom },
  )
  return response.data
}

export async function copySlotPlan(
  fieldId: number,
  planId: number,
  name: string,
  effectiveFrom: string,
) {
  const response = await apiClient.post<SlotPlanDetail>(
    `${plansUrl(fieldId)}/${planId}/copy`,
    {
      targetFieldId: fieldId,
      name,
      effectiveFrom,
    },
  )
  return response.data
}

export async function getSlotOverrides(
  fieldId: number,
  from: string,
  to: string,
) {
  const response = await apiClient.get<SlotOverride[]>(
    overridesUrl(fieldId),
    { params: { from, to } },
  )
  return response.data
}

export async function createSlotOverride(
  fieldId: number,
  payload: UpsertSlotOverrideRequest,
) {
  const response = await apiClient.post<SlotOverride>(
    overridesUrl(fieldId),
    payload,
  )
  return response.data
}

export async function deleteSlotOverride(fieldId: number, overrideId: number) {
  await apiClient.delete(`${overridesUrl(fieldId)}/${overrideId}`)
}
