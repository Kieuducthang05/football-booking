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
  useAdminStadiumApplications,
  useApproveAdminStadiumApplication,
  useRejectAdminStadiumApplication,
} from '../hooks/useAdmin'
import type {
  AdminStadiumApplication,
  AdminStadiumApplicationStatus,
} from '../types/admin'

const statusLabels: Record<AdminStadiumApplicationStatus, string> = {
  PENDING: 'Chờ duyệt',
  APPROVED: 'Đã duyệt',
  REJECTED: 'Đã từ chối',
  CANCELLED: 'Đã hủy',
}

type StadiumApplicationAction = {
  kind: 'approve' | 'reject'
  application: AdminStadiumApplication
}

function isSafeDocumentUrl(value: string) {
  try {
    const url = new URL(value)
    return url.protocol === 'http:' || url.protocol === 'https:'
  } catch {
    return false
  }
}

export function AdminStadiumApplicationsPage() {
  const [status, setStatus] = useState<AdminStadiumApplicationStatus | ''>('PENDING')
  const [action, setAction] = useState<StadiumApplicationAction>()
  const [reason, setReason] = useState('')
  const [actionError, setActionError] = useState<string>()
  const [resultMessage, setResultMessage] = useState<string>()
  const requestsQuery = useAdminStadiumApplications(status || undefined)
  const approveMutation = useApproveAdminStadiumApplication()
  const rejectMutation = useRejectAdminStadiumApplication()
  const isActionPending = approveMutation.isPending || rejectMutation.isPending

  const openAction = (kind: StadiumApplicationAction['kind'], application: AdminStadiumApplication) => {
    setAction({ kind, application })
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
        ? await approveMutation.mutateAsync(action.application.id)
        : await rejectMutation.mutateAsync({
            applicationId: action.application.id,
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
        : 'Không thể xử lý hồ sơ địa điểm.')
    }
  }

  const columns: DataTableColumn<AdminStadiumApplication>[] = [
    {
      key: 'business',
      header: 'Hồ sơ',
      render: (item) => (
        <div className="admin-primary-cell">
          <strong><Link to={`/admin/stadium-applications/${item.id}`}>{item.businessName}</Link></strong>
          <span>User #{item.userId}</span>
          <span>{item.applicantRole === 'CUSTOMER' ? 'Địa điểm đầu tiên' : 'Địa điểm bổ sung'}</span>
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
        eyebrow="Admin / Stadium applications"
        title="Hồ sơ địa điểm"
        description="Kiểm tra thông tin địa điểm và minh chứng trước khi phê duyệt hoặc từ chối."
        action={(
          <label className="admin-header-filter">
            <span>Trạng thái</span>
            <select
              value={status}
              onChange={(event) => setStatus(event.target.value as AdminStadiumApplicationStatus | '')}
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
        <LoadingSpinner label="Đang tải hồ sơ địa điểm..." size="large" />
      ) : requestsQuery.isError ? (
        <ErrorMessage
          message={requestsQuery.error instanceof Error
            ? requestsQuery.error.message
            : 'Không thể tải hồ sơ địa điểm.'}
          onRetry={() => void requestsQuery.refetch()}
        />
      ) : requests.length === 0 ? (
        <EmptyState
          title="Không có hồ sơ phù hợp"
          description="Hiện không có hồ sơ ở trạng thái đã chọn."
        />
      ) : (
        <section className="admin-table-card">
          <DataTable
            caption="Danh sách hồ sơ địa điểm"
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
          ? `Xác nhận xử lý hồ sơ ${action.application.businessName}.`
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
