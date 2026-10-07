import {
  Client,
  ReconnectionTimeMode,
  type IFrame,
  type IMessage,
} from '@stomp/stompjs'

export interface ChatStompClientCallbacks {
  onConnect: () => void
  onEvent: (message: IMessage) => void
  onError: (message: IMessage) => void
  onStompError: (frame: IFrame) => void
  onWebSocketClose: (event?: CloseEvent) => void
  onWebSocketError: () => void
}

export function buildChatWebSocketUrl() {
  const configured = import.meta.env.VITE_CHAT_WS_URL?.trim()
  if (configured) return configured

  const fallbackOrigin = typeof window === 'undefined'
    ? 'http://localhost'
    : window.location.origin
  const apiBase = import.meta.env.VITE_API_BASE_URL?.trim()
  const origin = apiBase
    ? new URL(apiBase, fallbackOrigin).origin
    : fallbackOrigin
  return `${origin.replace(/^http/, 'ws')}/ws`
}

export function createChatStompClient(
  accessToken: string,
  callbacks: ChatStompClientCallbacks,
) {
  const client = new Client({
    brokerURL: buildChatWebSocketUrl(),
    connectHeaders: { Authorization: `Bearer ${accessToken}` },
    reconnectDelay: 1_000,
    reconnectTimeMode: ReconnectionTimeMode.EXPONENTIAL,
    maxReconnectDelay: 30_000,
    connectionTimeout: 10_000,
    heartbeatIncoming: 10_000,
    heartbeatOutgoing: 10_000,
    debug: () => undefined,
    onConnect: () => {
      client.subscribe('/user/queue/chat-events', callbacks.onEvent)
      client.subscribe('/user/queue/chat-errors', callbacks.onError)
      callbacks.onConnect()
    },
    onStompError: callbacks.onStompError,
    onWebSocketClose: callbacks.onWebSocketClose,
    onWebSocketError: callbacks.onWebSocketError,
  })
  return client
}
