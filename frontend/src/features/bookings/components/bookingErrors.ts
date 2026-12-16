import { ApiError } from '../../../api/apiError'

const messages: Record<string, string> = {
  BOOKING_NOT_PAYABLE: 'Chỉ có thể ghi nhận tiền mặt cho ca đã xác nhận, chưa thu và chưa kết thúc.',
  CASH_COLLECTION_CONFLICT: 'Đã có biên nhận khác cho khoản thu này.',
  BOOKING_COMPLETION_SCOPE_CHANGED: 'Lịch đặt đã thay đổi. Vui lòng kiểm tra lại ca.',
  INVALID_BOOKING_DATE: 'Ngày đặt đã qua. Vui lòng chọn ngày khác.',
  INVALID_AVAILABILITY_DATE: 'Ngày xem lịch không hợp lệ. Vui lòng chọn ngày khác.',
  BOOKING_TIME_REQUIRES_REVIEW: 'Chưa xác minh được thời gian của ca. Vui lòng kiểm tra lại lịch.',
  SLOT_BLOCKED: 'Ca này đã bị khóa. Vui lòng chọn ca khác.',
  SLOT_CLOSED: 'Sân đóng cửa trong ca này. Vui lòng chọn ca khác.',
  SLOT_MAINTENANCE: 'Sân đang bảo trì trong ca này. Vui lòng chọn ca khác.',
  SLOT_PLAN_NOT_ACTIVE: 'Lịch ca không còn hiệu lực. Vui lòng chọn lại.',
  SLOT_NOT_FOUND: 'Không tìm thấy ca trong lịch hiện tại. Vui lòng chọn lại.',
  SLOT_NOT_AVAILABLE: 'Ca hiện không còn nhận đặt lịch.',
  FIELD_NOT_AVAILABLE: 'Sân hiện không còn nhận đặt lịch.',
  BOOKING_COMPLETION_OCCUPANCY_MISSING: 'Không tìm thấy lượt giữ sân. Vui lòng kiểm tra lại lịch.',
  BOOKING_COMPLETION_OCCUPANCY_RELEASED: 'Lượt giữ sân đã được giải phóng. Vui lòng kiểm tra lại lịch.',
  BOOKING_COMPLETION_OCCUPANCY_INCONSISTENT: 'Lượt giữ sân không khớp với booking. Cần kiểm tra lại lịch.',
}

export function bookingError(error: unknown, owner = false) {
  if (!(error instanceof ApiError)) return undefined
  switch (error.code) {
    case 'CANCELLATION_POLICY_REQUIRED':
      return owner ? 'Cần cấu hình chính sách hủy tại chi tiết địa điểm trước khi tạo booking.'
        : 'Chủ sân chưa cấu hình chính sách hủy. Vui lòng liên hệ chủ sân trước khi đặt.'
    case 'CANCELLATION_POLICY_INVALID':
      return owner ? 'Chính sách hủy không hợp lệ. Hãy lưu phiên bản hợp lệ tại chi tiết địa điểm.'
        : 'Chính sách hủy của sân không hợp lệ. Vui lòng liên hệ chủ sân.'
    case 'SLOT_ALREADY_BOOKED':
    case 'SLOT_OCCUPANCY_CONFLICT':
    case 'OCCUPANCY_CONFLICT':
      return owner ? 'Ca vừa được giữ bởi booking khác. Lịch trống đã được làm mới.'
        : 'Sân này vừa được người khác đặt. Danh sách sân trống đã được tải lại, vui lòng chọn sân khác.'
    case 'SLOT_PRICE_CHANGED':
      return 'Giá ca vừa thay đổi. Danh sách sân trống đã được tải lại để bạn kiểm tra giá mới.'
    default:
      return messages[error.code]
  }
}
