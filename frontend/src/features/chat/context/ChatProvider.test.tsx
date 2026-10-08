import type { Client } from '@stomp/stompjs'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, render, screen, waitFor } from '@testing-library/react'
import type { PropsWithChildren } from 'react'
import { describe, expect, it, vi } from 'vitest'

import {
  AuthContext,
  type AuthContextValue,
} from '../../auth/authContext'
import { chatQueryKeys } from '../hooks/chatQueryKeys'
import { useChat } from '../hooks/useChat'
import {
  createChatStompClient,
  type ChatStompClientCallbacks,
} from '../services/stompClient'
import { ChatProvider } from './ChatProvider'
import { advanceAuthSession, refreshAccessTokenOnce } from '../../../api/apiClient'

vi.mock('../../../api/apiClient', async (importOriginal) => ({
  ...await importOriginal<typeof import('../../../api/apiClient')>(),
  refreshAccessTokenOnce: vi.fn(),
}))

vi.mock('../services/stompClient', () => ({
  createChatStompClient: vi.fn(),
}))

const mockedCreateClient = vi.mocked(createChatStompClient)

function Probe() {
  const { connectionState } = useChat()
  return <span>{connectionState}</span>
}

const user = {
  id: 4,
  email: 'owner@example.com',
  fullName: 'Owner',
  phone: null,
  role: 'OWNER' as const,
  status: 'ACTIVE' as const,
  createdAt: '2026-07-28T00:00:00Z',
}

function authValue(accessToken: string | null): AuthContextValue {
  return {
    user: accessToken ? user : null,
    accessToken,
    isAuthenticated: Boolean(accessToken),
    isLoading: false,
    login: vi.fn(),
    logout: vi.fn(),
  }
}

describe('ChatProvider connection lifecycle', () => {

  it('refreshes authentication and stops retries with the expired token on policy closure', async () => {
    vi.clearAllMocks()
    vi.mocked(refreshAccessTokenOnce).mockResolvedValue('fresh-token')
    let callbacks: ChatStompClientCallbacks | undefined
    const client = { activate: vi.fn(), deactivate: vi.fn().mockResolvedValue(undefined), connected: true, publish: vi.fn() }
    mockedCreateClient.mockImplementation((_token, handlers) => {
      callbacks = handlers
      return client as unknown as Client
    })
    const queryClient = new QueryClient()
    render(
      <QueryClientProvider client={queryClient}>
        <AuthContext.Provider value={authValue('expired-token')}>
          <ChatProvider><Probe /></ChatProvider>
        </AuthContext.Provider>
      </QueryClientProvider>,
    )
    act(() => callbacks?.onWebSocketClose(new CloseEvent('close', { code: 1008 })))
    await waitFor(() => expect(refreshAccessTokenOnce).toHaveBeenCalledOnce())
    expect(client.deactivate).toHaveBeenCalledWith({ force: true })
    vi.mocked(refreshAccessTokenOnce).mockClear()
    advanceAuthSession()
    act(() => {
      callbacks?.onWebSocketClose(new CloseEvent('close', { code: 1008 }))
      callbacks?.onEvent({ body: JSON.stringify({ eventId: 'late-before-cleanup', type: 'CONVERSATION_UPDATED', payload: { id: 9, title: 'old-secret', unreadCount: 1 } }) } as never)
    })
    expect(refreshAccessTokenOnce).not.toHaveBeenCalled()
    expect(queryClient.getQueryData(chatQueryKeys.conversation(9))).toBeUndefined()
  })

  it('keeps one client across rerenders, reconnects for a new token and clears cache on logout', async () => {
    vi.clearAllMocks()
    const callbacks: ChatStompClientCallbacks[] = []
    const clients: Array<{
      activate: ReturnType<typeof vi.fn>
      deactivate: ReturnType<typeof vi.fn>
      publish: ReturnType<typeof vi.fn>
      connected: boolean
    }> = []
    mockedCreateClient.mockImplementation((_token, handlers) => {
      callbacks.push(handlers)
      const client = {
        activate: vi.fn(),
        deactivate: vi.fn().mockResolvedValue(undefined),
        publish: vi.fn(),
        connected: true,
      }
      clients.push(client)
      return client as unknown as Client
    })

    const queryClient = new QueryClient({
      defaultOptions: { queries: { retry: false } },
    })
    const invalidateQueries = vi.spyOn(queryClient, 'invalidateQueries')
    queryClient.setQueryData(chatQueryKeys.unreadTotal(), 5)

    function Tree({
      auth,
      children,
    }: PropsWithChildren<{ auth: AuthContextValue }>) {
      return (
        <QueryClientProvider client={queryClient}>
          <AuthContext.Provider value={auth}>
            <ChatProvider>{children}</ChatProvider>
          </AuthContext.Provider>
        </QueryClientProvider>
      )
    }

    const view = render(
      <Tree auth={authValue('token-1')}>
        <Probe />
      </Tree>,
    )
    expect(mockedCreateClient).toHaveBeenCalledTimes(1)
    expect(clients[0].activate).toHaveBeenCalledTimes(1)

    view.rerender(
      <Tree auth={authValue('token-1')}>
        <Probe />
      </Tree>,
    )
    expect(mockedCreateClient).toHaveBeenCalledTimes(1)

    act(() => callbacks[0].onConnect())
    expect(screen.getByText('CONNECTED')).toBeInTheDocument()
    expect(invalidateQueries).toHaveBeenCalledWith({
      queryKey: chatQueryKeys.all,
    })

    act(() => callbacks[0].onWebSocketClose())
    expect(screen.getByText('RECONNECTING')).toBeInTheDocument()
    act(() => callbacks[0].onConnect())
    expect(screen.getByText('CONNECTED')).toBeInTheDocument()
    expect(invalidateQueries).toHaveBeenCalledTimes(2)

    view.rerender(
      <Tree auth={authValue('token-2')}>
        <Probe />
      </Tree>,
    )
    await waitFor(() => expect(clients[0].deactivate).toHaveBeenCalledWith({
      force: true,
    }))
    expect(mockedCreateClient).toHaveBeenCalledTimes(2)

    view.rerender(
      <Tree auth={authValue(null)}>
        <Probe />
      </Tree>,
    )
    await waitFor(() => expect(clients[1].deactivate).toHaveBeenCalled())
    expect(queryClient.getQueryData(chatQueryKeys.unreadTotal())).toBeUndefined()
    expect(screen.getByText('DISCONNECTED')).toBeInTheDocument()
    act(() => {
      callbacks[0].onStompError({ headers: { message: 'stale error' } } as never)
      callbacks[0].onError({ body: JSON.stringify({ code: 'OLD_ERROR', message: 'stale' }) } as never)
      callbacks[0].onEvent({ body: JSON.stringify({ eventId: 'old-event', type: 'CONVERSATION_UPDATED', payload: { id: 8, title: 'private conversation', unreadCount: 99 } }) } as never)
    })
    expect(screen.getByText('DISCONNECTED')).toBeInTheDocument()
    expect(queryClient.getQueryData(chatQueryKeys.unreadTotal())).toBeUndefined()
    expect(queryClient.getQueryData(chatQueryKeys.conversation(8))).toBeUndefined()
  })
})
