import { useState, type FormEvent } from 'react'

import { apiClient } from '../../../api/apiClient'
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
import { AdminActionModal } from '../components/AdminActionModal'
import { AdminPageHeader } from '../components/AdminPageHeader'
import {
  formatAdminDateTime,
  getAdminStatusTone,
} from '../components/adminFormatters'
import {
  useAdminStadiums,
  useApproveAdminStadium,
  useRejectAdminStadium,
} from '../hooks/useAdmin'
import type {
  AdminStadium,
  AdminStadiumFilters,
  AdminStadiumStatus,
} from '../types/admin'

const statusLabels: Record<AdminStadiumStatus, string> = {
  DRAFT: 'Bản nháp',
  PENDING_APPROVAL: 'Chờ duyệt',
  ACTIVE: 'Đang hoạt động',
  INACTIVE: 'Ngừng hoạt động',
  REJECTED: 'Đã từ chối',
}

type StadiumAction = {
  kind: 'approve' | 'reject'
  stadium: AdminStadium
}

const initialFilters: AdminStadiumFilters = {
  status: 'PENDING_APPROVAL',
  page: 0,
  size: 10,
}

export function AdminStadiumsPage() {
  const [filters, setFilters] = useState<AdminStadiumFilters>(initialFilters)
  const [keyword, setKeyword] = useState('')
  const [city, setCity] = useState('')
  const [ownerId, setOwnerId] = useState('')
  const [status, setStatus] = useState<AdminStadiumStatus | ''>('PENDING_APPROVAL')
  const [action, setAction] = useState<StadiumAction>()
  const [reason, setReason] = useState('')
  const [actionError, setActionError] = useState<string>()
  const [resultMessage, setResultMessage] = useState<string>()
  const stadiumsQuery = useAdminStadiums(filters)
  const approveMutation = useApproveAdminStadium()
  const rejectMutation = useRejectAdminStadium()
  const isActionPending = approveMutation.isPending || rejectMutation.isPending

	const openEvidence = async (evidenceId: number) => {
		const response = await apiClient.get(
			`/api/owner-request-files/${evidenceId}/content`,
			{ responseType: 'blob' },
		)
		const url = URL.createObjectURL(response.data)
		window.open(url, '_blank', 'noopener,noreferrer')
		window.setTimeout(() => URL.revokeObjectURL(url), 60_000)
	}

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

  const openAction = (kind: StadiumAction['kind'], stadium: AdminStadium) => {
    setAction({ kind, stadium })
    setReason('')
    setActionError(undefined)
  }

  const closeAction = () => {
    if (isActionPending) return
    setAction(undefined)
    setActionError(undefined)
  }

  const confirmAction = async () => {
    if (!action || isActionPending) return

    setActionError(undefined)
    setResultMessage(undefined)
    try {
      const updatedStadium = action.kind === 'approve'
        ? await approveMutation.mutateAsync(action.stadium.id)
        : await rejectMutation.mutateAsync({
            stadiumId: action.stadium.id,
            reason,
          })
      setResultMessage(
        `${updatedStadium.name} đã được ${
          updatedStadium.status === 'ACTIVE' ? 'phê duyệt' : 'từ chối'
        }.`,
      )
      setAction(undefined)
    } catch (error) {
      setActionError(error instanceof Error
        ? error.message
        : 'Không thể kiểm duyệt sân.')
    }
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
	  render: (item) => (
		<div className="admin-primary-cell">
		  <strong>{item.representativeName || 'Chưa có người đại diện'}</strong>
		  <span>{item.contactEmail || item.phone}</span>
		  {item.googleMapsUrl && (
			<a href={item.googleMapsUrl} target="_blank" rel="noopener noreferrer">
			  Mở Google Maps
			</a>
		  )}
		  {(item.evidences ?? []).map((evidence) => evidence.sourceType === 'FILE' ? (
			<button
			  key={evidence.id}
			  className="button button--secondary button--small"
			  type="button"
			  onClick={() => void openEvidence(evidence.id)}
			>
			  {evidence.title || evidence.originalFileName || `Minh chứng #${evidence.id}`}
			</button>
		  ) : (
			<a
			  key={evidence.id}
			  href={evidence.externalUrl ?? '#'}
			  target="_blank"
			  rel="noopener noreferrer"
			>
			  {evidence.title || `Minh chứng #${evidence.id}`}
			</a>
		  ))}
		</div>
	  ),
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
    {
      key: 'actions',
      header: 'Thao tác',
      className: 'data-table__actions',
      render: (item) => item.status === 'PENDING_APPROVAL' ? (
        <div className="admin-row-actions">
          <button
            className="button button--secondary button--small"
            type="button"
            disabled={isActionPending}
            onClick={() => openAction('reject', item)}
          >
            Từ chối
          </button>
          <button
            className="button button--small"
            type="button"
            disabled={isActionPending}
            onClick={() => openAction('approve', item)}
          >
            Phê duyệt
          </button>
        </div>
      ) : (
        <span className="admin-muted">Không có thao tác</span>
      ),
    },
  ]

  const stadiumsPage = stadiumsQuery.data

  return (
    <PageContainer className="admin-page">
      <AdminPageHeader
        eyebrow="Admin / Stadiums"
		title="Kiểm duyệt địa điểm"
		description="Kiểm tra thông tin, vị trí và minh chứng trước khi phê duyệt địa điểm."
      />

      <form className="admin-filter-card admin-filter-card--stadiums" onSubmit={applyFilters}>
        <label>
          <span>Từ khóa</span>
          <input
            type="search"
            maxLength={255}
            placeholder="Tên hoặc địa chỉ sân"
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

      {resultMessage && <div className="admin-result" role="status">{resultMessage}</div>}

      {stadiumsQuery.isPending ? (
        <LoadingSpinner label="Đang tải danh sách sân..." size="large" />
      ) : stadiumsQuery.isError ? (
        <ErrorMessage
          message={stadiumsQuery.error instanceof Error
            ? stadiumsQuery.error.message
            : 'Không thể tải danh sách sân.'}
          onRetry={() => void stadiumsQuery.refetch()}
        />
      ) : !stadiumsPage || stadiumsPage.content.length === 0 ? (
        <EmptyState
          title="Không tìm thấy sân"
          description="Hãy thay đổi bộ lọc và thử lại."
        />
      ) : (
        <section className="admin-table-card">
          <DataTable
            caption="Danh sách sân bóng"
            columns={columns}
            items={stadiumsPage.content}
            getRowKey={(item) => item.id}
          />
          <div className="admin-table-card__footer">
            <span>{stadiumsPage.totalElements} sân bóng</span>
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

      <AdminActionModal
        isOpen={Boolean(action)}
        title={action?.kind === 'approve' ? 'Phê duyệt sân?' : 'Từ chối sân?'}
        description={action ? `Xác nhận xử lý sân ${action.stadium.name}.` : ''}
        confirmLabel={action?.kind === 'approve' ? 'Phê duyệt' : 'Từ chối'}
        isPending={isActionPending}
        isDangerous={action?.kind === 'reject'}
        reason={reason}
        reasonLabel={action?.kind === 'reject' ? 'Lý do từ chối' : undefined}
        reasonRequired={action?.kind === 'reject'}
        reasonMaxLength={1000}
        error={actionError}
        onReasonChange={setReason}
        onCancel={closeAction}
        onConfirm={() => void confirmAction()}
      />
    </PageContainer>
  )
}
