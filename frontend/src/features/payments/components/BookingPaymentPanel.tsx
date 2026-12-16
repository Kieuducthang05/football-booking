import { useQuery } from '@tanstack/react-query'
import { getCapabilities } from '../api/mockCheckout'
import { MockCheckout } from './MockCheckout'
import { useState } from 'react'

import { ApiError } from '../../../api/apiError'
import { ErrorMessage, LoadingSpinner } from '../../../components/ui'
import type { Booking, BookingStatus } from '../../bookings/types/booking'
import { useBookingPayments, useCreatePayment } from '../hooks/usePayments'
import type {
  OnlinePaymentMethod,
  Payment,
  PaymentMethod,
  PaymentStatus,
} from '../types/payment'

interface BookingPaymentPanelProps {
  bookingId: number
  bookingStatus: BookingStatus
  source?: Booking['source']
  allowedActions?: Booking['allowedActions']
  serverTime?: Booking['serverTime']
  expiresAt?: string | null
}

const payableBookingStatuses: BookingStatus[] = [
  'PENDING_PAYMENT',
  'PENDING_CONFIRMATION',
  'CONFIRMED',
]

const paymentMethodLabels: Record<PaymentMethod, string> = {
  MOCK: 'Thanh toán mô phỏng — không phát sinh giao dịch thật',
  CASH: 'Tiền mặt tại sân',
  BANK_TRANSFER: 'Chuyển khoản ngân hàng',
  VNPAY: 'VNPay',
  MOMO: 'MoMo',
}

const onlinePaymentMethodLabels: Record<OnlinePaymentMethod, string> = {
  VNPAY: paymentMethodLabels.VNPAY,
}

const paymentStatusLabels: Record<PaymentStatus, string> = {
  UNPAID: 'Chưa thanh toán',
  PENDING: 'Đang chờ thanh toán',
  PAID: 'Thanh toán thành công',
  FAILED: 'Thanh toán thất bại',
  NEEDS_REVIEW: 'Cần kiểm tra',
}

function formatPaymentAmount(amount: number) {
  return new Intl.NumberFormat('vi-VN', {
    style: 'currency',
    currency: 'VND',
    maximumFractionDigits: 0,
  }).format(amount)
}

function formatPaymentTime(value: string) {
  return new Intl.DateTimeFormat('vi-VN', {
    timeZone: 'Asia/Ho_Chi_Minh',
    dateStyle: 'short',
    timeStyle: 'short',
  }).format(new Date(value))
}

function getPaymentMessage(payment: Payment) {
  const latestRefund = payment.refunds?.[0]
  if (latestRefund?.status === 'REFUND_PENDING') {
    return `Yêu cầu hoàn ${formatPaymentAmount(latestRefund.amount)} đang chờ xử lý.`
  }
  if (latestRefund?.status === 'REFUNDED') {
    return `Đã hoàn ${formatPaymentAmount(latestRefund.amount)}; thanh toán gốc vẫn được ghi nhận PAID.`
  }
  if (latestRefund?.status === 'REFUND_FAILED') {
    return latestRefund.failureReason || 'Yêu cầu hoàn tiền đã thất bại.'
  }
  if (latestRefund?.status === 'NEEDS_REVIEW') {
    return latestRefund.reviewReason || 'Yêu cầu hoàn tiền cần được kiểm tra.'
  }

  if (payment.status === 'UNPAID') {
    return 'Khoản thanh toán chưa được thu.'
  }

  if (payment.status === 'PENDING') {
    return payment.method === 'CASH'
      ? 'Vui lòng thanh toán tại sân. Chủ sân sẽ xác nhận sau khi nhận tiền.'
      : 'Giao dịch đang chờ kết quả từ cổng thanh toán.'
  }

  if (payment.status === 'PAID') {
    return 'Backend đã xác nhận giao dịch thành công.'
  }

  if (payment.status === 'FAILED') {
    return payment.failedReason || 'Cổng thanh toán báo giao dịch không thành công.'
  }


  return 'Trạng thái giao dịch cần được kiểm tra.'
}

function PaymentResult({ payment, allowResume }: { payment: Payment, allowResume: boolean }) {
  return (
    <article className={`payment-result payment-result--${payment.status.toLowerCase()}`}>
      <div className="payment-result__heading">
        <div>
          <span className="payment-result__status">{paymentStatusLabels[payment.status]}</span>
          <strong>{formatPaymentAmount(payment.amount)}</strong>
        </div>
        <small>{formatPaymentTime(payment.updatedAt)}</small>
      </div>
      <p>{getPaymentMessage(payment)}</p>
      <dl>
        <div>
          <dt>Phương thức</dt>
          <dd>{paymentMethodLabels[payment.method]}</dd>
        </div>
        <div>
          <dt>Mã giao dịch</dt>
          <dd>{payment.paymentReference}</dd>
        </div>
      </dl>
      {allowResume && payment.method === 'VNPAY' && payment.status === 'PENDING' && payment.paymentUrl && (
        <a className="button" href={payment.paymentUrl}>
          Tiếp tục thanh toán
        </a>
      )}
    </article>
  )
}

