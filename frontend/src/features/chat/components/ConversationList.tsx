import { useEffect, useMemo, useState } from 'react'
import { useNavigate } from 'react-router-dom'

import { resolveApiAssetUrl } from '../../../api/assetUrl'
import { EmptyState, ErrorMessage, LoadingSpinner } from '../../../components/ui'
import { useChatUsers } from '../hooks/useChatUsers'
import {
  useConversations,
  useCreateDirectConversation,
} from '../hooks/useConversations'
import { ConversationListItem } from './ConversationListItem'

interface ConversationListProps {
  selectedConversationId?: number
}

export function ConversationList({
  selectedConversationId,
}: ConversationListProps) {
  const navigate = useNavigate()
  const conversationsQuery = useConversations()
  const createConversation = useCreateDirectConversation()
  const [search, setSearch] = useState('')
  const [debouncedSearch, setDebouncedSearch] = useState('')
  const [actionError, setActionError] = useState<string>()
  const usersQuery = useChatUsers(debouncedSearch)

  useEffect(() => {
    const timer = window.setTimeout(
      () => setDebouncedSearch(search.trim()),
      300,
    )
    return () => window.clearTimeout(timer)
  }, [search])

  const conversations = useMemo(() => (
    conversationsQuery.data?.pages.flatMap((page) => page.content) ?? []
  ), [conversationsQuery.data])

  const startConversation = async (userId: number) => {
    if (createConversation.isPending) return
    setActionError(undefined)
    try {
      const conversation = await createConversation.mutateAsync({
        otherUserId: userId,
      })
      setSearch('')
      navigate(`/messages/${conversation.id}`)
    } catch (error) {
      setActionError(error instanceof Error
        ? error.message
        : 'Không thể mở cuộc trò chuyện.')
    }
  }

  return (
    <aside className="conversation-panel" aria-label="Danh sách trò chuyện">
      <header className="conversation-panel__header">
        <div>
          <p className="page-eyebrow">Trò chuyện</p>
          <h1>Tin nhắn</h1>
        </div>
        <label className="conversation-search">
          <span className="sr-only">Tìm người dùng để nhắn tin</span>
          <input
            type="search"
            value={search}
            placeholder="Tìm người dùng..."
            onChange={(event) => setSearch(event.target.value)}
          />
        </label>
      </header>

      {actionError && (
        <p className="conversation-panel__error" role="alert">{actionError}</p>
      )}

      {debouncedSearch.length >= 2 ? (
        <div className="chat-user-search-results">
          <p className="chat-user-search-results__label">Kết quả tìm kiếm</p>
          {usersQuery.isPending ? (
            <LoadingSpinner label="Đang tìm người dùng..." />
          ) : usersQuery.isError ? (
            <ErrorMessage
              message={usersQuery.error instanceof Error
                ? usersQuery.error.message
                : 'Không thể tìm người dùng.'}
              onRetry={() => void usersQuery.refetch()}
            />
          ) : usersQuery.data?.content.length ? (
            usersQuery.data.content.map((chatUser) => (
              <button
                className="chat-user-result"
                type="button"
                key={chatUser.id}
                disabled={createConversation.isPending}
                onClick={() => void startConversation(chatUser.id)}
              >
                <span className="chat-avatar" aria-hidden="true">
                  {chatUser.avatarUrl
                    ? <img src={resolveApiAssetUrl(chatUser.avatarUrl)} alt="" />
                    : chatUser.fullName.charAt(0).toLocaleUpperCase('vi-VN')}
                </span>
                <span>
                  <strong>{chatUser.fullName}</strong>
                  <small>{chatUser.role}</small>
                </span>
              </button>
            ))
          ) : (
            <p className="conversation-panel__muted">Không tìm thấy người dùng phù hợp.</p>
          )}
        </div>
      ) : (
        <div className="conversation-list">
          {conversationsQuery.isPending ? (
            <LoadingSpinner label="Đang tải cuộc trò chuyện..." />
          ) : conversationsQuery.isError ? (
            <ErrorMessage
              message={conversationsQuery.error instanceof Error
                ? conversationsQuery.error.message
                : 'Không thể tải danh sách trò chuyện.'}
              onRetry={() => void conversationsQuery.refetch()}
            />
          ) : conversations.length === 0 ? (
            <EmptyState
              title="Chưa có cuộc trò chuyện"
              description="Tìm một người dùng hoặc mở chat từ trang sân và cộng đồng."
            />
          ) : (
            <>
              {conversations.map((conversation) => (
                <ConversationListItem
                  key={conversation.id}
                  conversation={conversation}
                  selected={conversation.id === selectedConversationId}
                />
              ))}
              {conversationsQuery.hasNextPage && (
                <button
                  className="conversation-list__more"
                  type="button"
                  disabled={conversationsQuery.isFetchingNextPage}
                  onClick={() => void conversationsQuery.fetchNextPage()}
                >
                  {conversationsQuery.isFetchingNextPage
                    ? 'Đang tải...'
                    : 'Xem thêm cuộc trò chuyện'}
                </button>
              )}
            </>
          )}
        </div>
      )}
    </aside>
  )
}
