import { useInfiniteQuery, useQuery } from '@tanstack/react-query'

import {
  getCommunityFeed,
  getCommunityPost,
} from '../api/communityPostApi'
import { communityQueryKeys } from './communityQueryKeys'

const FEED_PAGE_SIZE = 20

export function useCommunityFeed() {
  return useInfiniteQuery({
    queryKey: communityQueryKeys.feed(),
    queryFn: ({ pageParam }) => getCommunityFeed(pageParam, FEED_PAGE_SIZE),
    initialPageParam: null as string | null,
    getNextPageParam: (lastPage) => (
      lastPage.hasNext && lastPage.nextCursor ? lastPage.nextCursor : undefined
    ),
  })
}

export function useCommunityPost(postId: number) {
  return useQuery({
    queryKey: communityQueryKeys.post(postId),
    queryFn: () => getCommunityPost(postId),
    enabled: Number.isSafeInteger(postId) && postId > 0,
  })
}
