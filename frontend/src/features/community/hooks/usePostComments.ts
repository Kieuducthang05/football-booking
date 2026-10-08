import { useInfiniteQuery, useQueryClient } from '@tanstack/react-query'
import { useSessionMutation as useMutation } from '../../../api/useSessionMutation'

import {
  createCommentReply,
  createPostComment,
  deleteCommunityComment,
  getCommentReplies,
  getPostComments,
  updateCommunityComment,
} from '../api/communityCommentApi'
import type { CreateCommentRequest } from '../types/community'
import {
  adjustPostCommentCount,
  appendComment,
  patchCommunityComment,
} from './communityCache'
import { communityQueryKeys } from './communityQueryKeys'

const COMMENT_PAGE_SIZE = 20

export function usePostComments(postId: number) {
  return useInfiniteQuery({
    queryKey: communityQueryKeys.comments(postId),
    queryFn: ({ pageParam }) => getPostComments(postId, pageParam, COMMENT_PAGE_SIZE),
    initialPageParam: null as string | null,
    getNextPageParam: (lastPage) => (
      lastPage.hasNext && lastPage.nextCursor ? lastPage.nextCursor : undefined
    ),
    enabled: Number.isSafeInteger(postId) && postId > 0,
  })
}

export function useCommentReplies(commentId: number, enabled: boolean) {
  return useInfiniteQuery({
    queryKey: communityQueryKeys.replies(commentId),
    queryFn: ({ pageParam }) => getCommentReplies(commentId, pageParam, COMMENT_PAGE_SIZE),
    initialPageParam: null as string | null,
    getNextPageParam: (lastPage) => (
      lastPage.hasNext && lastPage.nextCursor ? lastPage.nextCursor : undefined
    ),
    enabled,
  })
}

export function useCreatePostComment(postId: number) {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: (payload: CreateCommentRequest) => createPostComment(postId, payload),
    onSuccess: (comment) => {
      appendComment(queryClient, communityQueryKeys.comments(postId), comment)
      adjustPostCommentCount(queryClient, postId, 1)
    },
  })
}

export function useCreateCommentReply(postId: number, commentId: number) {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: (payload: CreateCommentRequest) => createCommentReply(commentId, payload),
    onSuccess: (reply) => {
      appendComment(queryClient, communityQueryKeys.replies(commentId), reply)
      patchCommunityComment(queryClient, commentId, (comment) => ({
        ...comment,
        replyCount: comment.replyCount + 1,
      }))
      adjustPostCommentCount(queryClient, postId, 1)
    },
  })
}

export function useUpdateComment() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: ({ commentId, body }: { commentId: number; body: string }) => (
      updateCommunityComment(commentId, { body })
    ),
    onSuccess: (comment) => patchCommunityComment(
      queryClient,
      comment.id,
      () => comment,
    ),
  })
}

export function useDeleteComment(postId: number) {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: deleteCommunityComment,
    onSuccess: (_, commentId) => {
      patchCommunityComment(queryClient, commentId, (comment) => ({
        ...comment,
        body: 'Bình luận đã bị xóa.',
        status: 'DELETED',
        permissions: {
          ...comment.permissions,
          canEdit: false,
          canDelete: false,
        },
      }))
      adjustPostCommentCount(queryClient, postId, -1)
    },
  })
}
