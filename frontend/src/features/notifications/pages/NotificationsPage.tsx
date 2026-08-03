import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'

import { PageContainer } from '../../../components/layout'
import {
  EmptyState,
  ErrorMessage,
  LoadingSpinner,
  Pagination,
} from '../../../components/ui'
import { useAuth, type UserRole } from '../../auth'
import { getMyPayment } from '../../payments/api/paymentApi'
import {
  useMarkAllNotificationsRead,
  useMarkNotificationRead,
  useNotifications,
  useUnreadNotificationCount,
} from '../hooks/useNotifications'
import type { Notification } from '../types/notification'

const notificationTypeLabels: Record<Notification['type'], string> = {
  STADIUM_APPLICATION_SUBMITTED: 'Hồ sơ địa điểm mới',
  STADIUM_APPLICATION_APPROVED: 'Hồ sơ địa điểm được duyệt',
  STADIUM_APPLICATION_REJECTED: 'Hồ sơ địa điểm bị từ chối',
  STADIUM_APPROVED: 'Địa điểm đã được duyệt (lịch sử)',
  STADIUM_REJECTED: 'Địa điểm đã bị từ chối (lịch sử)',
  BOOKING_CREATED: 'Booking mới',
  BOOKING_CONFIRMED: 'Booking được xác nhận',
  BOOKING_REJECTED: 'Booking bị từ chối',
  BOOKING_COMPLETED: 'Booking hoàn thành',
  BOOKING_CANCELLED: 'Booking đã hủy',
  BOOKING_STATUS_CHANGED: 'Trạng thái booking',
  PAYMENT_PAID: 'Thanh toán thành công',
  PAYMENT_FAILED: 'Thanh toán thất bại',
  PAYMENT_CANCELLED: 'Thanh toán đã hủy',
  PAYMENT_REFUNDED: 'Đã hoàn tiền',
  POST_COMMENTED: 'Bình luận mới',
  COMMENT_REPLIED: 'Trả lời bình luận',
  POST_SHARED: 'Bài viết được chia sẻ',
  POST_REACTED: 'Cảm xúc mới',
  COMMUNITY_CONTENT_MODERATED: 'Cập nhật kiểm duyệt',
  CONTENT_REPORT_RESOLVED: 'Kết quả báo cáo',
  CHAT_MESSAGE_RECEIVED: 'Tin nhắn mới',
}

function formatNotificationTime(value: string) {
  return new Intl.DateTimeFormat('vi-VN', {
    dateStyle: 'medium',
    timeStyle: 'short',
  }).format(new Date(value))
}

function getBookingPath(role: UserRole, bookingId: number) {
  if (role === 'CUSTOMER') return `/bookings/${bookingId}`
  if (role === 'OWNER' || role === 'OWNER_STAFF') return `/owner/bookings/${bookingId}`
  return undefined
}

export function getDirectDestination(notification: Notification, role: UserRole) {
  if (!notification.referenceId) return undefined

  if (notification.referenceType === 'BOOKING') {
    return getBookingPath(role, notification.referenceId)
  }

  if (notification.referenceType === 'STADIUM' && role === 'OWNER') {
    return `/owner/stadiums/${notification.referenceId}`
  }

  if (notification.referenceType === 'STADIUM_APPLICATION') {
    return role === 'ADMIN'
      ? `/admin/stadium-applications/${notification.referenceId}`
      : '/stadium-application'
  }

  if (notification.referenceType === 'COMMUNITY_POST') {
    return `/community/posts/${notification.referenceId}`
  }

  if (notification.referenceType === 'CHAT_CONVERSATION') {
    return `/messages/${notification.referenceId}`
  }

  return undefined
}

function getOpenLabel(notification: Notification) {
  if (notification.referenceType === 'STADIUM_APPLICATION') return 'Xem hồ sơ địa điểm'
  if (notification.referenceType === 'COMMUNITY_POST') return 'Xem bài viết'
  if (notification.referenceType === 'CHAT_CONVERSATION') return 'Mở trò chuyện'
  return 'Xem booking'
}

function canResolvePaymentDestination(notification: Notification, role: UserRole) {
  return role === 'CUSTOMER'
    && notification.referenceType === 'PAYMENT'
    && Boolean(notification.referenceId)
}

