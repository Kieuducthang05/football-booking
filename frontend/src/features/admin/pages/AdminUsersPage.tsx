import { useState, type FormEvent } from 'react'

import { ApiError } from '../../../api/apiError'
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
import { useAuth } from '../../auth'
import { AdminActionModal } from '../components/AdminActionModal'
import { AdminPageHeader } from '../components/AdminPageHeader'
import {
  formatAdminDateTime,
  getAdminStatusTone,
} from '../components/adminFormatters'
import {
  useAdminUsers,
  useChangeAdminUserStatus,
} from '../hooks/useAdmin'
import type {
  AdminUser,
  AdminUserFilters,
  AdminUserRole,
  AdminUserStatus,
} from '../types/admin'

const roleLabels: Record<AdminUserRole, string> = {
  CUSTOMER: 'Khách hàng',
  OWNER: 'Chủ sân',
  OWNER_STAFF: 'Nhân viên sân',
  ADMIN: 'Quản trị viên',
}

const statusLabels: Record<AdminUserStatus, string> = {
  ACTIVE: 'Đang hoạt động',
  BLOCKED: 'Đã khóa',
  DELETED: 'Đã xóa',
}

interface UserAction {
  user: AdminUser
  targetStatus: Extract<AdminUserStatus, 'ACTIVE' | 'BLOCKED'>
}

const initialFilters: AdminUserFilters = {
  page: 0,
  size: 10,
}

