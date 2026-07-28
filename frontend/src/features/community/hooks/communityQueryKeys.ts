export const communityQueryKeys = {
  all: ['community'] as const,
  feeds: () => [...communityQueryKeys.all, 'feed'] as const,
  feed: () => [...communityQueryKeys.feeds(), 'latest'] as const,
  posts: () => [...communityQueryKeys.all, 'post'] as const,
  post: (postId: number) => [...communityQueryKeys.posts(), postId] as const,
  commentLists: () => [...communityQueryKeys.all, 'comments'] as const,
  comments: (postId: number) => [
    ...communityQueryKeys.commentLists(),
    postId,
  ] as const,
  replyLists: () => [...communityQueryKeys.all, 'replies'] as const,
  replies: (commentId: number) => [
    ...communityQueryKeys.replyLists(),
    commentId,
  ] as const,
}
