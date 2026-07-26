import { useState } from 'react'
import { Link } from 'react-router-dom'

import { PageContainer } from '../../../components/layout'
import {
  DataTable,
  EmptyState,
  ErrorMessage,
  LoadingSpinner,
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
  useAdminOwnerRequests,
  useApproveAdminOwnerRequest,
  useRejectAdminOwnerRequest,
} from '../hooks/useAdmin'
import type {
  AdminOwnerRequest,
  AdminOwnerRequestStatus,
} from '../types/admin'

const statusLabels: Record<AdminOwnerRequestStatus, string> = {
  PENDING: 'Chờ duyệt',
  APPROVED: 'Đã duyệt',
  REJECTED: 'Đã từ chối',
  CANCELLED: 'Đã hủy',
}

type OwnerRequestAction = {
  kind: 'approve' | 'reject'
  request: AdminOwnerRequest
}

function isSafeDocumentUrl(value: string) {
  try {
    const url = new URL(value)
    return url.protocol === 'http:' || url.protocol === 'https:'
  } catch {
    return false
  }
}

export function AdminOwnerRequestsPage() {
  const [status, setStatus] = useState<AdminOwnerRequestStatus | ''>('PENDING')
  const [action, setAction] = useState<OwnerRequestAction>()
  const [reason, setReason] = useState('')
  const [actionError, setActionError] = useState<string>()
  const [resultMessage, setResultMessage] = useState<string>()
  const requestsQuery = useAdminOwnerRequests(status || undefined)
  const approveMutation = useApproveAdminOwnerRequest()
  const rejectMutation = useRejectAdminOwnerRequest()
  const isActionPending = approveMutation.isPending || rejectMutation.isPending

  const openAction = (kind: OwnerRequestAction['kind'], request: AdminOwnerRequest) => {
    setAction({ kind, request })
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
      const updatedRequest = action.kind === 'approve'
        ? await approveMutation.mutateAsync(action.request.id)
        : await rejectMutation.mutateAsync({
            requestId: action.request.id,
            rejectionReason: reason,
          })
      setResultMessage(
        `Hồ sơ ${updatedRequest.businessName} đã được ${
          updatedRequest.status === 'APPROVED' ? 'phê duyệt' : 'từ chối'
        }.`,
      )
      setAction(undefined)
    } catch (error) {
      setActionError(error instanceof Error
        ? error.message
        : 'Không thể xử lý yêu cầu chủ sân.')
    }
  }

  const columns: DataTableColumn<AdminOwnerRequest>[] = [
    {
      key: 'business',
      header: 'Hồ sơ',
      render: (item) => (
        <div className="admin-primary-cell">
          <strong><Link to={`/admin/owner-requests/${item.id}`}>{item.businessName}</Link></strong>
          <span>User #{item.userId}</span>
          <span>{item.contactPhone}</span>
        </div>
      ),
    },
    {
      key: 'documents',
      header: 'Tài liệu xác minh',
      render: (item) => (
        <div className="admin-document-list">
          {item.verificationDocuments.map((documentUrl, index) => (
            isSafeDocumentUrl(documentUrl) ? (
              <a
                href={documentUrl}
                target="_blank"
                rel="noreferrer"
                key={`${documentUrl}-${index}`}
              >
                Tài liệu {index + 1}
              </a>
            ) : (
              <span key={`${documentUrl}-${index}`}>Tài liệu {index + 1} không hợp lệ</span>
            )
          ))}
        </div>
      ),
    },
    {
      key: 'status',
      header: 'Trạng thái',
      render: (item) => (
        <div className="admin-primary-cell">
          <StatusBadge
            status={item.status}
            label={statusLabels[item.status]}
            tone={getAdminStatusTone(item.status)}
          />
          {item.rejectionReason && <span>{item.rejectionReason}</span>}
        </div>
      ),
    },
    {
      key: 'createdAt',
      header: 'Ngày gửi',
      render: (item) => formatAdminDateTime(item.createdAt),
    },
    {
      key: 'actions',
      header: 'Thao tác',
      className: 'data-table__actions',
      render: (item) => item.status === 'PENDING' ? (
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
        <span className="admin-muted">Đã xử lý</span>
      ),
    },
  ]

  const requests = requestsQuery.data ?? []

  return (
    <PageContainer className="admin-page">
      <AdminPageHeader
        eyebrow="Admin / Owner requests"
        title="Yêu cầu chủ sân"
        description="Kiểm tra thông tin từ response backend trước khi phê duyệt hoặc từ chối."
        action={(
          <label className="admin-header-filter">
            <span>Trạng thái</span>
            <select
              value={status}
              onChange={(event) => setStatus(event.target.value as AdminOwnerRequestStatus | '')}
            >
              <option value="">Tất cả</option>
              {Object.entries(statusLabels).map(([value, label]) => (
                <option value={value} key={value}>{label}</option>
              ))}
            </select>
          </label>
        )}
      />

      {resultMessage && <div className="admin-result" role="status">{resultMessage}</div>}

      {requestsQuery.isPending ? (
        <LoadingSpinner label="Đang tải yêu cầu chủ sân..." size="large" />
      ) : requestsQuery.isError ? (
        <ErrorMessage
          message={requestsQuery.error instanceof Error
            ? requestsQuery.error.message
            : 'Không thể tải yêu cầu chủ sân.'}
          onRetry={() => void requestsQuery.refetch()}
        />
      ) : requests.length === 0 ? (
        <EmptyState
          title="Không có yêu cầu phù hợp"
          description="Hiện không có hồ sơ ở trạng thái đã chọn."
        />
      ) : (
        <section className="admin-table-card">
          <DataTable
            caption="Danh sách yêu cầu chủ sân"
            columns={columns}
            items={requests}
            getRowKey={(item) => item.id}
          />
          <div className="admin-table-card__footer">
            <span>{requests.length} hồ sơ</span>
          </div>
        </section>
      )}

      <AdminActionModal
        isOpen={Boolean(action)}
        title={action?.kind === 'approve' ? 'Phê duyệt hồ sơ?' : 'Từ chối hồ sơ?'}
        description={action
          ? `Xác nhận xử lý hồ sơ ${action.request.businessName}.`
          : ''}
        confirmLabel={action?.kind === 'approve' ? 'Phê duyệt' : 'Từ chối'}
        isPending={isActionPending}
        isDangerous={action?.kind === 'reject'}
        reason={reason}
        reasonLabel={action?.kind === 'reject' ? 'Lý do từ chối' : undefined}
        reasonRequired={action?.kind === 'reject'}
        reasonMaxLength={500}
        error={actionError}
        onReasonChange={setReason}
        onCancel={closeAction}
        onConfirm={() => void confirmAction()}
      />
    </PageContainer>
  )
}
