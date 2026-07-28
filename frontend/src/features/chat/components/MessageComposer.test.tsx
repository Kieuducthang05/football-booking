import { act, fireEvent, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'

import { MessageComposer } from './MessageComposer'

const mocks = vi.hoisted(() => ({
  upload: vi.fn(),
  deleteTemporary: vi.fn(),
  mutateAsync: vi.fn(),
  typingChanged: vi.fn(),
  typingStop: vi.fn(),
}))

vi.mock('../api/chatFileApi', () => ({
  uploadChatAttachment: mocks.upload,
  deleteTemporaryChatFile: mocks.deleteTemporary,
}))

vi.mock('../hooks/useChat', () => ({
  useChat: () => ({ connectionState: 'CONNECTED' }),
}))

vi.mock('../hooks/useMessages', () => ({
  useSendMessage: () => ({
    isPending: false,
    mutateAsync: mocks.mutateAsync,
    retry: vi.fn(),
  }),
}))

vi.mock('../hooks/useTyping', () => ({
  useTyping: () => ({
    changed: mocks.typingChanged,
    stop: mocks.typingStop,
  }),
}))

describe('MessageComposer', () => {
  it('locks when blocked and supports attachment progress plus retry', async () => {
    vi.clearAllMocks()
    const view = render(
      <MessageComposer
        conversationId={9}
        blocked
        blockedByOther
      />,
    )
    expect(screen.getByRole('status')).toHaveTextContent(
      'người này đã chặn tương tác',
    )
    expect(screen.queryByRole('textbox')).not.toBeInTheDocument()

    view.rerender(
      <MessageComposer
        conversationId={9}
        blocked={false}
        blockedByOther={false}
      />,
    )
    let rejectFirstUpload: (reason?: unknown) => void = () => undefined
    mocks.upload.mockImplementationOnce((
      _file: File,
      onProgress: (progress: number) => void,
    ) => new Promise((_resolve, reject) => {
      onProgress(35)
      rejectFirstUpload = reject
    }))
    const fileInput = view.container.querySelector<HTMLInputElement>(
      'input[type="file"]',
    )
    expect(fileInput).not.toBeNull()
    fireEvent.change(fileInput!, {
      target: {
        files: [new File(['rules'], 'rules.pdf', {
          type: 'application/pdf',
        })],
      },
    })
    expect(await screen.findByText('Đang tải 35%')).toBeInTheDocument()

    act(() => rejectFirstUpload(new Error('Upload interrupted')))
    expect(await screen.findByText('Upload interrupted')).toBeInTheDocument()

    mocks.upload.mockImplementationOnce(async (
      _file: File,
      onProgress: (progress: number) => void,
    ) => {
      onProgress(100)
      return {
        id: 71,
        purpose: 'CHAT_ATTACHMENT',
        status: 'TEMPORARY',
        originalFileName: 'rules.pdf',
        contentType: 'application/pdf',
        fileSize: 5,
        checksumSha256: null,
        expiresAt: '2026-07-29T10:00:00Z',
        attachedAt: null,
        createdAt: '2026-07-28T10:00:00Z',
        contentUrl: '/api/files/71/content',
      }
    })
    await userEvent.click(screen.getByRole('button', { name: 'Thử lại' }))
    expect(await screen.findByText('Đã tải lên')).toBeInTheDocument()

    await userEvent.type(screen.getByRole('textbox'), 'Xem tệp này')
    mocks.mutateAsync.mockResolvedValueOnce({})
    await userEvent.click(screen.getByRole('button', { name: 'Gửi' }))

    await waitFor(() => expect(mocks.mutateAsync).toHaveBeenCalledWith(
      expect.objectContaining({
        content: 'Xem tệp này',
        attachmentFileIds: [71],
        optimisticAttachments: [
          expect.objectContaining({
            id: 71,
            contentType: 'application/pdf',
          }),
        ],
      }),
    ))
    expect(mocks.typingStop).toHaveBeenCalled()
  })
})
