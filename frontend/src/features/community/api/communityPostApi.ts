import { apiClient } from '../../../api/apiClient'
import type {
  CommunityPost,
  CreatePostRequest,
  CreateShareRequest,
  CursorPage,
  UpdatePostRequest,
} from '../types/community'

export async function getCommunityFeed(cursor?: string | null, size = 20) {
  const response = await apiClient.get<CursorPage<CommunityPost>>('/api/community/posts', {
    params: { cursor: cursor || undefined, size },
  })
  return response.data
}

export async function getCommunityPost(postId: number) {
  const response = await apiClient.get<CommunityPost>(`/api/community/posts/${postId}`)
  return response.data
}

export async function createCommunityPost(payload: CreatePostRequest) {
  const response = await apiClient.post<CommunityPost>('/api/community/posts', payload)
  return response.data
}

export async function updateCommunityPost(postId: number, payload: UpdatePostRequest) {
  const response = await apiClient.patch<CommunityPost>(
    `/api/community/posts/${postId}`,
    payload,
  )
  return response.data
}

export async function deleteCommunityPost(postId: number) {
  await apiClient.delete(`/api/community/posts/${postId}`)
}

export async function shareCommunityPost(postId: number, payload: CreateShareRequest) {
  const response = await apiClient.post<CommunityPost>(
    `/api/community/posts/${postId}/shares`,
    payload,
  )
  return response.data
}
