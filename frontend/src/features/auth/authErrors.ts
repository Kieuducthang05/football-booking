import { ApiError } from '../../api/apiError'

const messagesByCode: Record<string, string> = {
  EMAIL_ALREADY_EXISTS: 'Email này đã được đăng ký.',
  PHONE_ALREADY_EXISTS: 'Số điện thoại này đã được đăng ký.',
  INVALID_CREDENTIALS: 'Email hoặc mật khẩu không đúng.',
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
