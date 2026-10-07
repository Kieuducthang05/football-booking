import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import type { ReactNode } from 'react'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import {
  createCommunityPost,
  deleteCommunityPost,
  getCommunityFeed,
  getCommunityPost,
  shareCommunityPost,
  updateCommunityPost,
} from './api/communityPostApi'
import {
  deleteTemporaryFile,
  getAuthenticatedFileBlob,
  uploadPostMedia,
} from './api/communityFileApi'
import {
  removePostReaction,
  setPostReaction,
} from './api/communityReactionApi'
import {
  createCommentReply,
  createPostComment,
  deleteCommunityComment,
  getCommentReplies,
  getPostComments,
  updateCommunityComment,
} from './api/communityCommentApi'
import { reportCommunityContent } from './api/communityReportApi'
import { CommentThread } from './components/CommentThread'
import { PostCard } from './components/PostCard'
import { PostComposer } from './components/PostComposer'
import { CommunityFeedPage } from './pages/CommunityFeedPage'
import type {
  CommunityComment,
  CommunityPost,
  StoredFile,
} from './types/community'

vi.mock('./api/communityPostApi', () => ({
  getCommunityFeed: vi.fn(),
  getCommunityPost: vi.fn(),
  createCommunityPost: vi.fn(),
  updateCommunityPost: vi.fn(),
  deleteCommunityPost: vi.fn(),
  shareCommunityPost: vi.fn(),
}))

vi.mock('./api/communityFileApi', () => ({
  uploadPostMedia: vi.fn(),
  deleteTemporaryFile: vi.fn(),
  getAuthenticatedFileBlob: vi.fn(),
}))

vi.mock('./api/communityReactionApi', () => ({
  setPostReaction: vi.fn(),
  removePostReaction: vi.fn(),
}))

vi.mock('./api/communityCommentApi', () => ({
  getPostComments: vi.fn(),
  getCommentReplies: vi.fn(),
  createPostComment: vi.fn(),
  createCommentReply: vi.fn(),
  updateCommunityComment: vi.fn(),
  deleteCommunityComment: vi.fn(),
}))

vi.mock('./api/communityReportApi', () => ({
  reportCommunityContent: vi.fn(),
}))

const mockedGetFeed = vi.mocked(getCommunityFeed)
const mockedCreatePost = vi.mocked(createCommunityPost)
const mockedUpload = vi.mocked(uploadPostMedia)
const mockedDeleteFile = vi.mocked(deleteTemporaryFile)
const mockedSetReaction = vi.mocked(setPostReaction)
const mockedGetComments = vi.mocked(getPostComments)
const mockedCreateComment = vi.mocked(createPostComment)
const mockedReport = vi.mocked(reportCommunityContent)
const mockedSharePost = vi.mocked(shareCommunityPost)

function post(overrides: Partial<CommunityPost> = {}): CommunityPost {
  return {
    id: 41,
    author: {
      id: 7,
      fullName: 'Nguyễn Minh Anh',
      avatarUrl: null,
      role: 'CUSTOMER',
    },
    body: 'Tìm đội giao hữu tối thứ bảy.',
    media: [],
    visibility: 'MEMBERS_ONLY',
    status: 'ACTIVE',
    createdAt: '2026-07-28T10:00:00Z',
    editedAt: null,
    reactionSummary: {
      total: 1,
      LIKE: 1,
      LOVE: 0,
      HAHA: 0,
      WOW: 0,
      SAD: 0,
      ANGRY: 0,
    },
    myReaction: 'LIKE',
    commentCount: 0,
    shareCount: 0,
    sharedPost: null,
    permissions: {
      canEdit: true,
      canDelete: true,
      canReport: false,
    },
    ...overrides,
  }
}

function comment(overrides: Partial<CommunityComment> = {}): CommunityComment {
  return {
    id: 90,
    postId: 41,
    parentCommentId: null,
    author: {
      id: 8,
      fullName: 'Trần Gia Huy',
      avatarUrl: null,
      role: 'OWNER',
    },
    body: 'Đội mình tham gia nhé.',
    status: 'ACTIVE',
    replyCount: 0,
    createdAt: '2026-07-28T10:05:00Z',
    editedAt: null,
    permissions: {
      canEdit: true,
      canDelete: true,
      canReport: false,
    },
    ...overrides,
  }
}

