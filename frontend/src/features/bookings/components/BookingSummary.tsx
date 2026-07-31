import type { AvailabilitySlot } from '../types/booking'
import {
  formatBookingDate,
  formatBookingPrice,
  formatBookingTime,
} from './bookingFormatters'

interface BookingSummaryProps {
  stadiumName: string
  fieldName: string
  bookingDate: string
  slot: AvailabilitySlot
}

export function BookingSummary({
  stadiumName,
  fieldName,
  bookingDate,
  slot,
}: BookingSummaryProps) {
  return (
    <section className="booking-summary" aria-labelledby="booking-summary-title">
      <h2 id="booking-summary-title">Thông tin đặt sân</h2>
      <dl>
        <div><dt>Cụm sân</dt><dd>{stadiumName}</dd></div>
        <div><dt>Sân</dt><dd>{fieldName}</dd></div>
        <div><dt>Ngày</dt><dd>{formatBookingDate(bookingDate)}</dd></div>
        <div>
          <dt>Khung giờ</dt>
          <dd>{formatBookingTime(slot.startTime)} – {formatBookingTime(slot.endTime)}</dd>
        </div>
        <div>
          <dt>Giá trọn ca</dt>
          <dd>{formatBookingPrice(slot.priceAmount)}</dd>
        </div>
        <div><dt>Thời lượng</dt><dd>{slot.durationMinutes} phút</dd></div>
        <div className="booking-summary__total">
          <dt>Tổng tiền</dt>
          <dd>{formatBookingPrice(slot.priceAmount)}</dd>
        </div>
      </dl>
      <p>Giá cuối cùng sẽ lấy từ kết quả tạo booking của máy chủ.</p>
    </section>
  )
}
