import { apiClient } from '../../../api/apiClient'
import type { ReactionResponse, ReactionType } from '../types/community'

export async function setPostReaction(postId: number, type: ReactionType) {
  const response = await apiClient.put<ReactionResponse>(
    `/api/community/posts/${postId}/reaction`,
    { type },
  )
  return response.data
}

export async function removePostReaction(postId: number) {
  const response = await apiClient.delete<ReactionResponse>(
    `/api/community/posts/${postId}/reaction`,
  )
  return response.data
}