function storedFile(): StoredFile {
  return {
    id: 501,
    purpose: 'POST_MEDIA',
    status: 'TEMPORARY',
    originalFileName: 'football.png',
    contentType: 'image/png',
    fileSize: 4,
    checksumSha256: 'checksum',
    contentUrl: '/api/files/501/content',
    expiresAt: '2026-07-29T10:00:00Z',
    attachedAt: null,
    createdAt: '2026-07-28T10:00:00Z',
  }
}

function renderWithProviders(ui: ReactNode) {
  const queryClient = new QueryClient({
    defaultOptions: {
      queries: { retry: false },
      mutations: { retry: false },
    },
  })
  return {
    queryClient,
    ...render(
      <MemoryRouter initialEntries={['/community']}>
        <QueryClientProvider client={queryClient}>{ui}</QueryClientProvider>
      </MemoryRouter>,
    ),
  }
}

describe('community forum', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    sessionStorage.clear()
    Object.defineProperty(URL, 'createObjectURL', {
      configurable: true,
      value: vi.fn(() => 'blob:community-preview'),
    })
    Object.defineProperty(URL, 'revokeObjectURL', {
      configurable: true,
      value: vi.fn(),
    })

    vi.mocked(getCommunityPost).mockResolvedValue(post())
    vi.mocked(updateCommunityPost).mockResolvedValue(post())
    vi.mocked(deleteCommunityPost).mockResolvedValue()
    vi.mocked(shareCommunityPost).mockResolvedValue(post({ id: 42 }))
    vi.mocked(getAuthenticatedFileBlob).mockResolvedValue(new Blob())
    vi.mocked(removePostReaction).mockResolvedValue({
      myReaction: null,
      summary: {
        total: 0,
        LIKE: 0,
        LOVE: 0,
        HAHA: 0,
        WOW: 0,
        SAD: 0,
        ANGRY: 0,
      },
    })
    vi.mocked(getCommentReplies).mockResolvedValue({
      content: [],
      nextCursor: null,
      hasNext: false,
    })
    vi.mocked(createCommentReply).mockResolvedValue(comment({ id: 91, parentCommentId: 90 }))
    vi.mocked(updateCommunityComment).mockImplementation(async (_, payload) => (
      comment({ body: payload.body })
    ))
    vi.mocked(deleteCommunityComment).mockResolvedValue()
    mockedDeleteFile.mockResolvedValue()
  })

  it('keeps empty posts disabled and preserves the text draft', async () => {
    const user = userEvent.setup()
    renderWithProviders(<PostComposer />)

    expect(screen.getByRole('button', { name: 'Đăng bài' })).toBeDisabled()
    await user.type(
      screen.getByRole('textbox', { name: 'Nội dung bài viết' }),
      'Tìm thêm hai cầu thủ.',
    )

    expect(screen.getByRole('button', { name: 'Đăng bài' })).toBeEnabled()
    expect(sessionStorage.getItem('community:post-draft')).toBe('Tìm thêm hai cầu thủ.')
  })

  it('previews an image, retries a failed upload and removes its temporary file', async () => {
    const user = userEvent.setup()
    mockedUpload
      .mockRejectedValueOnce(new Error('Mạng không ổn định'))
      .mockResolvedValueOnce(storedFile())
    renderWithProviders(<PostComposer />)

    const file = new File(['png'], 'football.png', { type: 'image/png' })
    await user.upload(screen.getByLabelText('Chọn ảnh cho bài viết'), file)

    expect(await screen.findByAltText('Xem trước football.png')).toBeInTheDocument()
    await user.click(await screen.findByRole('button', { name: 'Thử lại' }))
    expect(await screen.findByText('Đã tải lên')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Xóa ảnh football.png' }))
    await waitFor(() => expect(mockedDeleteFile).toHaveBeenCalledWith(501))
    expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:community-preview')
  })

  it('creates a post with uploaded file ids and clears the draft only after success', async () => {
    const user = userEvent.setup()
    mockedUpload.mockResolvedValue(storedFile())
    mockedCreatePost.mockResolvedValue(post({
      media: [{
        id: 501,
        originalFileName: 'football.png',
        contentType: 'image/png',
        size: 4,
        contentUrl: '/api/files/501/content',
        position: 0,
      }],
    }))
    renderWithProviders(<PostComposer />)

    await user.type(
      screen.getByRole('textbox', { name: 'Nội dung bài viết' }),
      'Giao hữu cuối tuần',
    )
    await user.upload(
      screen.getByLabelText('Chọn ảnh cho bài viết'),
      new File(['png'], 'football.png', { type: 'image/png' }),
    )
    await screen.findByText('Đã tải lên')
    await user.click(screen.getByRole('button', { name: 'Đăng bài' }))

    await waitFor(() => expect(mockedCreatePost).toHaveBeenCalledWith({
      body: 'Giao hữu cuối tuần',
      mediaFileIds: [501],
    }))
    expect(sessionStorage.getItem('community:post-draft')).toBeNull()
  })

  it('updates reaction groups optimistically and rolls back when the request fails', async () => {
    const user = userEvent.setup()
    let rejectRequest: ((reason: Error) => void) | undefined
    mockedGetFeed.mockResolvedValue({
      content: [post()],
      nextCursor: null,
      hasNext: false,
    })
    mockedSetReaction.mockImplementation(() => new Promise((_, reject) => {
      rejectRequest = reject
    }))
    renderWithProviders(<CommunityFeedPage />)

    await user.click(await screen.findByRole('button', { name: 'Yêu thích' }))
    expect(screen.getByRole('button', { name: 'Bỏ Yêu thích' })).toHaveAttribute(
      'aria-pressed',
      'true',
    )
    expect(screen.getByTitle('Yêu thích: 1')).toBeInTheDocument()

    rejectRequest?.(new Error('Không thể lưu cảm xúc'))
    expect(await screen.findByRole('button', { name: 'Bỏ Thích' })).toHaveAttribute(
      'aria-pressed',
      'true',
    )
    expect(await screen.findByRole('alert')).toHaveTextContent('Không thể lưu cảm xúc')
  })

  it('renders untrusted text literally and hides owner actions for another user', () => {
    const { container } = renderWithProviders(
      <PostCard
        post={post({
          body: '<script>window.hacked = true</script>',
          permissions: {
            canEdit: false,
            canDelete: false,
            canReport: true,
          },
        })}
      />,
    )

    expect(screen.getByText('<script>window.hacked = true</script>')).toBeInTheDocument()
    expect(container.querySelector('script')).toBeNull()
    expect(screen.queryByRole('button', { name: 'Chỉnh sửa' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Xóa bài' })).not.toBeInTheDocument()
  })

  it('adds a server-confirmed comment to the visible thread', async () => {
    const user = userEvent.setup()
    mockedGetComments.mockResolvedValue({
      content: [],
      nextCursor: null,
      hasNext: false,
    })
    mockedCreateComment.mockResolvedValue(comment())
    renderWithProviders(<CommentThread postId={41} />)

    await screen.findByText('Chưa có bình luận')
    await user.type(screen.getByPlaceholderText('Viết bình luận...'), 'Đội mình tham gia nhé.')
    await user.click(screen.getByRole('button', { name: 'Gửi' }))

    expect(await screen.findByText('Đội mình tham gia nhé.')).toBeInTheDocument()
    expect(mockedCreateComment).toHaveBeenCalledWith(41, {
      body: 'Đội mình tham gia nhé.',
    })
  })

  it('requires a report reason and sends the exact safety DTO', async () => {
    const user = userEvent.setup()
    mockedReport.mockResolvedValue({
      id: 100,
      reporterId: 7,
      targetType: 'POST',
      targetId: 41,
      reason: 'SPAM',
      description: 'Lặp nội dung',
      status: 'PENDING',
      reviewedBy: null,
      resolution: null,
      reviewedAt: null,
      createdAt: '2026-07-28T10:00:00Z',
      updatedAt: '2026-07-28T10:00:00Z',
    })
    renderWithProviders(
      <PostCard
        post={post({
          permissions: {
            canEdit: false,
            canDelete: false,
            canReport: true,
          },
        })}
      />,
    )

    await user.click(screen.getByLabelText('Mở menu bài viết'))
    await user.click(screen.getByRole('button', { name: 'Báo cáo' }))
    await user.click(screen.getByRole('button', { name: 'Gửi báo cáo' }))
    expect(screen.getByRole('alert')).toHaveTextContent('Hãy chọn lý do báo cáo')

    await user.selectOptions(screen.getByRole('combobox'), 'SPAM')
    await user.type(
      screen.getByPlaceholderText('Cung cấp thêm thông tin để quản trị viên xem xét...'),
      'Lặp nội dung',
    )
    await user.click(screen.getByRole('button', { name: 'Gửi báo cáo' }))

    await waitFor(() => expect(mockedReport).toHaveBeenCalledWith({
      targetType: 'POST',
      targetId: 41,
      reason: 'SPAM',
      description: 'Lặp nội dung',
    }))
  })

  it('renders a redacted original without crashing and prevents resharing it', async () => {
    const user = userEvent.setup()
    renderWithProviders(<PostCard post={post({
      sharedPost: {
        id: 10, author: null, body: null, media: [],
        status: null, createdAt: null, available: false,
      },
    })} />)

    expect(screen.getByText('Nội dung gốc hiện không thể xem.')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Xem bài gốc' })).not.toBeInTheDocument()
    expect(getAuthenticatedFileBlob).not.toHaveBeenCalled()
    await user.click(screen.getByRole('button', { name: 'Chia sẻ' }))
    expect(screen.getByRole('dialog', { name: 'Chia sẻ bài viết' })).toBeInTheDocument()
    const submit = screen.getByRole('button', { name: 'Chia sẻ ngay' })
    expect(submit).toBeDisabled()
    await user.click(submit)
    expect(mockedSharePost).not.toHaveBeenCalled()
  })

  it('does not preview legacy metadata when the original is marked unavailable', async () => {
    const user = userEvent.setup()
    renderWithProviders(<PostCard post={post({
      sharedPost: {
        id: 10, author: { id: 1, fullName: 'Hidden author', role: 'CUSTOMER' },
        body: 'Hidden body', media: [], status: 'ACTIVE',
        createdAt: '2026-07-28T10:00:00Z', available: false,
      },
    })} />)
    await user.click(screen.getByRole('button', { name: 'Chia sẻ' }))
    expect(screen.queryByText('Hidden author')).not.toBeInTheDocument()
    expect(screen.queryByText('Hidden body')).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Chia sẻ ngay' })).toBeDisabled()
  })

  it('shows an available shared original normally', () => {
    renderWithProviders(<PostCard post={post({
      sharedPost: {
        id: 10, author: { id: 1, fullName: 'Original author', role: 'CUSTOMER' },
        body: 'Original body', media: [], status: 'ACTIVE',
        createdAt: '2026-07-28T10:00:00Z', available: true,
      },
    })} />)
    expect(screen.getByText('Original author')).toBeInTheDocument()
    expect(screen.getByText('Original body')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Xem bài gốc' })).toHaveAttribute('href', '/community/posts/10')
  })

  it('shares the root post with optional text through the share modal', async () => {
    const user = userEvent.setup()
    mockedSharePost.mockResolvedValue(post({ id: 42 }))
    renderWithProviders(<PostCard post={post()} />)

    await user.click(screen.getByRole('button', { name: 'Chia sẻ' }))
    expect(screen.getByRole('dialog', { name: 'Chia sẻ bài viết' }))
      .toBeInTheDocument()
    await user.type(
      screen.getByPlaceholderText('Bạn muốn nói gì về bài viết này?'),
      'Mời mọi người tham gia',
    )
    await user.click(screen.getByRole('button', { name: 'Chia sẻ ngay' }))

    await waitFor(() => expect(mockedSharePost).toHaveBeenCalledWith(41, {
      body: 'Mời mọi người tham gia',
    }))
    expect(screen.queryByRole('dialog', { name: 'Chia sẻ bài viết' }))
      .not.toBeInTheDocument()
  })

  it('loads the next cursor page without duplicating the current feed', async () => {
    const user = userEvent.setup()
    mockedGetFeed
      .mockResolvedValueOnce({
        content: [post({ id: 41 })],
        nextCursor: 'next-page',
        hasNext: true,
      })
      .mockResolvedValueOnce({
        content: [post({ id: 42, body: 'Bài viết trang kế tiếp' })],
        nextCursor: null,
        hasNext: false,
      })
    renderWithProviders(<CommunityFeedPage />)

    await user.click(await screen.findByRole('button', {
      name: 'Tải thêm bài viết',
    }))

    expect(await screen.findByText('Bài viết trang kế tiếp')).toBeInTheDocument()
    expect(mockedGetFeed).toHaveBeenNthCalledWith(2, 'next-page', 20)
    expect(screen.getAllByRole('article')).toHaveLength(2)
  })
})
