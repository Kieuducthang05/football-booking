import { Link, useLocation } from 'react-router-dom'

import { PageContainer } from '../../../components/layout'
import { EmptyState } from '../../../components/ui'
import {
  formatBookingDate,
  formatBookingPrice,
  formatBookingTime,
} from '../components'
import { useMyBooking } from '../hooks/useBooking'
import { BookingStatusBadge } from '../components/BookingStatusBadge'
import type { Booking } from '../types/booking'

export interface BookingSuccessLocationState {
  booking: Booking
  stadiumName: string
  fieldName: string
}

function isSuccessLocationState(value: unknown): value is BookingSuccessLocationState {
  if (typeof value !== 'object' || value === null) return false

  const state = value as Partial<BookingSuccessLocationState>
  return typeof state.booking?.bookingCode === 'string'
    && typeof state.stadiumName === 'string'
    && typeof state.fieldName === 'string'
}

export function BookingSuccessPage() {
  const location = useLocation()

  const state = isSuccessLocationState(location.state) ? location.state : undefined
  const detail = useMyBooking(state?.booking.source ? state.booking.id : undefined)
  if (!state) {
    return (
      <PageContainer className="booking-success-page">
        <EmptyState
          title="Không có kết quả booking"
          description="Hãy chọn sân và tạo booking để xem kết quả tại đây."
          action={<Link className="button" to="/fields">Tìm sân</Link>}
        />
      </PageContainer>
    )
  }

  const { fieldName, stadiumName } = state
  const booking = detail.data ?? state.booking

  return (
    <PageContainer className="booking-success-page">
      <section className="booking-success-card" aria-labelledby="booking-success-title">
        <span className="booking-success-card__icon" aria-hidden="true">✓</span>
        <p className="page-eyebrow">Tạo booking thành công</p>
        <h1 id="booking-success-title">Đã ghi nhận lịch đặt sân</h1>
        <p className="booking-success-card__lead">
          Mã booking của bạn là <strong>{booking.bookingCode}</strong>
        </p>

        <dl className="booking-success-details">
          <div><dt>Cụm sân</dt><dd>{stadiumName}</dd></div>
          <div><dt>Sân</dt><dd>{fieldName}</dd></div>
          <div><dt>Ngày</dt><dd>{formatBookingDate(booking.bookingDate)}</dd></div>
          <div>
            <dt>Khung giờ</dt>
            <dd>{formatBookingTime(booking.startTime)} – {formatBookingTime(booking.endTime)}</dd>
          </div>
          {booking.pricingMode === 'FIXED_SLOT' && (
            <div>
              <dt>Giá ca đã chốt</dt>
              <dd>{formatBookingPrice(
                booking.fixedSlotPrice ?? booking.totalPrice,
              )}</dd>
            </div>
          )}
          <div><dt>Trạng thái</dt><dd>{detail.isError ? 'Chưa cập nhật được trạng thái' : <BookingStatusBadge status={booking.status} />}</dd></div>
          <div className="booking-success-details__total">
            <dt>Tổng tiền máy chủ xác nhận</dt>
            <dd>{formatBookingPrice(booking.totalPrice)}</dd>
          </div>
        </dl>

        <div className="booking-success-card__actions">
          <Link className="button" to={`/bookings/${booking.id}`}>Chi tiết và thanh toán</Link>
          <Link className="button button--secondary" to="/fields">Đặt sân khác</Link>
          <Link className="button button--secondary" to="/account">Về tài khoản</Link>
        </div>
      </section>
    </PageContainer>
  )
}
