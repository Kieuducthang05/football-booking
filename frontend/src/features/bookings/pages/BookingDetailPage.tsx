import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'

import { ApiError } from '../../../api/apiError'
import { PageContainer } from '../../../components/layout'
import {
  ConfirmDialog,
  ErrorMessage,
  LoadingSpinner,
  ToastViewport,
  type ToastItem,
} from '../../../components/ui'
import {
  BookingStatusBadge,
  canCancelBooking,
  formatBookingDate,
  formatBookingPrice,
  formatBookingTime,
} from '../components'
import { CancellationAction } from '../components/CancellationAction'
import { BookingPaymentPanel } from '../../payments'
import { BookingReviewPanel } from '../../reviews'
import { useCancelMyBooking, useMyBooking } from '../hooks/useBooking'

function readBookingId(value: string | undefined) {
  if (!value) return undefined
  const bookingId = Number(value)
  return Number.isSafeInteger(bookingId) && bookingId > 0 ? bookingId : undefined
}

function formatCreatedAt(value: string) {
  return new Intl.DateTimeFormat('vi-VN', {
    timeZone: 'Asia/Ho_Chi_Minh',
    dateStyle: 'medium',
    timeStyle: 'short',
  }).format(new Date(value))
}

export function BookingDetailPage() {
  const { id } = useParams()
  const bookingId = readBookingId(id)
  const bookingQuery = useMyBooking(bookingId)
  const cancelMutation = useCancelMyBooking()
  const [isCancelOpen, setIsCancelOpen] = useState(false)
  const [toasts, setToasts] = useState<ToastItem[]>([])

  const showToast = (toast: Omit<ToastItem, 'id'>) => {
    setToasts([{ ...toast, id: crypto.randomUUID() }])
  }

  const closeCancelDialog = () => {
    if (!cancelMutation.isPending) setIsCancelOpen(false)
  }

  const confirmCancel = async () => {
    if (!bookingId || cancelMutation.isPending) return

    try {
      await cancelMutation.mutateAsync(bookingId)
      setIsCancelOpen(false)
      showToast({
        title: 'Đã hủy booking',
        message: 'Trạng thái booking đã được cập nhật.',
        variant: 'success',
      })
    } catch (error) {
      const message = error instanceof ApiError && error.code === 'BOOKING_CANNOT_BE_CANCELLED'
        ? 'Booking đã đổi trạng thái và không còn có thể hủy.'
        : error instanceof Error
          ? error.message
          : 'Không thể hủy booking vào lúc này.'
      showToast({
        title: 'Hủy booking chưa thành công',
        message,
        variant: 'error',
      })
    }
  }

  if (!bookingId) {
    return (
      <PageContainer className="booking-detail-page">
        <ErrorMessage title="Booking không hợp lệ" message="Mã booking trên đường dẫn không hợp lệ." />
        <Link className="booking-detail-page__back" to="/bookings">← Về danh sách booking</Link>
      </PageContainer>
    )
  }

  if (bookingQuery.isPending) {
    return (
      <PageContainer className="booking-detail-page">
        <LoadingSpinner label="Đang tải chi tiết booking..." size="large" />
      </PageContainer>
    )
  }

  if (bookingQuery.isError || !bookingQuery.data) {
    const message = bookingQuery.error instanceof Error
      ? bookingQuery.error.message
      : 'Không thể tải chi tiết booking.'
    return (
      <PageContainer className="booking-detail-page">
        <ErrorMessage message={message} onRetry={() => void bookingQuery.refetch()} />
        <Link className="booking-detail-page__back" to="/bookings">← Về danh sách booking</Link>
      </PageContainer>
    )
  }

  const booking = bookingQuery.data
  const fixed = booking.pricingMode === 'FIXED_SLOT'
  const isCancellable = canCancelBooking(booking.status) && (fixed
    ? booking.allowedActions?.includes('CANCEL') && (
      booking.source === 'ONLINE_BOOKING' && booking.status === 'PENDING_PAYMENT'
      || booking.status === 'CONFIRMED' && (booking.source === 'OFFLINE_BOOKING' || booking.source === 'ONLINE_BOOKING')
    )
    : booking.allowedActions == null || booking.allowedActions.includes('CANCEL'))

  return (
    <PageContainer className="booking-detail-page">
      <nav className="breadcrumbs" aria-label="Điều hướng">
        <Link to="/bookings">Booking của tôi</Link>
        <span aria-hidden="true">/</span>
        <span>{booking.bookingCode}</span>
      </nav>

      <section className="booking-detail-card" aria-labelledby="booking-detail-title">
        <header className="booking-detail-card__header">
          <div>
            <p className="page-eyebrow">Chi tiết booking</p>
            <h1 id="booking-detail-title">{booking.bookingCode}</h1>
            <p>Tạo lúc {formatCreatedAt(booking.createdAt)}</p>
          </div>
          <BookingStatusBadge status={booking.status} />
        </header>

        <div className="booking-detail-grid">
          <section aria-labelledby="booking-schedule-title">
            <h2 id="booking-schedule-title">Thông tin lịch đặt</h2>
            <dl>
              <div><dt>Sân</dt><dd>#{booking.fieldId}</dd></div>
              <div><dt>Ngày đặt</dt><dd>{formatBookingDate(booking.bookingDate)}</dd></div>
              <div>
                <dt>Khung giờ</dt>
                <dd>{formatBookingTime(booking.startTime)} – {formatBookingTime(booking.endTime)}</dd>
              </div>
              <div>
                <dt>{booking.pricingMode === 'FIXED_SLOT' ? 'Giá ca đã chốt' : 'Đơn giá'}</dt>
                <dd>{formatBookingPrice(
                  booking.fixedSlotPrice ?? booking.unitPrice,
                )}</dd>
              </div>
              {booking.durationMinutes != null && (
                <div><dt>Thời lượng ca</dt><dd>{booking.durationMinutes} phút</dd></div>
              )}
              <div className="booking-detail-grid__total">
                <dt>Tổng tiền</dt>
                <dd>{formatBookingPrice(booking.totalPrice)}</dd>
              </div>
            </dl>
          </section>

          <section aria-labelledby="booking-contact-title">
            <h2 id="booking-contact-title">Thông tin liên hệ</h2>
            <dl>
              <div><dt>Họ tên</dt><dd>{booking.contactName}</dd></div>
              <div><dt>Số điện thoại</dt><dd>{booking.contactPhone}</dd></div>
              <div>
                <dt>Ghi chú</dt>
                <dd>{booking.notes || 'Không có ghi chú'}</dd>
              </div>
            </dl>
          </section>
        </div>

        {fixed && booking.status === 'CONFIRMED' && booking.cancellationPolicySnapshot === null && (
          <p>Booking thiếu chính sách hủy tại thời điểm đặt.</p>
        )}
        <footer className="booking-detail-card__actions">
          <Link className="button button--secondary" to="/bookings">Về danh sách</Link>
          {isCancellable && booking.pricingMode === 'FIXED_SLOT' && (
            <CancellationAction key={booking.id} bookingId={booking.id} />
          )}
          {isCancellable && booking.pricingMode !== 'FIXED_SLOT' && (
            <button
              className="button button--danger-outline"
              type="button"
              onClick={() => setIsCancelOpen(true)}
            >
              Hủy booking
            </button>
          )}
        </footer>
      </section>

      <BookingPaymentPanel
        bookingId={booking.id}
        bookingStatus={booking.status}
        source={booking.source}
        expiresAt={booking.expiresAt}
        serverTime={booking.serverTime}
        allowedActions={booking.allowedActions ?? (fixed ? [] : undefined)}
      />

      {booking.status === 'COMPLETED' && (
        <BookingReviewPanel bookingId={booking.id} />
      )}

      <ConfirmDialog
        isOpen={isCancelOpen && !!isCancellable && !fixed}
        title="Xác nhận hủy booking"
        message={`Bạn có chắc muốn hủy booking ${booking.bookingCode}? Hành động này không thể hoàn tác.`}
        confirmLabel="Hủy booking"
        cancelLabel="Giữ booking"
        isDangerous
        isLoading={cancelMutation.isPending}
        onCancel={closeCancelDialog}
        onConfirm={() => void confirmCancel()}
      />
      <ToastViewport
        toasts={toasts}
        onDismiss={(toastId) => setToasts((items) => items.filter((item) => item.id !== toastId))}
      />
    </PageContainer>
  )
}