export function NotificationsPage() {
  const navigate = useNavigate()
  const { user } = useAuth()
  const [page, setPage] = useState(0)
  const [unreadOnly, setUnreadOnly] = useState(false)
  const [actionError, setActionError] = useState<string>()
  const [openingId, setOpeningId] = useState<number>()
  const filters = { unread: unreadOnly || undefined, page, size: 10 }
  const notificationsQuery = useNotifications(filters)
  const unreadCountQuery = useUnreadNotificationCount()
  const markReadMutation = useMarkNotificationRead()
  const markAllMutation = useMarkAllNotificationsRead()

  useEffect(() => {
    setPage(0)
  }, [unreadOnly])

  if (!user) return null

  const openNotification = async (notification: Notification) => {
    if (openingId !== undefined) return

    setActionError(undefined)
    setOpeningId(notification.id)
    try {
      if (!notification.readAt) {
        await markReadMutation.mutateAsync(notification.id)
      }

      const directDestination = getDirectDestination(notification, user.role)
      if (directDestination) {
        navigate(directDestination)
        return
      }

      if (canResolvePaymentDestination(notification, user.role)) {
        const payment = await getMyPayment(notification.referenceId!)
        navigate(`/bookings/${payment.bookingId}`)
      }
    } catch (error) {
      setActionError(error instanceof Error
        ? error.message
        : 'Không thể mở thông báo này.')
    } finally {
      setOpeningId(undefined)
    }
  }

  const markAllRead = async () => {
    if (markAllMutation.isPending) return

    setActionError(undefined)
    try {
      await markAllMutation.mutateAsync()
    } catch (error) {
      setActionError(error instanceof Error
        ? error.message
        : 'Không thể đánh dấu tất cả là đã đọc.')
    }
  }

  const markNotificationOnly = async (notificationId: number) => {
    if (markReadMutation.isPending) return

    setActionError(undefined)
    try {
      await markReadMutation.mutateAsync(notificationId)
    } catch (error) {
      setActionError(error instanceof Error
        ? error.message
        : 'Không thể đánh dấu thông báo là đã đọc.')
    }
  }

  const notificationsPage = notificationsQuery.data
  const unreadCount = unreadCountQuery.data ?? 0

  return (
    <PageContainer className="notifications-page">
      <header className="customer-page-header notification-page-header">
        <div>
          <p className="page-eyebrow">Notification</p>
          <h1>Thông báo</h1>
          <p>
            {unreadCount > 0
              ? `Bạn có ${unreadCount} thông báo chưa đọc.`
              : 'Bạn đã đọc tất cả thông báo.'}
          </p>
        </div>
        <button
          className="button button--secondary"
          type="button"
          disabled={unreadCount === 0 || markAllMutation.isPending}
          onClick={() => void markAllRead()}
        >
          {markAllMutation.isPending ? 'Đang cập nhật...' : 'Đánh dấu tất cả đã đọc'}
        </button>
      </header>

      <div className="notification-filters">
        <button
          className={!unreadOnly ? 'notification-filter--active' : ''}
          type="button"
          onClick={() => setUnreadOnly(false)}
        >
          Tất cả
        </button>
        <button
          className={unreadOnly ? 'notification-filter--active' : ''}
          type="button"
          onClick={() => setUnreadOnly(true)}
        >
          Chưa đọc {unreadCount > 0 && `(${unreadCount})`}
        </button>
      </div>

      {actionError && (
        <ErrorMessage title="Thao tác chưa thành công" message={actionError} />
      )}

      {notificationsQuery.isPending ? (
        <LoadingSpinner label="Đang tải thông báo..." size="large" />
      ) : notificationsQuery.isError ? (
        <ErrorMessage
          message={notificationsQuery.error instanceof Error
            ? notificationsQuery.error.message
            : 'Không thể tải danh sách thông báo.'}
          onRetry={() => void notificationsQuery.refetch()}
        />
      ) : !notificationsPage || notificationsPage.content.length === 0 ? (
        <EmptyState
          title={unreadOnly ? 'Không có thông báo chưa đọc' : 'Chưa có thông báo'}
          description={unreadOnly
            ? 'Các thông báo mới sẽ xuất hiện tại đây.'
            : 'Bạn sẽ nhận cập nhật về booking, thanh toán và tài khoản tại đây.'}
        />
      ) : (
        <>
          <div className="notification-list">
            {notificationsPage.content.map((notification) => {
              const canOpen = Boolean(getDirectDestination(notification, user.role))
                || canResolvePaymentDestination(notification, user.role)

              return (
                <article
                  className={`notification-card ${notification.readAt ? '' : 'notification-card--unread'}`}
                  key={notification.id}
                >
                  <div className="notification-card__content">
                    <div className="notification-card__meta">
                      <span>{notificationTypeLabels[notification.type]}</span>
                      <time dateTime={notification.createdAt}>
                        {formatNotificationTime(notification.createdAt)}
                      </time>
                    </div>
                    <h2>{notification.title}</h2>
                    <p>{notification.message}</p>
                  </div>
                  <div className="notification-card__actions">
                    {!notification.readAt && (
                      <button
                        className="button button--secondary"
                        type="button"
                        disabled={markReadMutation.isPending || openingId !== undefined}
                        onClick={() => void markNotificationOnly(notification.id)}
                      >
                        Đánh dấu đã đọc
                      </button>
                    )}
                    {canOpen && (
                      <button
                        className="button"
                        type="button"
                        disabled={openingId !== undefined}
                        onClick={() => void openNotification(notification)}
                      >
                        {openingId === notification.id
                          ? 'Đang mở...'
                          : getOpenLabel(notification)}
                      </button>
                    )}
                  </div>
                </article>
              )
            })}
          </div>
          <Pagination
            currentPage={notificationsPage.page + 1}
            totalPages={notificationsPage.totalPages}
            onPageChange={(nextPage) => setPage(nextPage - 1)}
          />
        </>
      )}
    </PageContainer>
  )
}
