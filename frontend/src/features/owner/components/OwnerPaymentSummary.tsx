import { formatBookingPrice } from '../../bookings/components'
import type { OwnerBooking } from '../types/ownerBooking'

const paymentLabels = {
  PAID: 'Đã thanh toán',
  UNPAID: 'Chưa thanh toán',
  FAILED: 'Thanh toán thất bại',
  PENDING: 'Đang chờ kết quả',
  NEEDS_REVIEW: 'Cần kiểm tra',
}

const refundLabels = {
  REFUND_PENDING: 'Đang chờ hoàn',
  REFUND_FAILED: 'Hoàn thất bại, vẫn cần xử lý',
  NEEDS_REVIEW: 'Chưa rõ kết quả hoàn, cần kiểm tra',
  REFUNDED: 'Đã hoàn',
}

export function OwnerPaymentSummary({ booking }: { booking: OwnerBooking }) {
  const payment = booking.paymentSummary
  if (!payment) return booking.serverTime && <p>Booking chưa có giao dịch thanh toán.</p>
  const mock = payment.method === 'MOCK'
  return (
    <section aria-label="Thanh toán và hoàn tiền">
      {mock && <strong>Thanh toán mô phỏng — không phát sinh giao dịch thật</strong>}
      {(payment.method !== 'CASH' || !booking.ownerActions?.paymentStatus) && (
        <p>{payment.method} · {paymentLabels[payment.status]} · {formatBookingPrice(payment.amount)}</p>
      )}
      {payment.refunds.map(refund => (
        <p key={refund.id}>{refundLabels[refund.status]}{mock && ' mô phỏng'} · {formatBookingPrice(refund.amount)}</p>
      ))}
    </section>
  )
}
