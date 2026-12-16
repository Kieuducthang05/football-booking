import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useRef, useState } from 'react'

import { ApiError } from '../../../api/apiError'
import { ErrorMessage, LoadingSpinner } from '../../../components/ui'
import { bookingError } from '../../bookings/components/bookingErrors'
import { formatBookingPrice } from '../../bookings/components'
import { bookingQueryKeys } from '../../bookings/hooks/useBooking'
import type { Booking, BookingStatus } from '../../bookings/types/booking'
import { checkout, getMockState, type MockCommand } from '../api/mockCheckout'
import { paymentQueryKeys } from '../hooks/usePayments'
import type { RefundStatus } from '../types/payment'

const refundLabels: Record<RefundStatus, string> = {
  REFUND_PENDING: 'Đang chờ hoàn',
  REFUND_FAILED: 'Hoàn thất bại, vẫn cần xử lý',
  NEEDS_REVIEW: 'Chưa rõ kết quả hoàn, cần kiểm tra',
  REFUNDED: 'Đã hoàn mô phỏng',
}

const errors: Record<string, string> = {
  MOCK_BOOKING_INELIGIBLE: 'Cần kiểm tra nguồn đặt, chính sách hủy và giá đã chốt của booking.',
  MOCK_PAYMENT_NOT_OPEN: 'Đã hết hạn hoặc booking không còn chờ thanh toán.',
  MOCK_ATTEMPT_UNRESOLVED: 'Lần thanh toán trước chưa có kết quả cuối cùng.',
  MOCK_RETRY_INVALID: 'Lần thử lại không khớp với lần thất bại gần nhất.',
  MOCK_COMMAND_CONFLICT: 'Yêu cầu này đã có kết quả khác.',
  MOCK_PAYMENT_REQUIRED: 'Booking đã có giao dịch khác.',
}

interface Props {
  bookingId: number
  bookingStatus: BookingStatus
  expiresAt?: string | null
  serverTime?: Booking['serverTime']
  allowedActions?: Booking['allowedActions']
  enabled: boolean
}

function Countdown({ expiresAt, serverTime }: Pick<Props, 'expiresAt' | 'serverTime'>) {
  const duration = Date.parse(expiresAt ?? '') - Date.parse(serverTime ?? '')
  const [elapsed, setElapsed] = useState(0)
  useEffect(() => {
    if (!(duration > 0)) return
    const start = performance.now()
    const timer = setInterval(() => {
      const ms = performance.now() - start
      setElapsed(ms)
      if (ms >= duration) clearInterval(timer)
    }, 1000)
    return () => clearInterval(timer)
  }, [duration])
  if (!Number.isFinite(duration)) return null
  const seconds = Math.max(0, Math.ceil((duration - elapsed) / 1000))
  const digits = (n: number) => String(n).padStart(2, '0')
  return <p role="timer">Thời gian thanh toán còn lại {digits(Math.floor(seconds / 60))}:{digits(seconds % 60)}
    {seconds === 0 && ' · Chờ cập nhật từ máy chủ.'}</p>
}

