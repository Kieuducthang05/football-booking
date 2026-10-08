import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, renderHook, waitFor } from '@testing-library/react'
import type { PropsWithChildren } from 'react'
import { expect, it, vi } from 'vitest'

import { advanceAuthSession } from '../../../api/apiClient'
import { setPostReaction } from '../api/communityReactionApi'
import type { CommunityPost } from '../types/community'
import { communityQueryKeys } from './communityQueryKeys'
import { usePostReaction } from './usePostReaction'

vi.mock('../api/communityReactionApi', () => ({ setPostReaction: vi.fn(), removePostReaction: vi.fn() }))

const post: CommunityPost = {
  id: 7, body: 'visible only to the previous account',
  author: { id: 3, fullName: 'Previous contact', role: 'CUSTOMER' },
  visibility: 'MEMBERS_ONLY', status: 'ACTIVE', media: [], createdAt: '2026-10-08T00:00:00Z',
  reactionSummary: { total: 0, LIKE: 0, LOVE: 0, HAHA: 0, WOW: 0, SAD: 0, ANGRY: 0 },
  commentCount: 0, shareCount: 0, permissions: { canEdit: false, canDelete: false, canReport: true },
}

it.each([false, true])('only restores a failed reaction snapshot when the session is unchanged (changed=%s)', async (changed) => {
  vi.mocked(setPostReaction).mockReset()
  let reject!: (error: Error) => void
  vi.mocked(setPostReaction).mockReturnValue(new Promise((_, fail) => { reject = fail }))
  const client = new QueryClient({ defaultOptions: { mutations: { retry: false } } })
  client.setQueryData(communityQueryKeys.post(post.id), post)
  const wrapper = ({ children }: PropsWithChildren) => <QueryClientProvider client={client}>{children}</QueryClientProvider>
  const { result, unmount } = renderHook(() => usePostReaction(), { wrapper })
  let pending!: Promise<unknown>
  act(() => { pending = result.current.mutateAsync({ postId: post.id, reaction: 'LIKE' }) })
  const rejected = expect(pending).rejects.toThrow('Rejected reaction')
  await waitFor(() => expect(setPostReaction).toHaveBeenCalledOnce())
  expect(client.getQueryData<CommunityPost>(communityQueryKeys.post(post.id))?.myReaction).toBe('LIKE')
  if (changed) {
    advanceAuthSession()
    client.clear()
    unmount()
  }
  await act(async () => { reject(new Error('Rejected reaction')); await rejected })
  expect(client.getQueryData(communityQueryKeys.post(post.id))).toEqual(changed ? undefined : post)
})
