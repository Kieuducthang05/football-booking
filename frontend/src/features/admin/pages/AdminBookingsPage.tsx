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
import { AdminPageHeader } from '../components/AdminPageHeader'
import {
  formatAdminCurrency,
  formatAdminDate,
  formatAdminDateTime,
  formatAdminTime,
  getAdminStatusTone,
} from '../components/adminFormatters'
import { useAdminBookings } from '../hooks/useAdmin'
import type {
  AdminBooking,
  AdminBookingFilters,
  AdminBookingStatus,
} from '../types/admin'

const statusLabels: Record<AdminBookingStatus, string> = {
  PENDING_PAYMENT: 'Chờ thanh toán',
  PENDING_CONFIRMATION: 'Chờ xác nhận',
  CONFIRMED: 'Đã xác nhận',
  COMPLETED: 'Hoàn thành',
  CANCELLED: 'Đã hủy',
  REJECTED: 'Bị từ chối',
  EXPIRED: 'Đã hết hạn',
}

const initialFilters: AdminBookingFilters = {
  page: 0,
  size: 10,
}

export function AdminBookingsPage() {
  const [filters, setFilters] = useState<AdminBookingFilters>(initialFilters)
  const [customerId, setCustomerId] = useState('')
  const [stadiumId, setStadiumId] = useState('')
  const [fieldId, setFieldId] = useState('')
  const [date, setDate] = useState('')
  const [status, setStatus] = useState<AdminBookingStatus | ''>('')
  const bookingsQuery = useAdminBookings(filters)

  const applyFilters = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    setFilters({
      customerId: customerId ? Number(customerId) : undefined,
      stadiumId: stadiumId ? Number(stadiumId) : undefined,
      fieldId: fieldId ? Number(fieldId) : undefined,
      date: date || undefined,
      status: status || undefined,
      page: 0,
      size: filters.size,
    })
  }

  const clearFilters = () => {
    setCustomerId('')
    setStadiumId('')
    setFieldId('')
    setDate('')
    setStatus('')
    setFilters(initialFilters)
  }

  const columns: DataTableColumn<AdminBooking>[] = [
    {
      key: 'booking',
      header: 'Booking',
      render: (item) => (
        <div className="admin-primary-cell">
          <strong>{item.bookingCode}</strong>
          <span>#{item.id}</span>
          <span>Tạo {formatAdminDateTime(item.createdAt)}</span>
        </div>
      ),
    },
    {
      key: 'relations',
      header: 'Liên quan',
      render: (item) => (
        <div className="admin-primary-cell">
          <span>Customer #{item.customerId}</span>
          <span>Owner #{item.ownerId}</span>
          <span>Stadium #{item.stadiumId} · Field #{item.fieldId}</span>
        </div>
      ),
    },
    {
      key: 'schedule',
      header: 'Lịch đặt',
      render: (item) => (
        <div className="admin-primary-cell">
          <strong>{formatAdminDate(item.bookingDate)}</strong>
          <span>{formatAdminTime(item.startTime)} – {formatAdminTime(item.endTime)}</span>
        </div>
      ),
    },
    {
      key: 'totalPrice',
      header: 'Tổng tiền',
      render: (item) => <strong>{formatAdminCurrency(item.totalPrice)}</strong>,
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
  ]

  const bookingsPage = bookingsQuery.data

  return (
    <PageContainer className="admin-page">
      <AdminPageHeader
        eyebrow="Admin / Bookings"
        title="Tổng quan booking"
        description="Màn hình chỉ đọc, sử dụng đúng các bộ lọc được OpenAPI hỗ trợ."
      />

      <form className="admin-filter-card admin-filter-card--bookings" onSubmit={applyFilters}>
        <label>
          <span>Customer ID</span>
          <input
            type="number"
            min={1}
            step={1}
            value={customerId}
            onChange={(event) => setCustomerId(event.target.value)}
          />
        </label>
        <label>
          <span>Stadium ID</span>
          <input
            type="number"
            min={1}
            step={1}
            value={stadiumId}
            onChange={(event) => setStadiumId(event.target.value)}
          />
        </label>
        <label>
          <span>Field ID</span>
          <input
            type="number"
            min={1}
            step={1}
            value={fieldId}
            onChange={(event) => setFieldId(event.target.value)}
          />
        </label>
        <label>
          <span>Ngày đặt</span>
          <input
            type="date"
            value={date}
            onChange={(event) => setDate(event.target.value)}
          />
        </label>
        <label>
          <span>Trạng thái</span>
          <select
            value={status}
            onChange={(event) => setStatus(event.target.value as AdminBookingStatus | '')}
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

      {bookingsQuery.isPending ? (
        <LoadingSpinner label="Đang tải booking..." size="large" />
      ) : bookingsQuery.isError ? (
        <ErrorMessage
          message={bookingsQuery.error instanceof Error
            ? bookingsQuery.error.message
            : 'Không thể tải danh sách booking.'}
          onRetry={() => void bookingsQuery.refetch()}
        />
      ) : !bookingsPage || bookingsPage.content.length === 0 ? (
        <EmptyState
          title="Không tìm thấy booking"
          description="Hãy thay đổi bộ lọc và thử lại."
        />
      ) : (
        <section className="admin-table-card">
          <DataTable
            caption="Danh sách booking toàn hệ thống"
            columns={columns}
            items={bookingsPage.content}
            getRowKey={(item) => item.id}
          />
          <div className="admin-table-card__footer">
            <span>{bookingsPage.totalElements} booking</span>
            <Pagination
              currentPage={bookingsPage.page + 1}
              totalPages={bookingsPage.totalPages}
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
