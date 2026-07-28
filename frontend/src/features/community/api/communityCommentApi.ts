import { apiClient } from '../../../api/apiClient'
import type {
  CommunityComment,
  CreateCommentRequest,
  CursorPage,
} from '../types/community'

export async function getPostComments(
  postId: number,
  cursor?: string | null,
  size = 20,
) {
  const response = await apiClient.get<CursorPage<CommunityComment>>(
    `/api/community/posts/${postId}/comments`,
    { params: { cursor: cursor || undefined, size } },
  )
  return response.data
}

export async function getCommentReplies(
  commentId: number,
  cursor?: string | null,
  size = 20,
) {
  const response = await apiClient.get<CursorPage<CommunityComment>>(
    `/api/community/comments/${commentId}/replies`,
    { params: { cursor: cursor || undefined, size } },
  )
  return response.data
}

export async function createPostComment(postId: number, payload: CreateCommentRequest) {
  const response = await apiClient.post<CommunityComment>(
    `/api/community/posts/${postId}/comments`,
    payload,
  )
  return response.data
}

export async function createCommentReply(commentId: number, payload: CreateCommentRequest) {
  const response = await apiClient.post<CommunityComment>(
    `/api/community/comments/${commentId}/replies`,
    payload,
  )
  return response.data
}

export async function updateCommunityComment(
  commentId: number,
  payload: CreateCommentRequest,
) {
  const response = await apiClient.patch<CommunityComment>(
    `/api/community/comments/${commentId}`,
    payload,
  )
  return response.data
}

export async function deleteCommunityComment(commentId: number) {
  await apiClient.delete(`/api/community/comments/${commentId}`)
}
