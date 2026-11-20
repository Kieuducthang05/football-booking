import { useState, type FormEvent } from 'react'

import { PageContainer } from '../../../components/layout'
import {
  DataTable,
  EmptyState,
  ErrorMessage,
  LoadingSpinner,
  Pagination,
  StatusBadge,
  type DataTableColumn,
} from '../../../components/ui'
import { getEvidenceUrl, getGoogleMapsUrl } from '../../stadium-application/stadiumApplicationUrls'
import { AdminEvidenceDownloadButton } from '../components/AdminEvidenceDownloadButton'
import { AdminPageHeader } from '../components/AdminPageHeader'
import {
  formatAdminDateTime,
  getAdminStatusTone,
} from '../components/adminFormatters'
import { useAdminStadiums } from '../hooks/useAdmin'
import type {
  AdminStadium,
  AdminStadiumFilters,
  AdminStadiumStatus,
} from '../types/admin'

const statusLabels: Record<AdminStadiumStatus, string> = {
  DRAFT: 'Bản nháp',
  PENDING_APPROVAL: 'Chờ duyệt (dữ liệu cũ)',
  ACTIVE: 'Đang hoạt động',
  INACTIVE: 'Ngừng hoạt động',
  REJECTED: 'Đã từ chối',
}

const initialFilters: AdminStadiumFilters = {
  page: 0,
  size: 10,
}

export function AdminStadiumsPage() {
  const [filters, setFilters] = useState<AdminStadiumFilters>(initialFilters)
  const [keyword, setKeyword] = useState('')
  const [city, setCity] = useState('')
  const [ownerId, setOwnerId] = useState('')
  const [status, setStatus] = useState<AdminStadiumStatus | ''>('')
  const stadiumsQuery = useAdminStadiums(filters)

  const applyFilters = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    setFilters({
      keyword: keyword.trim() || undefined,
      city: city.trim() || undefined,
      ownerId: ownerId ? Number(ownerId) : undefined,
      status: status || undefined,
      page: 0,
      size: filters.size,
    })
  }

  const clearFilters = () => {
    setKeyword('')
    setCity('')
    setOwnerId('')
    setStatus('')
    setFilters({ page: 0, size: 10 })
  }

  const columns: DataTableColumn<AdminStadium>[] = [
    {
      key: 'stadium',
	  header: 'Địa điểm',
      render: (item) => (
        <div className="admin-primary-cell">
          <strong>{item.name}</strong>
          <span>#{item.id} · Owner #{item.ownerId}</span>
          <span>{item.phone}</span>
        </div>
      ),
    },
    {
      key: 'verification',
      header: 'Hồ sơ xác minh',
      render: (item) => {
        const mapUrl = getGoogleMapsUrl(item.googleMapsUrl)
        return (
          <div className="admin-primary-cell">
            <strong>{item.representativeName || 'Chưa có người đại diện'}</strong>
            <span>{item.contactEmail || item.phone}</span>
            {mapUrl && (
              <a href={mapUrl} target="_blank" rel="noopener noreferrer">Mở Google Maps</a>
            )}
            {(item.evidences ?? []).map((evidence) => {
              const label = evidence.title || evidence.originalFileName || `Minh chứng #${evidence.id}`
              if (evidence.sourceType === 'FILE') {
                return (
                  <AdminEvidenceDownloadButton
                    key={evidence.id}
                    evidenceId={evidence.id}
                    fileName={evidence.originalFileName}
                    label={label}
                  />
                )
              }

              const href = getEvidenceUrl(evidence.externalUrl)
              return href ? (
                <a key={evidence.id} href={href} target="_blank" rel="noopener noreferrer">{label}</a>
              ) : <span key={evidence.id}>{label}</span>
            })}
          </div>
        )
      },
    },
    {
      key: 'address',
      header: 'Địa chỉ',
      render: (item) => (
        <div className="admin-primary-cell">
          <strong>{item.city}</strong>
          <span>{[item.address, item.ward, item.district].filter(Boolean).join(', ')}</span>
        </div>
      ),
    },
    {
      key: 'status',
      header: 'Trạng thái',
      render: (item) => (
        <StatusBadge
          status={item.status}
          label={statusLabels[item.status]}
          tone={getAdminStatusTone(item.status)}
        />
      ),
    },
    {
      key: 'createdAt',
      header: 'Ngày tạo',
      render: (item) => formatAdminDateTime(item.createdAt),
    },
  ]

  const stadiumsPage = stadiumsQuery.data

  return (
    <PageContainer className="admin-page">
      <AdminPageHeader
        eyebrow="Admin / Stadiums"
		title="Địa điểm sân bóng"
		description="Tra cứu các địa điểm đã được tạo; việc xét duyệt được thực hiện tại mục Hồ sơ địa điểm."
      />

      <form className="admin-filter-card admin-filter-card--stadiums" onSubmit={applyFilters}>
        <label>
          <span>Từ khóa</span>
          <input
            type="search"
            maxLength={255}
            placeholder="Tên hoặc địa chỉ địa điểm"
            value={keyword}
            onChange={(event) => setKeyword(event.target.value)}
          />
        </label>
        <label>
          <span>Thành phố</span>
          <input
            type="text"
            maxLength={100}
            value={city}
            onChange={(event) => setCity(event.target.value)}
          />
        </label>
        <label>
          <span>Owner ID</span>
          <input
            type="number"
            min={1}
            step={1}
            value={ownerId}
            onChange={(event) => setOwnerId(event.target.value)}
          />
        </label>
        <label>
          <span>Trạng thái</span>
          <select
            value={status}
            onChange={(event) => setStatus(event.target.value as AdminStadiumStatus | '')}
          >
            <option value="">Tất cả</option>
            {Object.entries(statusLabels).map(([value, label]) => (
              <option value={value} key={value}>{label}</option>
            ))}
          </select>
        </label>
        <div className="admin-filter-card__actions">
          <button className="button button--secondary" type="button" onClick={clearFilters}>
            Xóa lọc
          </button>
          <button className="button" type="submit">Áp dụng</button>
        </div>
      </form>

      {stadiumsQuery.isPending ? (
        <LoadingSpinner label="Đang tải danh sách địa điểm..." size="large" />
      ) : stadiumsQuery.isError ? (
        <ErrorMessage
          message={stadiumsQuery.error instanceof Error
            ? stadiumsQuery.error.message
            : 'Không thể tải danh sách địa điểm.'}
          onRetry={() => void stadiumsQuery.refetch()}
        />
      ) : !stadiumsPage || stadiumsPage.content.length === 0 ? (
        <EmptyState
          title="Không tìm thấy địa điểm"
          description="Hãy thay đổi bộ lọc và thử lại."
        />
      ) : (
        <section className="admin-table-card">
          <DataTable
            caption="Danh sách địa điểm sân bóng"
            columns={columns}
            items={stadiumsPage.content}
            getRowKey={(item) => item.id}
          />
          <div className="admin-table-card__footer">
            <span>{stadiumsPage.totalElements} địa điểm</span>
            <Pagination
              currentPage={stadiumsPage.page + 1}
              totalPages={stadiumsPage.totalPages}
              onPageChange={(nextPage) => setFilters((current) => ({
                ...current,
                page: nextPage - 1,
              }))}
            />
          </div>
        </section>
      )}

    </PageContainer>
  )
}
