import { Link } from 'react-router-dom'

import { PageContainer } from '../../../components/layout'
import { EmptyState, ErrorMessage, LoadingSpinner } from '../../../components/ui'
import {
  BookingStatusBadge,
  formatBookingDate,
  formatBookingTime,
} from '../../bookings/components'
import { useAuth } from '../../auth'
import { getLocalDateString } from '../api/ownerDashboardApi'
import { useOwnerDashboard } from '../hooks/useOwnerDashboard'

interface SummaryCardProps {
  label: string
  value: number | string
  description: string
  pending?: boolean
}

function SummaryCard({
  label,
  value,
  description,
  pending = false,
}: SummaryCardProps) {
  return (
    <article className={`owner-summary-card${pending ? ' owner-summary-card--pending' : ''}`}>
      <p>{label}</p>
      <strong>{value}</strong>
      <span>{description}</span>
    </article>
  )
}

export function OwnerDashboardPage() {
  const { user } = useAuth()
  const today = getLocalDateString()
  const dashboardQuery = useOwnerDashboard(user?.id, today)

  if (dashboardQuery.isPending) {
    return (
      <PageContainer className="owner-dashboard-page">
        <LoadingSpinner label="Đang tải tổng quan vận hành..." size="large" />
      </PageContainer>
    )
  }

  if (dashboardQuery.isError || !dashboardQuery.data) {
    const message = dashboardQuery.error instanceof Error
      ? dashboardQuery.error.message
      : 'Không thể tải dữ liệu tổng quan của chủ sân.'

    return (
      <PageContainer className="owner-dashboard-page">
        <ErrorMessage
          title="Chưa thể tải dashboard"
          message={message}
          onRetry={() => void dashboardQuery.refetch()}
        />
      </PageContainer>
    )
  }

  const dashboard = dashboardQuery.data

  return (
    <PageContainer className="owner-dashboard-page">
      <header className="owner-dashboard-header">
        <div>
          <p className="page-eyebrow">Khu vực chủ sân</p>
          <h1>Tổng quan vận hành</h1>
          <p>Số liệu được tổng hợp từ các API owner hiện có cho ngày hôm nay.</p>
        </div>
        {dashboardQuery.isFetching && (
          <span className="owner-dashboard-header__refreshing" role="status">
            Đang cập nhật...
          </span>
        )}
      </header>

      <section className="owner-summary-grid" aria-label="Số liệu tổng quan">
        <SummaryCard
          label="Sân bóng"
          value={dashboard.stadiumCount}
          description="Sân thuộc tài khoản của bạn"
        />
        <SummaryCard
          label="Sân thi đấu"
          value={dashboard.fieldCount}
          description="Tổng field trong các sân"
        />
        <SummaryCard
          label="Booking hôm nay"
          value={dashboard.todayBookingCount}
          description="Theo ngày sử dụng sân"
        />
        <SummaryCard
          label="Chờ xác nhận"
          value={dashboard.pendingConfirmationCount}
          description="Booking cần xử lý"
          pending={dashboard.pendingConfirmationCount > 0}
        />
        <SummaryCard
          label="Doanh thu"
          value="Chưa có API"
          description="TODO: thêm API thống kê doanh thu"
        />
      </section>

      <section className="owner-recent-bookings" aria-labelledby="recent-bookings-title">
        <div className="owner-section-heading">
          <div>
            <h2 id="recent-bookings-title">Booking gần đây</h2>
            <p>5 booking mới nhất do backend trả về.</p>
          </div>
          <Link className="button button--secondary" to="/owner/bookings">
            Xem tất cả booking
          </Link>
        </div>

        {dashboard.recentBookings.length === 0 ? (
          <EmptyState description="Tài khoản của bạn chưa có booking nào." />
        ) : (
          <div className="owner-booking-table-wrap">
            <table className="owner-booking-table">
              <thead>
                <tr>
                  <th>Mã booking</th>
                  <th>Khách hàng</th>
                  <th>Sân thi đấu</th>
                  <th>Lịch đặt</th>
                  <th>Trạng thái</th>
                </tr>
              </thead>
              <tbody>
                {dashboard.recentBookings.map((booking) => (
                  <tr key={booking.id}>
                    <td data-label="Mã booking"><strong>{booking.bookingCode}</strong></td>
                    <td data-label="Khách hàng">{booking.contactName}</td>
                    <td data-label="Sân thi đấu">{dashboard.fieldNames[booking.fieldId] ?? `Field #${booking.fieldId}`}</td>
                    <td data-label="Lịch đặt">
                      {formatBookingDate(booking.bookingDate)}
                      <span>
                        {formatBookingTime(booking.startTime)}
                        {' – '}
                        {formatBookingTime(booking.endTime)}
                      </span>
                    </td>
                    <td data-label="Trạng thái"><BookingStatusBadge status={booking.status} /></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </PageContainer>
  )
}
