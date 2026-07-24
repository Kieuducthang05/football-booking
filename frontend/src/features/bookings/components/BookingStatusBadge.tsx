import { StatusBadge, type StatusTone } from '../../../components/ui'
import type { BookingStatus } from '../types/booking'

export const bookingStatusLabels: Record<BookingStatus, string> = {
  PENDING_PAYMENT: 'Chờ thanh toán',
  PENDING_CONFIRMATION: 'Chờ xác nhận',
  CONFIRMED: 'Đã xác nhận',
  COMPLETED: 'Hoàn thành',
  CANCELLED: 'Đã hủy',
  REJECTED: 'Bị từ chối',
  EXPIRED: 'Đã hết hạn',
}

const bookingStatusTones: Record<BookingStatus, StatusTone> = {
  PENDING_PAYMENT: 'warning',
  PENDING_CONFIRMATION: 'warning',
  CONFIRMED: 'info',
  COMPLETED: 'success',
  CANCELLED: 'error',
  REJECTED: 'error',
  EXPIRED: 'neutral',
}

interface BookingStatusBadgeProps {
  status: BookingStatus
}

export function BookingStatusBadge({ status }: BookingStatusBadgeProps) {
  return (
    <StatusBadge
      status={status}
      label={bookingStatusLabels[status]}
      tone={bookingStatusTones[status]}
    />
  )
}
