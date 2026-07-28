import { Link, useParams } from 'react-router-dom'

import { PageContainer } from '../../../components/layout'
import { EmptyState, ErrorMessage, LoadingSpinner } from '../../../components/ui'
import { StadiumReviewList } from '../../reviews'
import { ChatLauncher } from '../../chat'
import { useStadium } from '../hooks/useStadiums'
import type { DayOfWeek } from '../types/stadium'
import { fieldTypeLabels, formatAddress, formatPriceRange, formatTime } from '../components/stadiumFormatters'

const dayLabels: Record<DayOfWeek, string> = {
  MONDAY: 'Thứ Hai',
  TUESDAY: 'Thứ Ba',
  WEDNESDAY: 'Thứ Tư',
  THURSDAY: 'Thứ Năm',
  FRIDAY: 'Thứ Sáu',
  SATURDAY: 'Thứ Bảy',
  SUNDAY: 'Chủ Nhật',
}

export function StadiumDetailPage() {
  const { id } = useParams()
  const stadiumId = Number(id)
  const isValidId = Number.isSafeInteger(stadiumId) && stadiumId > 0
  const stadiumQuery = useStadium(stadiumId)

  if (!isValidId) {
    return (
      <PageContainer className="stadium-detail-page">
        <ErrorMessage title="Đường dẫn không hợp lệ" message="Mã sân trong đường dẫn không đúng." />
      </PageContainer>
    )
  }

  if (stadiumQuery.isPending) {
    return <PageContainer className="stadium-detail-page"><LoadingSpinner label="Đang tải chi tiết sân..." size="large" /></PageContainer>
  }

  if (stadiumQuery.isError) {
    const message = stadiumQuery.error instanceof Error ? stadiumQuery.error.message : 'Không thể tải chi tiết sân.'
    return (
      <PageContainer className="stadium-detail-page">
        <ErrorMessage message={message} onRetry={() => void stadiumQuery.refetch()} />
        <Link className="stadium-detail-page__back" to="/fields">← Quay lại danh sách sân</Link>
      </PageContainer>
    )
  }

  const stadium = stadiumQuery.data
  const address = formatAddress([stadium.address, stadium.ward, stadium.district, stadium.city])

  return (
    <PageContainer className="stadium-detail-page">
      <nav className="breadcrumbs" aria-label="Đường dẫn">
        <Link to="/fields">Danh sách sân</Link><span aria-hidden="true">/</span><span>{stadium.name}</span>
      </nav>

      <section className={`stadium-gallery ${stadium.imageUrls.length === 1 ? 'stadium-gallery--single' : ''}`} aria-label="Hình ảnh sân">
        {stadium.imageUrls.length > 0
          ? stadium.imageUrls.slice(0, 5).map((imageUrl, index) => (
              <img key={`${imageUrl}-${index}`} src={imageUrl} alt={`${stadium.name} - hình ${index + 1}`} loading={index === 0 ? 'eager' : 'lazy'} />
            ))
          : <div className="stadium-gallery__placeholder"><span aria-hidden="true">FB</span><p>Hình ảnh đang được cập nhật</p></div>}
      </section>

      <div className="stadium-detail-layout">
        <div className="stadium-detail-main">
          <header className="stadium-detail-header">
            <div>
              <p className="page-eyebrow">Chi tiết sân</p>
              <h1>{stadium.name}</h1>
              <p className="stadium-detail-header__address">{address || 'Địa chỉ đang cập nhật'}</p>
            </div>
            <div className="stadium-rating" aria-label="Đánh giá sân">
              <span aria-hidden="true">★</span>
              {stadium.averageRating == null
                ? <span>Chưa có đánh giá</span>
                : <><strong>{stadium.averageRating.toFixed(1)}</strong><small>({stadium.reviewCount ?? 0} đánh giá)</small></>}
            </div>
          </header>

          <section className="stadium-detail-section" aria-labelledby="stadium-description-title">
            <h2 id="stadium-description-title">Giới thiệu</h2>
            <p>{stadium.description?.trim() || 'Sân chưa cập nhật thông tin giới thiệu.'}</p>
          </section>

          <section className="stadium-detail-section" aria-labelledby="stadium-fields-title">
            <div className="stadium-detail-section__heading">
              <div>
                <h2 id="stadium-fields-title">Sân có thể chọn</h2>
                <p>{stadium.fields.length} sân đang hoạt động</p>
              </div>
            </div>
            {stadium.fields.length === 0 ? (
              <EmptyState description="Hiện chưa có sân con khả dụng." />
            ) : (
              <div className="public-field-list">
                {stadium.fields.map((field) => (
                  <article className="public-field-card" key={field.id}>
                    <div className="public-field-card__main">
                      <div>
                        <h3>{field.name}</h3>
                        <span className="public-field-card__type">{fieldTypeLabels[field.fieldType]}</span>
                      </div>
                      <strong className="public-field-card__price">{formatPriceRange(field.minPrice, field.maxPrice)}</strong>
                    </div>
                    <dl className="public-field-card__details">
                      {field.surfaceType && <div><dt>Mặt sân</dt><dd>{field.surfaceType}</dd></div>}
                      {field.capacity != null && <div><dt>Sức chứa</dt><dd>{field.capacity} người</dd></div>}
                    </dl>
                    {field.description && <p>{field.description}</p>}
                    <Link className="button" to={`/booking?fieldId=${field.id}&stadiumId=${stadium.id}`}>Chọn sân</Link>
                  </article>
                ))}
              </div>
            )}
          </section>

          <StadiumReviewList stadiumId={stadium.id} />
        </div>

        <aside className="stadium-detail-sidebar">
          <section className="stadium-info-card stadium-owner-card">
            <div>
              <p className="page-eyebrow">Chủ sân</p>
              <h2>{stadium.owner.fullName}</h2>
            </div>
            <ChatLauncher
              otherUserId={stadium.owner.id}
              context={{ type: 'STADIUM', id: stadium.id }}
              label="Chat với chủ sân"
              className="button"
            />
          </section>

          <section className="stadium-info-card">
            <h2>Thông tin sân</h2>
            <dl>
              <div><dt>Giá tham khảo</dt><dd>{formatPriceRange(stadium.minPrice, stadium.maxPrice)}</dd></div>
              <div><dt>Địa chỉ</dt><dd>{address || 'Đang cập nhật'}</dd></div>
              {stadium.phone && <div><dt>Liên hệ</dt><dd><a href={`tel:${stadium.phone}`}>{stadium.phone}</a></dd></div>}
            </dl>
          </section>

          <section className="stadium-info-card">
            <h2>Giờ hoạt động</h2>
            {stadium.operatingHours.length === 0 ? (
              <p className="stadium-info-card__muted">Giờ hoạt động đang cập nhật.</p>
            ) : (
              <dl className="operating-hours">
                {stadium.operatingHours.map((hours) => (
                  <div key={hours.dayOfWeek}>
                    <dt>{dayLabels[hours.dayOfWeek]}</dt>
                    <dd>{hours.closed ? 'Đóng cửa' : `${formatTime(hours.openTime)} – ${formatTime(hours.closeTime)}`}</dd>
                  </div>
                ))}
              </dl>
            )}
          </section>
        </aside>
      </div>
    </PageContainer>
  )
}
