import {
  useCallback,
  useRef,
  useState,
} from 'react'
import {
  Link,
  useParams,
} from 'react-router-dom'

import { ApiError } from '../../../api/apiError'
import { PageContainer } from '../../../components/layout'
import {
  ConfirmDialog,
  ErrorMessage,
  LoadingSpinner,
  Modal,
  ToastViewport,
  type ToastItem,
} from '../../../components/ui'
import {
  BookingStatusBadge,
  bookingStatusLabels,
  formatBookingDate,
  formatBookingPrice,
  formatBookingTime,
} from '../../bookings/components'
import { bookingError } from '../../bookings/components/bookingErrors'
import { CancellationAction } from '../../bookings/components/CancellationAction'
import { OwnerPaymentSummary } from '../components/OwnerPaymentSummary'
import { CashCollection } from '../components/CashCollection'
import { getOwnerBookingStatusActions } from '../components/ownerBookingActions'
import {
  useOwnerBooking,
  useOwnerBookingCatalog,
  useOwnerBookingStatusAction,
} from '../hooks/useOwnerBookings'
import type { OwnerBookingStatusAction } from '../types/ownerBooking'

function readBookingId(value: string | undefined) {
  if (!value) return undefined
  const bookingId = Number(value)
  return Number.isSafeInteger(bookingId) && bookingId > 0
    ? bookingId
    : undefined
}

function formatDateTime(value: string) {
  return new Intl.DateTimeFormat('vi-VN', {
    timeZone: 'Asia/Ho_Chi_Minh',
    dateStyle: 'medium',
    timeStyle: 'short',
  }).format(new Date(value))
}

const actionContent: Record<
  OwnerBookingStatusAction,
  {
    title: string
    message: string
    confirmLabel: string
    successTitle: string
    successMessage: string
  }
> = {
  confirm: {
    title: 'Xác nhận booking',
    message: 'Booking sẽ chuyển sang trạng thái Đã xác nhận.',
    confirmLabel: 'Xác nhận booking',
    successTitle: 'Đã xác nhận booking',
    successMessage: 'Trạng thái booking đã được cập nhật thành Đã xác nhận.',
  },
  reject: {
    title: 'Từ chối booking',
    message: 'Booking sẽ bị từ chối và khung giờ được giải phóng.',
    confirmLabel: 'Từ chối booking',
    successTitle: 'Đã từ chối booking',
    successMessage: 'Booking đã bị từ chối và dữ liệu liên quan đang được cập nhật.',
  },
  complete: {
    title: 'Hoàn tất booking',
    message: 'Chỉ xác nhận khi khách hàng đã sử dụng sân xong. Hoàn tất không ghi nhận thu tiền.',
    confirmLabel: 'Đánh dấu hoàn thành',
    successTitle: 'Đã hoàn tất booking',
    successMessage: 'Trạng thái booking đã được cập nhật thành Hoàn thành.',
  },
}

