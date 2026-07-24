import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router-dom'

import { apiClient } from '../api/apiClient'
import { ApiError } from '../api/apiError'
import { PageContainer } from '../components/layout'
import { StatusBadge } from '../components/ui'

interface HealthResponse {
  status: string
  service: string
  timestamp: string
}

async function getHealth(): Promise<HealthResponse> {
  const response = await apiClient.get<HealthResponse>('/api/health', {
    skipAuthRefresh: true,
  })
  return response.data
}

export function HomePage() {
  const healthQuery = useQuery({
    queryKey: ['health'],
    queryFn: getHealth,
    retry: 1,
  })
  const isBackendUp = healthQuery.data?.status === 'UP'

  return (
    <PageContainer>
      <section className="hero" aria-labelledby="hero-title">
        <div>
          <p className="hero__eyebrow">Football Booking</p>
          <h1 id="hero-title">Tìm sân phù hợp, đặt lịch trong vài phút</h1>
          <p className="hero__lead">
            Khám phá sân bóng gần bạn, chọn khung giờ trống và quản lý lịch đặt thuận tiện trên mọi thiết bị.
          </p>
          <div className="hero__actions">
            <Link className="button" to="/fields">Tìm sân ngay</Link>
            <Link className="button button--secondary" to="/register">Tạo tài khoản</Link>
          </div>
        </div>

        <aside className="hero__panel" aria-label="Tiện ích nổi bật">
          <div className="hero__panel-title">
            <h2>Đặt sân dễ dàng</h2>
            <StatusBadge status="ACTIVE" label="Sẵn sàng" />
          </div>
          <ul className="hero__features">
            <li>Tìm kiếm và xem lịch trống rõ ràng</li>
            <li>Giao diện tối ưu cho điện thoại</li>
            <li>Quản lý lịch đặt tại một nơi</li>
          </ul>

          <div className="hero__health" aria-live="polite">
            <div className="hero__health-heading">
              <strong>Trạng thái hệ thống</strong>
              {healthQuery.isPending && (
                <StatusBadge status="CHECKING" label="Đang kiểm tra" tone="info" />
              )}
              {healthQuery.isSuccess && (
                <StatusBadge
                  status={healthQuery.data.status}
                  label={isBackendUp ? 'Backend UP' : 'Backend lỗi'}
                  tone={isBackendUp ? 'success' : 'error'}
                />
              )}
            </div>

            {healthQuery.isPending && (
              <p role="status">Đang kết nối tới backend…</p>
            )}

            {healthQuery.isError && (
              <div className="hero__health-error" role="alert">
                <p>
                  {healthQuery.error instanceof ApiError
                    ? healthQuery.error.message
                    : 'Không thể kiểm tra trạng thái backend.'}
                </p>
                <button type="button" onClick={() => void healthQuery.refetch()}>
                  Thử lại
                </button>
              </div>
            )}

            {healthQuery.isSuccess && (
              <p>
                {isBackendUp
                  ? `${healthQuery.data.service} đang hoạt động.`
                  : 'Backend đang phản hồi trạng thái không sẵn sàng.'}
              </p>
            )}
          </div>
        </aside>
      </section>
    </PageContainer>
  )
}
