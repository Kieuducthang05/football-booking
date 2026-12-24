import {
  useCallback,
  useEffect,
  useLayoutEffect,
  useMemo,
  useRef,
  useState,
  type UIEvent,
} from 'react'

import { EmptyState, ErrorMessage, LoadingSpinner } from '../../../components/ui'
import { useMarkConversationRead } from '../hooks/useMarkConversationRead'
import { useMessages, useSendMessage } from '../hooks/useMessages'
import type { ChatConversation } from '../types/chat'
import { isServerChatMessage } from '../types/chat'
import { MessageBubble } from './MessageBubble'

interface MessageListProps {
  conversation: ChatConversation
}

export function MessageList({ conversation }: MessageListProps) {
  const messagesQuery = useMessages(conversation.id)
  const sendMessage = useSendMessage(conversation.id)
  const markRead = useMarkConversationRead(conversation.id)
  const scrollerRef = useRef<HTMLDivElement>(null)
  const initialScrollRef = useRef(false)
  const isAtBottomRef = useRef(true)
  const previousLatestRef = useRef<string | undefined>(undefined)
  const lastReadRequestRef = useRef<number | undefined>(undefined)
  const [showNewMessageButton, setShowNewMessageButton] = useState(false)

  const messages = useMemo(() => (
    messagesQuery.data?.pages
      .slice()
      .reverse()
      .flatMap((page) => page.content) ?? []
  ), [messagesQuery.data])
  const latestServerMessage = [...messages]
    .reverse()
    .find(isServerChatMessage)
  const lastMine = [...messages]
    .reverse()
    .find((message) => message.mine && isServerChatMessage(message))
  const latestKey = messages.at(-1)?.clientMessageId

  useLayoutEffect(() => {
    const scroller = scrollerRef.current
    if (!scroller || !latestKey) return

    if (!initialScrollRef.current) {
      scroller.scrollTop = scroller.scrollHeight
      initialScrollRef.current = true
    } else if (
      latestKey !== previousLatestRef.current
      && isAtBottomRef.current
    ) {
      scroller.scrollTop = scroller.scrollHeight
      setShowNewMessageButton(false)
    } else if (latestKey !== previousLatestRef.current) {
      setShowNewMessageButton(true)
    }
    previousLatestRef.current = latestKey
  }, [latestKey])

  const markNewestRead = useCallback(() => {
    if (
      document.hidden
      || !latestServerMessage
      || conversation.unreadCount === 0
      || markRead.isPending
      || lastReadRequestRef.current === latestServerMessage.id
    ) {
      return
    }
    lastReadRequestRef.current = latestServerMessage.id
    markRead.mutate(latestServerMessage.id, {
      onError: () => {
        lastReadRequestRef.current = undefined
      },
    })
  }, [conversation.unreadCount, latestServerMessage, markRead])

  useEffect(() => {
    markNewestRead()
  }, [markNewestRead])

  useEffect(() => {
    document.addEventListener('visibilitychange', markNewestRead)
    return () => document.removeEventListener('visibilitychange', markNewestRead)
  }, [markNewestRead])

  const loadOlder = async () => {
    const scroller = scrollerRef.current
    if (
      !scroller
      || !messagesQuery.hasNextPage
      || messagesQuery.isFetchingNextPage
    ) {
      return
    }
    const oldHeight = scroller.scrollHeight
    const oldTop = scroller.scrollTop
    await messagesQuery.fetchNextPage()
    window.requestAnimationFrame(() => {
      scroller.scrollTop = oldTop + scroller.scrollHeight - oldHeight
    })
  }

  const handleScroll = (event: UIEvent<HTMLDivElement>) => {
    const element = event.currentTarget
    const distanceFromBottom =
      element.scrollHeight - element.scrollTop - element.clientHeight
    isAtBottomRef.current = distanceFromBottom < 80
    if (isAtBottomRef.current) setShowNewMessageButton(false)
    if (element.scrollTop < 80) void loadOlder()
  }

  if (messagesQuery.isPending) {
    return (
      <div className="message-list-state">
        <LoadingSpinner label="Đang tải tin nhắn..." size="large" />
      </div>
    )
  }

  if (messagesQuery.isError) {
    return (
      <div className="message-list-state">
        <ErrorMessage
          message={messagesQuery.error instanceof Error
            ? messagesQuery.error.message
            : 'Không thể tải lịch sử tin nhắn.'}
          onRetry={() => void messagesQuery.refetch()}
        />
      </div>
    )
  }

  return (
    <div className="message-list-wrap">
      <div
        className="message-list"
        ref={scrollerRef}
        onScroll={handleScroll}
      >
        {messagesQuery.hasNextPage && (
          <button
            className="message-list__older"
            type="button"
            disabled={messagesQuery.isFetchingNextPage}
            onClick={() => void loadOlder()}
          >
            {messagesQuery.isFetchingNextPage
              ? 'Đang tải...'
              : 'Tải tin nhắn cũ hơn'}
          </button>
        )}
        {messages.length === 0 ? (
          <EmptyState
            title="Bắt đầu cuộc trò chuyện"
            description={`Gửi lời chào tới ${conversation.otherParticipant.fullName}.`}
          />
        ) : (
          messages.map((message) => {
            const showReadReceipt = Boolean(
              isServerChatMessage(message)
              && message.id === lastMine?.id
              && conversation.otherParticipantLastReadMessageId
              && conversation.otherParticipantLastReadMessageId >= message.id,
            )
            return (
              <MessageBubble
                key={`${message.senderId}:${message.clientMessageId}`}
                message={message}
                showReadReceipt={showReadReceipt}
                interactionBlocked={conversation.blocked}
                onRetry={sendMessage.retry}
              />
            )
          })
        )}
      </div>
      {showNewMessageButton && (
        <button
          className="message-list__new"
          type="button"
          onClick={() => {
            const scroller = scrollerRef.current
            if (scroller) scroller.scrollTop = scroller.scrollHeight
            isAtBottomRef.current = true
            setShowNewMessageButton(false)
          }}
        >
          Tin nhắn mới
        </button>
      )}
    </div>
  )
}
