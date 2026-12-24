import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'

import type { ChatMessage } from '../types/chat'
import { MessageBubble } from './MessageBubble'

const mocks = vi.hoisted(() => ({
  update: vi.fn().mockResolvedValue(undefined),
  remove: vi.fn().mockResolvedValue(undefined),
}))

vi.mock('../hooks/useMessages', () => ({
  useUpdateMessage: () => ({ mutateAsync: mocks.update, isPending: false }),
  useDeleteMessage: () => ({ mutateAsync: mocks.remove, isPending: false }),
}))
vi.mock('../../community/components/ReportContentModal', () => ({ ReportContentModal: () => null }))
vi.mock('./ChatAttachmentView', () => ({ ChatAttachmentView: () => null }))

function message(): ChatMessage {
  return {
    id: 42, conversationId: 7, senderId: 1, clientMessageId: 'test-message',
    type: 'TEXT', content: 'original', attachments: [], status: 'ACTIVE',
    editedAt: null, createdAt: new Date(Date.now() - 1000).toISOString(), mine: true,
  }
}

describe('MessageBubble interaction blocking', () => {
  afterEach(() => vi.clearAllMocks())

  it('prevents editing in a blocked conversation while retaining withdrawal', async () => {
    render(<MessageBubble message={message()} interactionBlocked onRetry={vi.fn()} />)
    await userEvent.click(screen.getByLabelText('Mở thao tác tin nhắn'))

    expect(screen.queryByRole('button', { name: 'Chỉnh sửa' })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Thu hồi' })).toBeInTheDocument()
    expect(mocks.update).not.toHaveBeenCalled()
  })

  it('cannot submit an edit draft after the relationship becomes blocked', async () => {
    const item = message()
    const view = render(<MessageBubble message={item} interactionBlocked={false} onRetry={vi.fn()} />)
    await userEvent.click(screen.getByLabelText('Mở thao tác tin nhắn'))
    await userEvent.click(screen.getByRole('button', { name: 'Chỉnh sửa' }))
    await userEvent.type(screen.getByRole('textbox'), ' replacement')

    view.rerender(<MessageBubble message={item} interactionBlocked onRetry={vi.fn()} />)

    expect(screen.queryByRole('button', { name: 'Lưu' })).not.toBeInTheDocument()
    expect(screen.queryByRole('textbox')).not.toBeInTheDocument()
    expect(mocks.update).not.toHaveBeenCalled()
  })

  it('still submits edits in an unblocked conversation', async () => {
    render(<MessageBubble message={message()} interactionBlocked={false} onRetry={vi.fn()} />)
    await userEvent.click(screen.getByLabelText('Mở thao tác tin nhắn'))
    await userEvent.click(screen.getByRole('button', { name: 'Chỉnh sửa' }))
    await userEvent.clear(screen.getByRole('textbox'))
    await userEvent.type(screen.getByRole('textbox'), 'replacement')
    await userEvent.click(screen.getByRole('button', { name: 'Lưu' }))

    await waitFor(() => expect(mocks.update).toHaveBeenCalledExactlyOnceWith({
      messageId: 42, content: 'replacement',
    }))
  })
})
