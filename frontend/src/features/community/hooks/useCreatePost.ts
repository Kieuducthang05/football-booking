import { useQueryClient } from '@tanstack/react-query'
import { useSessionMutation as useMutation } from '../../../api/useSessionMutation'

import {
  createCommunityPost,
  deleteCommunityPost,
  shareCommunityPost,
  updateCommunityPost,
} from '../api/communityPostApi'
import type {
  CreatePostRequest,
  CreateShareRequest,
  UpdatePostRequest,
} from '../types/community'
import {
  patchCommunityPost,
  removeCommunityPost,
} from './communityCache'
import { communityQueryKeys } from './communityQueryKeys'

export function useCreatePost() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: (payload: CreatePostRequest) => createCommunityPost(payload),
    onSuccess: (post) => {
      queryClient.setQueryData(communityQueryKeys.post(post.id), post)
      void queryClient.invalidateQueries({ queryKey: communityQueryKeys.feeds() })
    },
  })
}

export function useUpdatePost(postId: number) {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: (payload: UpdatePostRequest) => updateCommunityPost(postId, payload),
    onSuccess: (post) => patchCommunityPost(queryClient, postId, () => post),
  })
}

export function useDeletePost() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: deleteCommunityPost,
    onSuccess: (_, postId) => removeCommunityPost(queryClient, postId),
  })
}

export function useSharePost(postId: number) {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: (payload: CreateShareRequest) => shareCommunityPost(postId, payload),
    onSuccess: (sharedPost) => {
      queryClient.setQueryData(
        communityQueryKeys.post(sharedPost.id),
        sharedPost,
      )
      patchCommunityPost(queryClient, postId, (post) => ({
        ...post,
        shareCount: post.shareCount + 1,
      }))
      void queryClient.invalidateQueries({ queryKey: communityQueryKeys.feeds() })
    },
  })
}
