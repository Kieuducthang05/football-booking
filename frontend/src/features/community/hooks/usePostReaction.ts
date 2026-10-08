import { useQueryClient } from '@tanstack/react-query'
import { useSessionMutation as useMutation } from '../../../api/useSessionMutation'

import {
  removePostReaction,
  setPostReaction,
} from '../api/communityReactionApi'
import type {
  CommunityPost,
  ReactionResponse,
  ReactionSummary,
  ReactionType,
} from '../types/community'
import {
  patchCommunityPost,
  restoreCommunityPostSnapshot,
  snapshotCommunityPost,
} from './communityCache'
import { communityQueryKeys } from './communityQueryKeys'
import { getAuthSessionGeneration, sessionChangedError } from '../../../api/apiClient'

interface ReactionVariables {
  postId: number
  reaction: ReactionType | null
}

function optimisticSummary(
  summary: ReactionSummary,
  previous: ReactionType | null | undefined,
  next: ReactionType | null,
) {
  if (previous === next) return summary

  const nextSummary = { ...summary }
  if (previous) nextSummary[previous] = Math.max(0, nextSummary[previous] - 1)
  if (next) nextSummary[next] += 1

  if (!previous && next) nextSummary.total += 1
  if (previous && !next) nextSummary.total = Math.max(0, nextSummary.total - 1)
  return nextSummary
}

function applyReaction(
  post: CommunityPost,
  reaction: ReactionType | null,
  response?: ReactionResponse,
) {
  return {
    ...post,
    myReaction: response ? response.myReaction : reaction,
    reactionSummary: response?.summary
      ?? optimisticSummary(post.reactionSummary, post.myReaction, reaction),
  }
}

export function usePostReaction() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: ({ postId, reaction }: ReactionVariables) => (
      reaction ? setPostReaction(postId, reaction) : removePostReaction(postId)
    ),
    onMutate: async ({ postId, reaction }) => {
      const generation = getAuthSessionGeneration()
      await queryClient.cancelQueries({ queryKey: communityQueryKeys.all })
      if (generation !== getAuthSessionGeneration()) throw sessionChangedError()
      const snapshot = snapshotCommunityPost(queryClient, postId)
      patchCommunityPost(
        queryClient,
        postId,
        (post) => applyReaction(post, reaction),
      )
      return { postId, reaction, snapshot }
    },
    onError: (_, __, context) => {
      if (!context) return
      restoreCommunityPostSnapshot(
        queryClient,
        context.postId,
        context.snapshot,
      )
    },
    onSuccess: (response, variables) => {
      if (!response) return
      patchCommunityPost(
        queryClient,
        variables.postId,
        (post) => applyReaction(post, variables.reaction, response),
      )
    },
  })
}
