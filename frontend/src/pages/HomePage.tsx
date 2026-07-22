import { Link } from 'react-router-dom'

import { PageContainer } from '../components/layout'
import { StatusBadge } from '../components/ui'

export function HomePage() {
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
        </aside>
      </section>
    </PageContainer>
  )
}