export function OwnerBookingDetailPage() {
  const { id } = useParams()
  const bookingId = readBookingId(id)
  const bookingQuery = useOwnerBooking(bookingId)
  const catalogQuery = useOwnerBookingCatalog()
  const statusMutation = useOwnerBookingStatusAction(bookingId ?? 0)
  const actionInFlightRef = useRef(false)
  const [activeAction, setActiveAction] = useState<OwnerBookingStatusAction | null>(null)
  const [rejectReason, setRejectReason] = useState('')
  const [rejectReasonError, setRejectReasonError] = useState<string | null>(null)
  const [toasts, setToasts] = useState<ToastItem[]>([])

  const showToast = (toast: Omit<ToastItem, 'id'>) => {
    setToasts([{ ...toast, id: crypto.randomUUID() }])
  }

  const closeActionDialog = useCallback(() => {
    if (actionInFlightRef.current || statusMutation.isPending) return
    setActiveAction(null)
    setRejectReason('')
    setRejectReasonError(null)
  }, [statusMutation.isPending])

  const openActionDialog = (action: OwnerBookingStatusAction) => {
    if (statusMutation.isPending || actionInFlightRef.current) return
    setRejectReason('')
    setRejectReasonError(null)
    setActiveAction(action)
  }

  const submitAction = async () => {
    if (!bookingId || !activeAction || !allowedActions.includes(activeAction) || actionInFlightRef.current) return

    const normalizedReason = rejectReason.trim()
    if (activeAction === 'reject' && !normalizedReason) {
      setRejectReasonError('Vui lòng nhập lý do từ chối.')
      return
    }
    if (activeAction === 'reject' && normalizedReason.length > 1000) {
      setRejectReasonError('Lý do không được vượt quá 1000 ký tự.')
      return
    }

    const submittedAction = activeAction
    actionInFlightRef.current = true
    setRejectReasonError(null)

    try {
      await statusMutation.mutateAsync({
        action: submittedAction,
        reason: submittedAction === 'reject' ? normalizedReason : undefined,
      })
      setActiveAction(null)
      setRejectReason('')
      showToast({
        title: actionContent[submittedAction].successTitle,
        message: actionContent[submittedAction].successMessage,
        variant: 'success',
      })
    } catch (error) {
      const isStatusConflict = error instanceof ApiError
        && error.code === 'BOOKING_STATUS_TRANSITION_NOT_ALLOWED'
      const message = bookingError(error, true) ?? (isStatusConflict
        ? 'Booking đã đổi trạng thái ở nơi khác. Danh sách, chi tiết và dashboard đã được làm mới.'
        : error instanceof ApiError && error.status === 404
          ? 'Không tìm thấy booking thuộc tài khoản chủ sân này.'
          : error instanceof Error
            ? error.message
            : 'Không thể cập nhật booking vào lúc này.')

      if (isStatusConflict) {
        setActiveAction(null)
      }
      showToast({
        title: isStatusConflict
          ? 'Trạng thái booking đã thay đổi'
          : 'Cập nhật chưa thành công',
        message,
        variant: 'error',
      })
    } finally {
      actionInFlightRef.current = false
    }
  }

  if (!bookingId) {
    return (
      <PageContainer className="owner-booking-page booking-detail-page">
        <ErrorMessage
          title="Booking không hợp lệ"
          message="Mã booking trên đường dẫn không hợp lệ."
        />
        <Link className="booking-detail-page__back" to="/owner/bookings">
          ← Về danh sách booking
        </Link>
      </PageContainer>
    )
  }

  if (bookingQuery.isPending) {
    return (
      <PageContainer className="owner-booking-page booking-detail-page">
        <LoadingSpinner label="Đang tải chi tiết booking..." size="large" />
      </PageContainer>
    )
  }

  if (bookingQuery.isError || !bookingQuery.data) {
    return (
      <PageContainer className="owner-booking-page booking-detail-page">
        <ErrorMessage
          title="Chưa thể tải chi tiết booking"
          message={bookingQuery.error instanceof Error
            ? bookingQuery.error.message
            : 'Không thể tải booking thuộc tài khoản chủ sân này.'}
          onRetry={() => void bookingQuery.refetch()}
        />
        <Link className="booking-detail-page__back" to="/owner/bookings">
          ← Về danh sách booking
        </Link>
      </PageContainer>
    )
  }

  const booking = bookingQuery.data
  const allowedActions = getOwnerBookingStatusActions(booking.status, booking)
  const field = catalogQuery.data?.fields.find((item) => item.id === booking.fieldId)
  const stadium = field
    ? catalogQuery.data?.stadiums.find((item) => item.id === field.stadiumId)
    : undefined
  const actionDialogContent = activeAction
    ? actionContent[activeAction]
    : undefined

  return (
    <PageContainer className="owner-booking-page booking-detail-page">
      <nav className="breadcrumbs" aria-label="Điều hướng">
        <Link to="/owner/bookings">Booking của sân</Link>
        <span aria-hidden="true">/</span>
        <span>{booking.bookingCode}</span>
      </nav>

      <section className="booking-detail-card" aria-labelledby="owner-booking-detail-title">
        <header className="booking-detail-card__header">
          <div>
            <p className="page-eyebrow">Chi tiết booking</p>
            <h1 id="owner-booking-detail-title">{booking.bookingCode}</h1>
            <p>
              Tạo lúc {formatDateTime(booking.createdAt)}
              {bookingQuery.isFetching ? ' · Đang cập nhật...' : ''}
            </p>
          </div>
          <BookingStatusBadge status={booking.status} />
        </header>

        <div className="booking-detail-grid owner-booking-detail-grid">
          <section aria-labelledby="owner-booking-schedule-title">
            <h2 id="owner-booking-schedule-title">Thông tin lịch đặt</h2>
            <dl>
              <div>
                <dt>Địa điểm</dt>
                <dd>{stadium?.name ?? 'Chưa xác định'}</dd>
              </div>
              <div>
                <dt>Sân thi đấu</dt>
                <dd>{field?.name ?? `Sân #${booking.fieldId}`}</dd>
              </div>
              <div>
                <dt>Ngày sử dụng</dt>
                <dd>{formatBookingDate(booking.bookingDate)}</dd>
              </div>
              <div>
                <dt>Khung giờ</dt>
                <dd>
                  {formatBookingTime(booking.startTime)}
                  {' – '}
                  {formatBookingTime(booking.endTime)}
                </dd>
              </div>
              <div>
                <dt>{booking.pricingMode === 'FIXED_SLOT' ? 'Giá ca đã chốt' : 'Đơn giá'}</dt>
                <dd>{formatBookingPrice(
                  booking.fixedSlotPrice ?? booking.unitPrice,
                )}</dd>
              </div>
              {booking.durationMinutes != null && (
                <div>
                  <dt>Thời lượng ca</dt>
                  <dd>{booking.durationMinutes} phút</dd>
                </div>
              )}
              <div className="booking-detail-grid__total">
                <dt>Tổng tiền</dt>
                <dd>{formatBookingPrice(booking.totalPrice)}</dd>
              </div>
            </dl>
          </section>

          <section aria-labelledby="owner-booking-contact-title">
            <h2 id="owner-booking-contact-title">Thông tin khách hàng</h2>
            <dl>
              <div><dt>Họ tên</dt><dd>{booking.contactName}</dd></div>
              <div><dt>Số điện thoại</dt><dd>{booking.contactPhone}</dd></div>
              <div>
                <dt>Ghi chú</dt>
                <dd>{booking.notes || 'Không có ghi chú'}</dd>
              </div>
              <div>
                <dt>Cập nhật lần cuối</dt>
                <dd>{formatDateTime(booking.updatedAt)}</dd>
              </div>
            </dl>
          </section>
        </div>

        {booking.source === 'OFFLINE_BOOKING' && booking.ownerActions?.paymentStatus && (
          <CashCollection key={booking.id} booking={booking} />
        )}

        <OwnerPaymentSummary booking={booking} />
        {booking.pricingMode === 'FIXED_SLOT' && booking.status === 'CONFIRMED'
          && booking.cancellationPolicySnapshot === null && <p>Booking thiếu chính sách hủy tại thời điểm đặt.</p>}

        <footer className="booking-detail-card__actions owner-booking-detail-actions">
          <Link className="button button--secondary" to="/owner/bookings">
            Về danh sách
          </Link>
          <div>
            {booking.status === 'CONFIRMED' && booking.pricingMode === 'FIXED_SLOT' && booking.ownerActions?.cancel
              && (booking.source === 'ONLINE_BOOKING' || booking.source === 'OFFLINE_BOOKING')
              && booking.allowedActions?.includes('CANCEL') && (
              <CancellationAction key={booking.id} bookingId={booking.id} owner />
            )}
            {allowedActions.includes('reject') && (
              <button
                className="button button--danger-outline"
                type="button"
                disabled={statusMutation.isPending}
                onClick={() => openActionDialog('reject')}
              >
                Từ chối booking
              </button>
            )}
            {allowedActions.includes('confirm') && (
              <button
                className="button"
                type="button"
                disabled={statusMutation.isPending}
                onClick={() => openActionDialog('confirm')}
              >
                Xác nhận booking
              </button>
            )}
            {allowedActions.includes('complete') && (
              <button
                className="button"
                type="button"
                disabled={statusMutation.isPending}
                onClick={() => openActionDialog('complete')}
              >
                Đánh dấu hoàn thành
              </button>
            )}
            {allowedActions.length === 0 && booking.status !== 'CONFIRMED' && (
              <p className="owner-booking-no-actions">
                Trạng thái {bookingStatusLabels[booking.status]} không có thao tác xử lý.
              </p>
            )}
          </div>
        </footer>
      </section>

      <ConfirmDialog
        isOpen={!!activeAction && activeAction !== 'reject' && allowedActions.includes(activeAction)}
        title={actionDialogContent?.title ?? 'Xác nhận thao tác'}
        message={`${actionDialogContent?.message ?? ''} Bạn có muốn tiếp tục với booking ${booking.bookingCode}?`}
        confirmLabel={actionDialogContent?.confirmLabel}
        cancelLabel="Quay lại"
        isLoading={statusMutation.isPending || actionInFlightRef.current}
        onCancel={closeActionDialog}
        onConfirm={() => void submitAction()}
      />

      <Modal
        isOpen={activeAction === 'reject' && allowedActions.includes('reject')}
        title="Từ chối booking"
        onClose={closeActionDialog}
        footer={(
          <>
            <button
              className="button button--secondary"
              type="button"
              disabled={statusMutation.isPending}
              onClick={closeActionDialog}
            >
              Quay lại
            </button>
            <button
              className="button button--danger"
              type="button"
              disabled={statusMutation.isPending}
              onClick={() => void submitAction()}
            >
              {statusMutation.isPending ? 'Đang xử lý…' : 'Từ chối booking'}
            </button>
          </>
        )}
      >
        <p>{actionContent.reject.message}</p>
        <div className="form-field">
          <label htmlFor="owner-booking-reject-reason">Lý do từ chối *</label>
          <textarea
            id="owner-booking-reject-reason"
            value={rejectReason}
            maxLength={1000}
            aria-invalid={Boolean(rejectReasonError)}
            aria-describedby={rejectReasonError
              ? 'owner-booking-reject-reason-error'
              : 'owner-booking-reject-reason-help'}
            disabled={statusMutation.isPending}
            onChange={(event) => {
              setRejectReason(event.target.value)
              if (rejectReasonError) setRejectReasonError(null)
            }}
          />
          {rejectReasonError ? (
            <span
              className="form-field__error"
              id="owner-booking-reject-reason-error"
            >
              {rejectReasonError}
            </span>
          ) : (
            <small id="owner-booking-reject-reason-help">
              Tối đa 1000 ký tự. Lý do sẽ được lưu cùng lịch sử trạng thái.
            </small>
          )}
        </div>
      </Modal>

      <ToastViewport
        toasts={toasts}
        onDismiss={(toastId) => {
          setToasts((items) => items.filter((item) => item.id !== toastId))
        }}
      />
    </PageContainer>
  )
}
