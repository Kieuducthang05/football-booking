import { apiClient } from '../../../api/apiClient'
import type {
  PageResponse,
  PublicStadiumDetail,
  PublicStadiumSummary,
  StadiumSearchFilters,
} from '../types/stadium'

export async function getPublicStadiums(filters: StadiumSearchFilters) {
  const response = await apiClient.get<PageResponse<PublicStadiumSummary>>('/api/stadiums', {
    params: filters,
    skipAuthRefresh: true,
  })

  return response.data
}

export async function getPublicStadium(id: number) {
  const response = await apiClient.get<PublicStadiumDetail>(`/api/stadiums/${id}`, {
    skipAuthRefresh: true,
  })

  return response.data
}
