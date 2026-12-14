import { apiClient } from '../../../api/apiClient'

export interface PolicyTier { cutoffMinutes: number; refundPercentage: number }
export interface CancellationPolicy {
  id: number
  stadiumId: number
  version: number
  createdAt: string
  tiers: PolicyTier[]
}

export async function getCancellationPolicy(stadiumId: number) {
  return (await apiClient.get<CancellationPolicy>(
    `/api/owner/stadiums/${stadiumId}/cancellation-policy`,
  )).data
}

export async function saveCancellationPolicy(stadiumId: number, tiers: PolicyTier[]) {
  return (await apiClient.put<CancellationPolicy>(
    `/api/owner/stadiums/${stadiumId}/cancellation-policy`, { tiers },
  )).data
}
