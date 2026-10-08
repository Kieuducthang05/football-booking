import type { Client, IFrame, IMessage } from '@stomp/stompjs'
import { useQueryClient } from '@tanstack/react-query'
import {
  useCallback,
  useEffect,
  useMemo,
  useRef,
  useState,
  type PropsWithChildren,
} from 'react'

import { useAuth } from '../../auth'
import { getAuthSessionGeneration, refreshAccessTokenOnce } from '../../../api/apiClient'
import { chatQueryKeys } from '../hooks/chatQueryKeys'
import { routeChatEvent } from '../services/chatEventRouter'
import { createChatStompClient } from '../services/stompClient'
import type {
  ChatConnectionState,
  ChatSocketError,
  ChatSocketEvent,
  ChatTypingPayload,
} from '../types/chat'
import { ChatContext } from './chatContext'

function parseFrame<TValue>(frame: IMessage): TValue {
  return JSON.parse(frame.body) as TValue
}

export function ChatProvider({ children }: PropsWithChildren) {
  const { accessToken, user } = useAuth()
  const queryClient = useQueryClient()
  const clientRef = useRef<Client | null>(null)
  const activeConversationRef = useRef<number | null>(null)
  const seenEventIdsRef = useRef(new Set<string>())
  const typingTimersRef = useRef(new Map<number, number>())
  const [connectionState, setConnectionState] =
    useState<ChatConnectionState>('DISCONNECTED')
  const [socketError, setSocketError] = useState<ChatSocketError>()
  const [typingByConversation, setTypingByConversation] = useState<
    Record<number, ChatTypingPayload | undefined>
  >({})

  const publishPresence = useCallback((client: Client) => {
    if (!client.connected) return
    client.publish({
      destination: '/app/chat.presence',
      body: JSON.stringify({
        activeConversationId: document.hidden
          ? null
          : activeConversationRef.current,
      }),
    })
  }, [])

  const clearTyping = useCallback((conversationId: number) => {
    const timer = typingTimersRef.current.get(conversationId)
    if (timer !== undefined) window.clearTimeout(timer)
    typingTimersRef.current.delete(conversationId)
    setTypingByConversation((current) => {
      if (!current[conversationId]) return current
      const next = { ...current }
      delete next[conversationId]
      return next
    })
  }, [])

  const handleTyping = useCallback((event: ChatSocketEvent) => {
    const payload = event.payload as ChatTypingPayload
    if (event.type === 'TYPING_STOPPED' || !payload.typing) {
      clearTyping(payload.conversationId)
      return
    }

    clearTyping(payload.conversationId)
    setTypingByConversation((current) => ({
      ...current,
      [payload.conversationId]: payload,
    }))
    const delay = Math.max(0, new Date(payload.expiresAt).getTime() - Date.now())
    const timer = window.setTimeout(
      () => clearTyping(payload.conversationId),
      delay,
    )
    typingTimersRef.current.set(payload.conversationId, timer)
  }, [clearTyping])

  useEffect(() => {
    if (!user || !accessToken) {
      setConnectionState('DISCONNECTED')
      setSocketError(undefined)
      return
    }

    let disposed = false
    const generation = getAuthSessionGeneration()
    const isCurrentSession = () => !disposed && generation === getAuthSessionGeneration()
    setConnectionState('CONNECTING')
    setSocketError(undefined)

    const handleEvent = (frame: IMessage) => {
      if (!isCurrentSession()) return
      try {
        const event = parseFrame<ChatSocketEvent>(frame)
        if (seenEventIdsRef.current.has(event.eventId)) return
        seenEventIdsRef.current.add(event.eventId)
        if (seenEventIdsRef.current.size > 2_000) {
          seenEventIdsRef.current.clear()
          seenEventIdsRef.current.add(event.eventId)
        }
        if (event.type === 'TYPING_STARTED' || event.type === 'TYPING_STOPPED') {
          handleTyping(event)
        } else {
          if (event.type === 'USER_BLOCKED' && event.conversationId) {
            clearTyping(event.conversationId)
          }
          routeChatEvent(queryClient, event, user.id)
        }
      } catch {
        setSocketError({
          code: 'INVALID_CHAT_EVENT',
          message: 'Không thể xử lý một cập nhật chat thời gian thực.',
        })
      }
    }

    const handleError = (frame: IMessage) => {
      if (!isCurrentSession()) return
      try {
        setSocketError(parseFrame<ChatSocketError>(frame))
      } catch {
        setSocketError({
          code: 'CHAT_EVENT_REJECTED',
          message: 'Máy chủ đã từ chối một thao tác chat.',
        })
      }
    }

    const handleStompError = (frame: IFrame) => {
      if (!isCurrentSession()) return
      setConnectionState('ERROR')
      setSocketError({
        code: 'CHAT_CONNECTION_REJECTED',
        message: frame.headers.message || 'Kết nối chat bị từ chối.',
      })
    }

    const client = createChatStompClient(accessToken, {
      onConnect: () => {
        if (!isCurrentSession()) return
        setConnectionState('CONNECTED')
        setSocketError(undefined)
        publishPresence(client)
        void queryClient.invalidateQueries({ queryKey: chatQueryKeys.all })
      },
      onEvent: handleEvent,
      onError: handleError,
      onStompError: handleStompError,
      onWebSocketClose: (event) => {
        if (!isCurrentSession()) return
        setConnectionState('RECONNECTING')
        if (event?.code === 1008) {
          void client.deactivate({ force: true })
          void refreshAccessTokenOnce()
        }
      },
      onWebSocketError: () => {
        if (isCurrentSession()) {
          setSocketError({
            code: 'CHAT_NETWORK_ERROR',
            message: 'Mất kết nối chat. Hệ thống đang tự kết nối lại.',
          })
        }
      },
    })
    clientRef.current = client
    client.activate()

    return () => {
      disposed = true
      if (clientRef.current === client) clientRef.current = null
      void client.deactivate({ force: true })
    }
  }, [
    accessToken,
    clearTyping,
    handleTyping,
    publishPresence,
    queryClient,
    user,
  ])

  useEffect(() => {
    if (user) return
    activeConversationRef.current = null
    seenEventIdsRef.current.clear()
    typingTimersRef.current.forEach((timer) => window.clearTimeout(timer))
    typingTimersRef.current.clear()
    setTypingByConversation({})
    queryClient.removeQueries({ queryKey: chatQueryKeys.all })
  }, [queryClient, user])

  useEffect(() => {
    return () => {
      typingTimersRef.current.forEach((timer) => window.clearTimeout(timer))
      typingTimersRef.current.clear()
    }
  }, [])

  useEffect(() => {
    const handleVisibility = () => {
      const client = clientRef.current
      if (client) publishPresence(client)
    }
    document.addEventListener('visibilitychange', handleVisibility)
    return () => document.removeEventListener('visibilitychange', handleVisibility)
  }, [publishPresence])

  const sendTyping = useCallback((conversationId: number, typing: boolean) => {
    const client = clientRef.current
    if (!client?.connected) return false
    client.publish({
      destination: '/app/chat.typing',
      body: JSON.stringify({ conversationId, typing }),
    })
    return true
  }, [])

  const setActiveConversation = useCallback((conversationId: number | null) => {
    activeConversationRef.current = conversationId
    const client = clientRef.current
    if (client) publishPresence(client)
  }, [publishPresence])

  const value = useMemo(() => ({
    connectionState,
    socketError,
    typingByConversation,
    sendTyping,
    setActiveConversation,
  }), [
    connectionState,
    sendTyping,
    setActiveConversation,
    socketError,
    typingByConversation,
  ])

  return <ChatContext.Provider value={value}>{children}</ChatContext.Provider>
}
