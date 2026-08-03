import { useState } from 'react'
import { Link } from 'react-router-dom'

import { PageContainer } from '../../../components/layout'
import {
  EmptyState,
  ErrorMessage,
  LoadingSpinner,
  StatusBadge,
  type StatusTone,
} from '../../../components/ui'
import {
  formatStadiumAddress,
  stadiumStatusLabels,
} from '../components/ownerStadiumFormatters'
import { StadiumStatusActionButton } from '../components/StadiumStatusActionButton'
import { useOwnerStadiums } from '../hooks/useOwnerStadiums'
import type { OwnerStadiumStatus } from '../types/ownerStadium'

const stadiumStatusTones: Record<OwnerStadiumStatus, StatusTone> = {
  DRAFT: 'neutral',
  PENDING_APPROVAL: 'warning',
  ACTIVE: 'success',
  INACTIVE: 'error',
  REJECTED: 'error',
}

export function OwnerStadiumListPage() {
  const stadiumsQuery = useOwnerStadiums()
  const [actionError, setActionError] = useState<string | null>(null)

  if (stadiumsQuery.isPending) {
    return (
      <PageContainer className="owner-stadium-page">
        <LoadingSpinner label="Đang tải danh sách địa điểm..." size="large" />
      </PageContainer>
    )
  }

  if (stadiumsQuery.isError || !stadiumsQuery.data) {
    return (
      <PageContainer className="owner-stadium-page">
        <ErrorMessage
          title="Chưa thể tải danh sách địa điểm"
          message={stadiumsQuery.error instanceof Error
            ? stadiumsQuery.error.message
            : 'Không thể tải các địa điểm của bạn.'}
          onRetry={() => void stadiumsQuery.refetch()}
        />
      </PageContainer>
    )
  }

  return (
    <PageContainer className="owner-stadium-page">
      <header className="owner-entity-page-header">
        <div>
          <p className="page-eyebrow">Quản lý địa điểm</p>
          <h1>Địa điểm của tôi</h1>
		  <p>Gửi địa điểm để xét duyệt và quản lý các sân trực thuộc.</p>
        </div>
        <Link className="button" to="/stadium-application">
          Đăng ký thêm địa điểm
        </Link>
      </header>

      {actionError && (
        <div className="owner-action-error">
          <ErrorMessage
            title="Chưa thể cập nhật trạng thái"
            message={actionError}
          />
        </div>
      )}

      {stadiumsQuery.data.length === 0 ? (
        <section className="owner-entity-panel">
          <EmptyState
            title="Bạn chưa có địa điểm nào"
			description="Gửi hồ sơ địa điểm đầu tiên để quản trị viên xét duyệt."
            action={(
              <Link className="button" to="/stadium-application">
				Gửi hồ sơ địa điểm
              </Link>
            )}
          />
        </section>
      ) : (
        <section className="owner-stadium-grid" aria-label="Danh sách địa điểm">
          {stadiumsQuery.data.map((stadium) => (
            <article className="owner-stadium-card" key={stadium.id}>
              <div className="owner-stadium-card__heading">
                <div>
                  <p>Địa điểm #{stadium.id}</p>
                  <h2>{stadium.name}</h2>
                </div>
                <StatusBadge
                  status={stadium.status}
                  label={stadiumStatusLabels[stadium.status]}
                  tone={stadiumStatusTones[stadium.status]}
                />
              </div>
              <dl className="owner-stadium-card__details">
                <div>
                  <dt>Địa chỉ</dt>
                  <dd>{formatStadiumAddress(stadium)}</dd>
                </div>
                <div>
                  <dt>Điện thoại</dt>
                  <dd>{stadium.phone}</dd>
                </div>
				{stadium.rejectionReason && (
				  <div>
					<dt>Lý do từ chối</dt>
					<dd>{stadium.rejectionReason}</dd>
				  </div>
				)}
              </dl>
              <div className="owner-entity-actions">
                <Link
                  className="button button--secondary"
                  to={`/owner/stadiums/${stadium.id}`}
                >
                  Chi tiết & sân
                </Link>
                <Link
                  className="button button--secondary"
                  to={`/owner/stadiums/${stadium.id}/edit`}
                >
                  Chỉnh sửa
                </Link>
                <StadiumStatusActionButton
                  stadium={stadium}
                  onError={setActionError}
                />
              </div>
            </article>
          ))}
        </section>
      )}
    </PageContainer>
  )
}
