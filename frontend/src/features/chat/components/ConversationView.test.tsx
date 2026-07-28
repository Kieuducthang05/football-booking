import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'

import { useConversation } from '../hooks/useConversations'
import { ConversationView } from './ConversationView'

const { setActiveConversation } = vi.hoisted(() => ({
  setActiveConversation: vi.fn(),
}))

vi.mock('../hooks/useConversations', () => ({
  useConversation: vi.fn(),
}))

vi.mock('../hooks/useChat', () => ({
  useChat: () => ({
    setActiveConversation,
    typingByConversation: {},
  }),
}))

const mockedUseConversation = vi.mocked(useConversation)

afterEach(() => {
  vi.clearAllMocks()
})

describe('ConversationView authorization state', () => {
  it('shows a safe error and a route back when the conversation is unavailable', () => {
    mockedUseConversation.mockReturnValue({
      isPending: false,
      isError: true,
      error: new Error('Không tìm thấy tài nguyên'),
      refetch: vi.fn(),
    } as never)

    const view = render(
      <MemoryRouter>
        <ConversationView conversationId={91} />
      </MemoryRouter>,
    )

    expect(screen.getByText('Không thể mở cuộc trò chuyện')).toBeInTheDocument()
    expect(screen.getByText('Không tìm thấy tài nguyên')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Quay lại tin nhắn' }))
      .toHaveAttribute('href', '/messages')
    expect(setActiveConversation).toHaveBeenCalledWith(91)

    view.unmount()
    expect(setActiveConversation).toHaveBeenLastCalledWith(null)
  })
})