export function BookingPaymentPanel(props: BookingPaymentPanelProps) {
  const capabilities = useQuery({
    queryKey: ['payment-capabilities'],
    queryFn: getCapabilities,
    retry: false,
  })
  if (capabilities.isPending) return <LoadingSpinner label="Đang tải phương thức thanh toán..." />
  if (capabilities.isError || !capabilities.data?.paymentMode) {
    return <ErrorMessage message="Chưa tải được phương thức thanh toán." onRetry={() => void capabilities.refetch()} />
  }
  const { paymentMode, mockObservations, mockCheckout } = capabilities.data
  if (paymentMode === 'MOCK' && props.source === 'ONLINE_BOOKING') {
    return <MockCheckout key={props.bookingId} {...props} enabled={mockObservations === true && mockCheckout === true} />
  }
  const allowCreate = paymentMode === 'VNPAY' && props.source !== 'OFFLINE_BOOKING'
    && (props.allowedActions == null || props.allowedActions.includes('VNPAY'))
  return <PaymentPanel {...props} allowCreate={allowCreate} />
}

function PaymentPanel({
  allowCreate,
  bookingId,
  bookingStatus,
}: BookingPaymentPanelProps & { allowCreate: boolean }) {
  const paymentsQuery = useBookingPayments(bookingId)
  const createPaymentMutation = useCreatePayment()
  const [method, setMethod] = useState<OnlinePaymentMethod>('VNPAY')
  const [submitError, setSubmitError] = useState<string>()

  const payments = paymentsQuery.data ?? []
  const latestPayment = payments[0]
  const hasActivePayment = payments.some((payment) => (
    payment.status === 'UNPAID'
    || payment.status === 'PENDING'
    || payment.status === 'PAID'
    || payment.status === 'NEEDS_REVIEW'
  ))
  const canCreatePayment = allowCreate && payableBookingStatuses.includes(bookingStatus)
    && !hasActivePayment

  const submitPayment = async () => {
    if (createPaymentMutation.isPending) return

    setSubmitError(undefined)
    try {
      const createdPayment = await createPaymentMutation.mutateAsync({
        bookingId,
        method,
      })

      if (createdPayment.paymentUrl) {
        window.location.assign(createdPayment.paymentUrl)
      }
    } catch (error) {
      const message = error instanceof ApiError && error.code === 'PAYMENT_ALREADY_IN_PROGRESS'
        ? 'Booking đã có một giao dịch đang xử lý. Trạng thái đang được tải lại.'
        : error instanceof Error
          ? error.message
          : 'Không thể khởi tạo thanh toán.'
      setSubmitError(message)
      void paymentsQuery.refetch()
    }
  }

  return (
    <section className="booking-payment-card" aria-labelledby="booking-payment-title">
      <div className="booking-payment-card__heading">
        <div>
          <p className="page-eyebrow">Payment</p>
          <h2 id="booking-payment-title">Thanh toán</h2>
        </div>
        {paymentsQuery.isFetching && !paymentsQuery.isPending && (
          <span>Đang cập nhật…</span>
        )}
      </div>

      {paymentsQuery.isPending ? (
        <LoadingSpinner label="Đang tải trạng thái thanh toán..." />
      ) : paymentsQuery.isError ? (
        <ErrorMessage
          message={paymentsQuery.error instanceof Error
            ? paymentsQuery.error.message
            : 'Không thể tải trạng thái thanh toán.'}
          onRetry={() => void paymentsQuery.refetch()}
        />
      ) : (
        <>
          {latestPayment ? (
            <PaymentResult payment={latestPayment} allowResume={allowCreate && payableBookingStatuses.includes(bookingStatus)} />
          ) : (
            <p className="booking-payment-card__empty">Booking chưa có giao dịch thanh toán.</p>
          )}

          {canCreatePayment && (
            <div className="payment-create">
              {latestPayment?.status === 'FAILED' && (
                <p className="payment-create__retry">Bạn có thể thử lại bằng phương thức khác.</p>
              )}
              <label htmlFor="payment-method">
                <span>Phương thức thanh toán</span>
                <select
                  id="payment-method"
                  value={method}
                  disabled={createPaymentMutation.isPending}
                  onChange={(event) => setMethod(event.target.value as OnlinePaymentMethod)}
                >
                  {Object.entries(onlinePaymentMethodLabels).map(([value, label]) => (
                    <option key={value} value={value}>{label}</option>
                  ))}
                </select>
              </label>
              <p className="payment-create__hint">
                Số tiền chính xác sẽ do backend xác nhận khi khởi tạo giao dịch.
              </p>
              {submitError && <p className="payment-create__error" role="alert">{submitError}</p>}
              <button
                className="button"
                type="button"
                disabled={createPaymentMutation.isPending}
                onClick={() => void submitPayment()}
              >
                {createPaymentMutation.isPending
                  ? 'Đang khởi tạo...'
                  : latestPayment?.status === 'FAILED'
                    ? 'Thử thanh toán lại'
                    : 'Thanh toán'}
              </button>
            </div>
          )}

          {!canCreatePayment && !hasActivePayment && (
            <p className="booking-payment-card__notice">
              Trạng thái booking hiện tại không cho phép tạo thanh toán mới.
            </p>
          )}
        </>
      )}
    </section>
  )
}
