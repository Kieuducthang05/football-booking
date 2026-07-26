import { ApiError } from '../../api/apiError'

const messagesByCode: Record<string, string> = {
  EMAIL_ALREADY_EXISTS: 'Email này đã được đăng ký.',
  PHONE_ALREADY_EXISTS: 'Số điện thoại này đã được đăng ký.',
  INVALID_CREDENTIALS: 'Email hoặc mật khẩu không đúng.',
  GOOGLE_CREDENTIAL_INVALID: 'Không thể xác minh tài khoản Google.',
  GOOGLE_LOGIN_NOT_CONFIGURED: 'Đăng nhập Google chưa được cấu hình trên máy chủ.',
  GOOGLE_ACCOUNT_CONFLICT: 'Không thể liên kết tài khoản Google. Vui lòng thử lại.',
  PASSWORD_RESET_CODE_INVALID: 'Mã xác nhận không đúng, đã hết hạn hoặc đã dùng hết số lần thử.',
  EMAIL_DELIVERY_UNAVAILABLE: 'Chưa thể gửi email vào lúc này. Vui lòng thử lại sau.',
  LOGIN_RATE_LIMITED: 'Bạn đã thử đăng nhập quá nhiều lần. Vui lòng chờ rồi thử lại.',
  REFRESH_TOKEN_INVALID: 'Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.',
  NETWORK_ERROR: 'Không thể kết nối tới máy chủ. Vui lòng kiểm tra kết nối mạng.',
  REQUEST_TIMEOUT: 'Máy chủ phản hồi quá chậm. Vui lòng thử lại.',
}

export function getAuthErrorMessage(error: unknown, fallback: string): string {
  if (!(error instanceof ApiError)) {
    return fallback
  }

  return messagesByCode[error.code] ?? error.message ?? fallback
}