export function MockCheckout({ bookingId, bookingStatus, expiresAt, serverTime, allowedActions, enabled }: Props) {
  const sending = useRef(false)
  const client = useQueryClient()
  const state = useQuery({
    queryKey: [...paymentQueryKeys.booking(bookingId), 'mock'],
    queryFn: () => getMockState(bookingId),
    enabled,
    refetchInterval: query => bookingStatus === 'PENDING_PAYMENT'
      || query.state.data?.payment?.refunds?.some(r => r.status === 'REFUND_PENDING') ? 15000 : false,
    retry: false,
  })
  const [outcome, setOutcome] = useState<MockCommand['outcome']>('SUCCESS')
  const canCheckout = allowedActions?.includes('MOCK_CHECKOUT') === true

  const refresh = () => Promise.all([
    client.invalidateQueries({ queryKey: paymentQueryKeys.booking(bookingId) }),
    client.invalidateQueries({ queryKey: bookingQueryKeys.all }),
  ])
  const submit = useMutation({
    mutationFn: (command: MockCommand) => checkout(bookingId, command),
    retry: false,
    onSettled: async () => { await refresh() },
  })
  const { payment, last, review } = state.data ?? {}
  const paid = payment?.status === 'PAID' && last?.effectStatus === 'APPLIED'
  const pending = bookingStatus === 'PENDING_PAYMENT' && (!payment || payment.status === 'PENDING')
  const retry = last?.outcome === 'FAILURE'
  const unresolved = last?.outcome === 'TIMEOUT'
  const resume = last?.outcome === 'SUCCESS' && last.effectStatus === 'NOT_APPLIED'
  const busy = submit.isPending || state.isFetching
  const error = submit.error instanceof ApiError ? errors[submit.error.code] ?? bookingError(submit.error) : undefined

  function send() {
    if (busy || sending.current) return
    sending.current = true
    const command: MockCommand = resume
      ? { outcome: last.outcome, commandKey: last.commandKey, retryOf: last.retryOf }
      : { outcome, commandKey: crypto.randomUUID(), retryOf: last?.attemptId }
    submit.mutate(command, { onSettled: () => { sending.current = false } })
  }

  return (
    <section className="booking-payment-card" aria-labelledby="mock-title">
      <h2 id="mock-title">Thanh toán mô phỏng — không phát sinh giao dịch thật</h2>
      {!enabled ? <p>Thanh toán mô phỏng đang tắt.</p>
        : state.isPending ? <LoadingSpinner label="Đang tải giao dịch..." />
        : state.isError ? <ErrorMessage message="Không đọc được trạng thái thanh toán." onRetry={() => void refresh()} />
        : (
          <>
            {payment && (
              <article className="payment-result" aria-live="polite">
                <div className="payment-result__heading">
                  <strong>{formatBookingPrice(payment.amount)}</strong>
                  <span>{payment.status}</span>
                </div>
                {paid && <p>Đã thanh toán mô phỏng.</p>}
                {review && <p>Có giao dịch mô phỏng khác cần kiểm tra. Số tiền đã ghi nhận không đổi.</p>}
                {payment.refunds?.map((refund) => (
                  <p key={refund.id}>{refundLabels[refund.status]} · {formatBookingPrice(refund.amount)}</p>
                ))}
                {retry && <p>Lần thanh toán gần nhất thất bại.</p>}
                {unresolved && <p>Chưa rõ kết quả do quá thời gian chờ. Không tạo giao dịch mới.</p>}
                {pending && resume && canCheckout && <p>Đã nhận kết quả thành công. Cần xác nhận lại cùng giao dịch.</p>}
                {last && <small>Mã lần thanh toán {last.attemptId}</small>}
              </article>
            )}
            {!payment && <p>Booking chưa có giao dịch thanh toán.</p>}
            {pending && <Countdown key={String(serverTime) + expiresAt} expiresAt={expiresAt} serverTime={serverTime} />}
            {pending && !unresolved && !canCheckout && <p>Cửa sổ thanh toán đã đóng hoặc chưa được máy chủ cho phép.</p>}
            {pending && canCheckout && !review && (!last || retry || resume) && (
              <div className="payment-create">
                {!resume && (
                  <label>Kết quả mô phỏng
                    <select disabled={busy} value={outcome}
                      onChange={(e) => setOutcome(e.target.value as MockCommand['outcome'])}>
                      <option value="SUCCESS">Thành công</option>
                      <option value="FAILURE">Thất bại</option>
                      <option value="TIMEOUT">Quá thời gian chờ</option>
                    </select>
                  </label>
                )}
                <button type="button" className="button" disabled={busy} onClick={send}>
                  {resume ? 'Áp dụng lại kết quả' : retry ? 'Thử lại mô phỏng' : 'Thanh toán mô phỏng'}
                </button>
              </div>
            )}
            {submit.isError && <p role="alert">{error ?? 'Chưa xác minh được kết quả. Kiểm tra lại trước khi thử tiếp.'}</p>}
            {(unresolved || submit.isError || payment?.refunds?.some((r) => r.status !== 'REFUNDED')) && (
              <button type="button" className="button button--secondary" disabled={busy}
                onClick={() => void refresh()}>Kiểm tra lại</button>
            )}
          </>
        )}
    </section>
  )
}
