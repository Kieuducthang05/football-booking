import { useQuery } from '@tanstack/react-query'

import { apiClient } from '../api/apiClient'
import { ApiError } from '../api/apiError'

interface HealthResponse {
  status: string
  service: string
  timestamp: string
}

async function getHealth(): Promise<HealthResponse> {
  const response = await apiClient.get<HealthResponse>('/api/health')
  return response.data
}

export function HomePage() {
  const healthQuery = useQuery({
    queryKey: ['health'],
    queryFn: getHealth,
  })

  const isBackendUp = healthQuery.data?.status === 'UP'

  return (
    <main className="page-shell">
      <section className="health-card" aria-labelledby="health-title">
        <p className="eyebrow">Football Booking</p>
        <h1 id="health-title">Kiểm tra kết nối hệ thống</h1>

        {healthQuery.isPending && (
          <p className="status status--loading" role="status">
            Đang kết nối tới backend…
          </p>
        )}

        {healthQuery.isError && (
          <div className="status status--error" role="alert">
            <strong>Backend error</strong>
            <span>
              {healthQuery.error instanceof ApiError
                ? healthQuery.error.message
                : 'Không thể kiểm tra trạng thái backend.'}
            </span>
            <button type="button" onClick={() => healthQuery.refetch()}>
              Thử lại
            </button>
          </div>
        )}

        {healthQuery.isSuccess && (
          <div
            className={`status ${isBackendUp ? 'status--success' : 'status--error'}`}
            role="status"
          >
            <strong>{isBackendUp ? 'Backend UP' : 'Backend error'}</strong>
            <span>Dịch vụ: {healthQuery.data.service}</span>
            <span>
              Cập nhật: {new Date(healthQuery.data.timestamp).toLocaleString('vi-VN')}
            </span>
          </div>
        )}
      </section>
    </main>
  )
}