export function AdminUsersPage() {
  const { user: currentUser } = useAuth()
  const [filters, setFilters] = useState<AdminUserFilters>(initialFilters)
  const [keyword, setKeyword] = useState('')
  const [role, setRole] = useState<AdminUserRole | ''>('')
  const [status, setStatus] = useState<AdminUserStatus | ''>('')
  const [action, setAction] = useState<UserAction>()
  const [reason, setReason] = useState('')
  const [actionError, setActionError] = useState<string>()
  const [resultMessage, setResultMessage] = useState<string>()
  const usersQuery = useAdminUsers(filters)
  const statusMutation = useChangeAdminUserStatus()

  const applyFilters = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    setFilters({
      keyword: keyword.trim() || undefined,
      role: role || undefined,
      status: status || undefined,
      page: 0,
      size: filters.size,
    })
  }

  const clearFilters = () => {
    setKeyword('')
    setRole('')
    setStatus('')
    setFilters(initialFilters)
  }

  const openAction = (
    targetUser: AdminUser,
    targetStatus: Extract<AdminUserStatus, 'ACTIVE' | 'BLOCKED'>,
  ) => {
    setAction({ user: targetUser, targetStatus })
    setReason('')
    setActionError(undefined)
  }

  const closeAction = () => {
    if (statusMutation.isPending) return
    setAction(undefined)
    setActionError(undefined)
  }

  const confirmAction = async () => {
    if (!action || statusMutation.isPending) return

    setActionError(undefined)
    setResultMessage(undefined)
    try {
      const updatedUser = await statusMutation.mutateAsync({
        userId: action.user.id,
        status: action.targetStatus,
        reason,
      })
      setResultMessage(
        `${updatedUser.fullName} đã được ${updatedUser.status === 'BLOCKED' ? 'khóa' : 'mở khóa'}.`,
      )
      setAction(undefined)
    } catch (error) {
      const message = error instanceof ApiError && error.code === 'ADMIN_SELF_BLOCK_NOT_ALLOWED'
        ? 'Bạn không thể khóa chính tài khoản quản trị đang đăng nhập.'
        : error instanceof Error
          ? error.message
          : 'Không thể cập nhật trạng thái người dùng.'
      setActionError(message)
    }
  }

  const columns: DataTableColumn<AdminUser>[] = [
    {
      key: 'user',
      header: 'Người dùng',
      render: (item) => (
        <div className="admin-primary-cell">
          <strong>{item.fullName}</strong>
          <span>{item.email}</span>
          {item.phone && <span>{item.phone}</span>}
        </div>
      ),
    },
    {
      key: 'role',
      header: 'Vai trò',
      render: (item) => roleLabels[item.role],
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
      render: (item) => {
        if (item.status === 'DELETED') {
          return <span className="admin-muted">Không thể thay đổi</span>
        }

        const isSelfBlock = item.id === currentUser?.id && item.status === 'ACTIVE'
        return (
          <button
            className={item.status === 'ACTIVE'
              ? 'button button--danger-outline button--small'
              : 'button button--secondary button--small'}
            type="button"
            disabled={statusMutation.isPending || isSelfBlock}
            title={isSelfBlock ? 'Không thể tự khóa tài khoản quản trị' : undefined}
            onClick={() => openAction(
              item,
              item.status === 'ACTIVE' ? 'BLOCKED' : 'ACTIVE',
            )}
          >
            {item.status === 'ACTIVE' ? 'Khóa' : 'Mở khóa'}
          </button>
        )
      },
    },
  ]

  const usersPage = usersQuery.data

  return (
    <PageContainer className="admin-page">
      <AdminPageHeader
        eyebrow="Admin / Users"
        title="Quản lý người dùng"
        description="Tìm kiếm, lọc và thay đổi trạng thái tài khoản theo quyền backend."
      />

      <form className="admin-filter-card admin-filter-card--users" onSubmit={applyFilters}>
        <label>
          <span>Từ khóa</span>
          <input
            type="search"
            maxLength={254}
            placeholder="Email, họ tên hoặc số điện thoại"
            value={keyword}
            onChange={(event) => setKeyword(event.target.value)}
          />
        </label>
        <label>
          <span>Vai trò</span>
          <select value={role} onChange={(event) => setRole(event.target.value as AdminUserRole | '')}>
            <option value="">Tất cả vai trò</option>
            {Object.entries(roleLabels).map(([value, label]) => (
              <option value={value} key={value}>{label}</option>
            ))}
          </select>
        </label>
        <label>
          <span>Trạng thái</span>
          <select
            value={status}
            onChange={(event) => setStatus(event.target.value as AdminUserStatus | '')}
          >
            <option value="">Tất cả trạng thái</option>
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

      {usersQuery.isPending ? (
        <LoadingSpinner label="Đang tải người dùng..." size="large" />
      ) : usersQuery.isError ? (
        <ErrorMessage
          message={usersQuery.error instanceof Error
            ? usersQuery.error.message
            : 'Không thể tải danh sách người dùng.'}
          onRetry={() => void usersQuery.refetch()}
        />
      ) : !usersPage || usersPage.content.length === 0 ? (
        <EmptyState
          title="Không tìm thấy người dùng"
          description="Hãy thay đổi bộ lọc và thử lại."
        />
      ) : (
        <section className="admin-table-card" aria-label="Kết quả người dùng">
          <DataTable
            caption="Danh sách người dùng"
            columns={columns}
            items={usersPage.content}
            getRowKey={(item) => item.id}
          />
          <div className="admin-table-card__footer">
            <span>{usersPage.totalElements} người dùng</span>
            <Pagination
              currentPage={usersPage.page + 1}
              totalPages={usersPage.totalPages}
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
        title={action?.targetStatus === 'BLOCKED' ? 'Khóa người dùng?' : 'Mở khóa người dùng?'}
        description={action
          ? `Xác nhận thay đổi trạng thái tài khoản ${action.user.email}.`
          : ''}
        confirmLabel={action?.targetStatus === 'BLOCKED' ? 'Khóa tài khoản' : 'Mở khóa'}
        isPending={statusMutation.isPending}
        isDangerous={action?.targetStatus === 'BLOCKED'}
        reason={reason}
        reasonLabel="Lý do (không bắt buộc)"
        reasonMaxLength={1000}
        error={actionError}
        onReasonChange={setReason}
        onCancel={closeAction}
        onConfirm={() => void confirmAction()}
      />
    </PageContainer>
  )
}
