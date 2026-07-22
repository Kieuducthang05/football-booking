import axios from 'axios'

interface ApiErrorPayload {
  code?: string
  message?: string
  requestId?: string
  validationErrors?: Record<string, string>
}

export class ApiError extends Error {
  readonly status?: number
  readonly code: string
  readonly requestId?: string
  readonly validationErrors?: Record<string, string>

  constructor(
    message: string,
    options: {
      status?: number
      code?: string
      requestId?: string
      validationErrors?: Record<string, string>
    } = {},
  ) {
    super(message)
    this.name = 'ApiError'
    this.status = options.status
    this.code = options.code ?? 'UNKNOWN_ERROR'
    this.requestId = options.requestId
    this.validationErrors = options.validationErrors
  }
}

function isApiErrorPayload(value: unknown): value is ApiErrorPayload {
  return typeof value === 'object' && value !== null
}

export function normalizeApiError(error: unknown): ApiError {
  if (error instanceof ApiError) {
    return error
  }

  if (!axios.isAxiosError(error)) {
    return new ApiError(
      error instanceof Error ? error.message : 'Đã xảy ra lỗi không xác định.',
    )
  }

  const payload = isApiErrorPayload(error.response?.data)
    ? error.response.data
    : undefined

  if (error.code === 'ECONNABORTED') {
    return new ApiError('Yêu cầu đã hết thời gian chờ.', {
      code: 'REQUEST_TIMEOUT',
    })
  }

  if (!error.response) {
    return new ApiError('Không thể kết nối tới máy chủ.', {
      code: 'NETWORK_ERROR',
    })
  }

  return new ApiError(payload?.message ?? 'Máy chủ không thể xử lý yêu cầu.', {
    status: error.response.status,
    code: payload?.code ?? 'API_ERROR',
    requestId: payload?.requestId,
    validationErrors: payload?.validationErrors,
  })
}
