import { act, renderHook } from '@testing-library/react'
import type { PropsWithChildren } from 'react'
import { afterEach, describe, expect, it, vi } from 'vitest'

import { ChatContext } from '../context/chatContext'
import type { ChatContextValue } from '../types/chat'
import { useTyping } from './useTyping'

afterEach(() => {
  vi.useRealTimers()
})

describe('useTyping', () => {
  it('throttles started events and automatically sends stop', () => {
    vi.useFakeTimers()
    const sendTyping = vi.fn().mockReturnValue(true)
    const value: ChatContextValue = {
      connectionState: 'CONNECTED',
      typingByConversation: {},
      sendTyping,
      setActiveConversation: vi.fn(),
    }
    const wrapper = ({ children }: PropsWithChildren) => (
      <ChatContext.Provider value={value}>{children}</ChatContext.Provider>
    )
    const { result } = renderHook(() => useTyping(12), { wrapper })

    act(() => {
      result.current.changed(true)
      result.current.changed(true)
      vi.advanceTimersByTime(1_500)
      result.current.changed(true)
    })
    expect(sendTyping.mock.calls.filter(([, typing]) => typing)).toHaveLength(1)

    act(() => vi.advanceTimersByTime(5_000))
    expect(sendTyping).toHaveBeenLastCalledWith(12, false)
  })
})
