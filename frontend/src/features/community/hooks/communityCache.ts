import type { InfiniteData, QueryClient, QueryKey } from '@tanstack/react-query'

import type {
  CommunityComment,
  CommunityPost,
  CursorPage,
} from '../types/community'
import { communityQueryKeys } from './communityQueryKeys'

type FeedData = InfiniteData<CursorPage<CommunityPost>>
type CommentData = InfiniteData<CursorPage<CommunityComment>>

export interface CommunityPostCacheSnapshot {
  feedEntries: Array<[QueryKey, FeedData | undefined]>
  detail: CommunityPost | undefined
}

export function snapshotCommunityPost(
  queryClient: QueryClient,
  postId: number,
): CommunityPostCacheSnapshot {
  return {
    feedEntries: queryClient.getQueriesData<FeedData>({
      queryKey: communityQueryKeys.feeds(),
    }),
    detail: queryClient.getQueryData<CommunityPost>(communityQueryKeys.post(postId)),
  }
}

export function restoreCommunityPostSnapshot(
  queryClient: QueryClient,
  postId: number,
  snapshot: CommunityPostCacheSnapshot,
) {
  snapshot.feedEntries.forEach(([key, data]) => queryClient.setQueryData(key, data))
  queryClient.setQueryData(communityQueryKeys.post(postId), snapshot.detail)
}

export function patchCommunityPost(
  queryClient: QueryClient,
  postId: number,
  update: (post: CommunityPost) => CommunityPost,
) {
  queryClient.setQueriesData<FeedData>(
    { queryKey: communityQueryKeys.feeds() },
    (current) => current && ({
      ...current,
      pages: current.pages.map((page) => ({
        ...page,
        content: page.content.map((post) => (
          post.id === postId ? update(post) : post
        )),
      })),
    }),
  )
  queryClient.setQueryData<CommunityPost>(
    communityQueryKeys.post(postId),
    (current) => current ? update(current) : current,
  )
}

export function removeCommunityPost(queryClient: QueryClient, postId: number) {
  queryClient.setQueriesData<FeedData>(
    { queryKey: communityQueryKeys.feeds() },
    (current) => current && ({
      ...current,
      pages: current.pages.map((page) => ({
        ...page,
        content: page.content.filter((post) => post.id !== postId),
      })),
    }),
  )
  queryClient.removeQueries({ queryKey: communityQueryKeys.post(postId) })
}

export function adjustPostCommentCount(
  queryClient: QueryClient,
  postId: number,
  delta: number,
) {
  patchCommunityPost(queryClient, postId, (post) => ({
    ...post,
    commentCount: Math.max(0, post.commentCount + delta),
  }))
}

export function appendComment(
  queryClient: QueryClient,
  key: QueryKey,
  comment: CommunityComment,
) {
  queryClient.setQueryData<CommentData>(key, (current) => {
    if (!current || current.pages.length === 0) {
      return {
        pageParams: [null],
        pages: [{ content: [comment], nextCursor: null, hasNext: false }],
      }
    }

    const pages = [...current.pages]
    const lastIndex = pages.length - 1
    const lastPage = pages[lastIndex]
    if (lastPage.content.some((item) => item.id === comment.id)) return current
    pages[lastIndex] = { ...lastPage, content: [...lastPage.content, comment] }
    return { ...current, pages }
  })
}

export function patchCommunityComment(
  queryClient: QueryClient,
  commentId: number,
  update: (comment: CommunityComment) => CommunityComment,
) {
  const patch = (current: CommentData | undefined) => {
    if (!current) return current
    return {
      ...current,
      pages: current.pages.map((page) => ({
        ...page,
        content: page.content.map((comment) => (
          comment.id === commentId ? update(comment) : comment
        )),
      })),
    }
  }
  queryClient.setQueriesData<CommentData>(
    { queryKey: communityQueryKeys.commentLists() },
    patch,
  )
  queryClient.setQueriesData<CommentData>(
    { queryKey: communityQueryKeys.replyLists() },
    patch,
  )
}
