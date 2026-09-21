import {
  useEffect,
  useMemo,
} from 'react'
import {
  Link,
  useSearchParams,
} from 'react-router-dom'

import { PageContainer } from '../../../components/layout'
import {
  EmptyState,
  ErrorMessage,
  LoadingSpinner,
  Pagination,
} from '../../../components/ui'
import {
  BookingStatusBadge,
  bookingStatusLabels,
  formatBookingDate,
  formatBookingPrice,
  formatBookingTime,
} from '../../bookings/components'
import type { BookingStatus } from '../../bookings/types/booking'
import { OwnerOfflineBookingForm } from '../components/OwnerOfflineBookingForm'
import {
  useOwnerBookingCatalog,
  useOwnerBookings,
} from '../hooks/useOwnerBookings'

const PAGE_SIZE = 10
const bookingStatuses = Object.keys(bookingStatusLabels) as BookingStatus[]

function readPositiveInteger(value: string | null) {
  if (!value) return undefined
  const parsedValue = Number(value)
  return Number.isSafeInteger(parsedValue) && parsedValue > 0
    ? parsedValue
    : undefined
}

function readPage(value: string | null) {
  return readPositiveInteger(value) ?? 1
}

function readStatus(value: string | null) {
  return bookingStatuses.find((status) => status === value)
}

function readDate(value: string | null) {
  if (!value || !/^\d{4}-\d{2}-\d{2}$/.test(value)) return undefined
  const date = new Date(`${value}T00:00:00`)
  return Number.isNaN(date.getTime()) ? undefined : value
}

export function OwnerBookingListPage() {
  const [searchParams, setSearchParams] = useSearchParams()
  const selectedStadiumId = readPositiveInteger(searchParams.get('stadiumId'))
  const selectedFieldId = readPositiveInteger(searchParams.get('fieldId'))
  const selectedDate = readDate(searchParams.get('date'))
  const selectedStatus = readStatus(searchParams.get('status'))
  const requestedPage = readPage(searchParams.get('page'))
  const filters = useMemo(() => ({
    stadiumId: selectedStadiumId,
    fieldId: selectedFieldId,
    date: selectedDate,
    status: selectedStatus,
    page: requestedPage - 1,
    size: PAGE_SIZE,
  }), [
    requestedPage,
    selectedDate,
    selectedFieldId,
    selectedStadiumId,
    selectedStatus,
  ])
  const bookingsQuery = useOwnerBookings(filters)
  const catalogQuery = useOwnerBookingCatalog()
  const catalog = catalogQuery.data
  const stadiumNames = useMemo(
    () => new Map(catalog?.stadiums.map((stadium) => [stadium.id, stadium.name])),
    [catalog?.stadiums],
  )
  const fieldsById = useMemo(
    () => new Map(catalog?.fields.map((field) => [field.id, field])),
    [catalog?.fields],
  )
  const visibleFields = useMemo(
    () => catalog?.fields.filter(
      (field) => !selectedStadiumId || field.stadiumId === selectedStadiumId,
    ) ?? [],
    [catalog?.fields, selectedStadiumId],
  )

  useEffect(() => {
    const totalPages = bookingsQuery.data?.totalPages
    if (!totalPages || requestedPage <= totalPages) return

    const nextParams = new URLSearchParams(searchParams)
    if (totalPages === 1) nextParams.delete('page')
    else nextParams.set('page', String(totalPages))
    setSearchParams(nextParams, { replace: true })
  }, [
    bookingsQuery.data?.totalPages,
    requestedPage,
    searchParams,
    setSearchParams,
  ])

  const updateFilter = (
    key: 'stadiumId' | 'fieldId' | 'date' | 'status',
    value: string,
  ) => {
    const nextParams = new URLSearchParams(searchParams)
    if (value) nextParams.set(key, value)
    else nextParams.delete(key)

    if (key === 'stadiumId') {
      nextParams.delete('fieldId')
    }
    nextParams.delete('page')
    setSearchParams(nextParams)
  }

  const changePage = (page: number) => {
    const nextParams = new URLSearchParams(searchParams)
    if (page === 1) nextParams.delete('page')
    else nextParams.set('page', String(page))
    setSearchParams(nextParams)
    window.scrollTo({ top: 0, behavior: 'smooth' })
  }

  const clearFilters = () => setSearchParams({})
  const hasFilters = Boolean(
    selectedStadiumId
    || selectedFieldId
    || selectedDate
    || selectedStatus,
  )

  return (
    <PageContainer className="owner-booking-page">
      <header className="owner-entity-page-header">
        <div>
          <p className="page-eyebrow">Quản lý lịch đặt</p>
          <h1>Booking của sân</h1>
          <p>Theo dõi và xử lý các booking thuộc địa điểm của bạn.</p>
        </div>
        {bookingsQuery.isFetching && !bookingsQuery.isPending && (
          <span className="owner-booking-refreshing" role="status">
            Đang cập nhật...
          </span>
        )}
      </header>

      <OwnerOfflineBookingForm
        catalog={catalog}
        catalogLoading={catalogQuery.isPending}
      />

      <section className="owner-booking-filters" aria-label="Bộ lọc booking">
        <label>
          <span>Địa điểm</span>
          <select
            aria-label="Địa điểm"
            value={selectedStadiumId ?? ''}
            disabled={catalogQuery.isPending}
            onChange={(event) => updateFilter('stadiumId', event.target.value)}
          >
            <option value="">Tất cả địa điểm</option>
            {catalog?.stadiums.map((stadium) => (
              <option key={stadium.id} value={stadium.id}>
                {stadium.name}
              </option>
            ))}
          </select>
        </label>
        <label>
          <span>Sân thi đấu</span>
          <select
            aria-label="Sân thi đấu"
            value={selectedFieldId ?? ''}
            disabled={catalogQuery.isPending}
            onChange={(event) => updateFilter('fieldId', event.target.value)}
          >
            <option value="">Tất cả sân</option>
            {visibleFields.map((field) => (
              <option key={field.id} value={field.id}>
                {field.name}
                {!selectedStadiumId
                  ? ` — ${stadiumNames.get(field.stadiumId) ?? `Địa điểm #${field.stadiumId}`}`
                  : ''}
              </option>
            ))}
          </select>
        </label>
        <label>
          <span>Ngày sử dụng</span>
          <input
            aria-label="Ngày sử dụng"
            type="date"
            value={selectedDate ?? ''}
            onChange={(event) => updateFilter('date', event.target.value)}
          />
        </label>
        <label>
          <span>Trạng thái</span>
          <select
            aria-label="Trạng thái"
            value={selectedStatus ?? ''}
            onChange={(event) => updateFilter('status', event.target.value)}
          >
            <option value="">Tất cả trạng thái</option>
            {bookingStatuses.map((status) => (
              <option key={status} value={status}>
                {bookingStatusLabels[status]}
              </option>
            ))}
          </select>
        </label>
        <button
          className="button button--secondary"
          type="button"
          disabled={!hasFilters}
          onClick={clearFilters}
        >
          Xóa bộ lọc
        </button>
      </section>

      {catalogQuery.isError && (
        <p className="owner-booking-catalog-warning" role="status">
          Không tải được tên địa điểm và sân. Bạn vẫn có thể xem booking theo mã sân.
        </p>
      )}

      {bookingsQuery.isPending && (
        <LoadingSpinner label="Đang tải danh sách booking..." size="large" />
      )}

      {bookingsQuery.isError && (
        <ErrorMessage
          title="Chưa thể tải danh sách booking"
          message={bookingsQuery.error instanceof Error
            ? bookingsQuery.error.message
            : 'Không thể tải booking của các sân thuộc tài khoản này.'}
          onRetry={() => void bookingsQuery.refetch()}
        />
      )}

      {bookingsQuery.data && (
        <section
          className="owner-booking-results owner-entity-panel"
          aria-labelledby="owner-booking-list-title"
        >
          <div className="owner-section-heading">
            <div>
              <h2 id="owner-booking-list-title">Danh sách booking</h2>
              <p>
                {bookingsQuery.data.totalElements.toLocaleString('vi-VN')} kết quả
              </p>
            </div>
          </div>

          {bookingsQuery.data.content.length === 0 ? (
            <EmptyState
              title={hasFilters ? 'Không có booking phù hợp' : 'Chưa có booking'}
              description={hasFilters
                ? 'Thử thay đổi hoặc xóa bộ lọc để xem các booking khác.'
                : 'Booking mới thuộc sân của bạn sẽ xuất hiện tại đây.'}
              action={hasFilters
                ? (
                  <button
                    className="button button--secondary"
                    type="button"
                    onClick={clearFilters}
                  >
                    Xóa bộ lọc
                  </button>
                )
                : undefined}
            />
          ) : (
            <>
              <div className="owner-booking-table-wrap">
                <table className="owner-booking-table">
                  <thead>
                    <tr>
                      <th>Mã booking</th>
                      <th>Khách hàng</th>
                      <th>Địa điểm / sân</th>
                      <th>Lịch đặt</th>
                      <th>Tổng tiền</th>
                      <th>Trạng thái</th>
                      <th aria-label="Thao tác" />
                    </tr>
                  </thead>
                  <tbody>
                    {bookingsQuery.data.content.map((booking) => {
                      const field = fieldsById.get(booking.fieldId)
                      return (
                        <tr key={booking.id}>
                          <td data-label="Mã booking">
                            <strong>{booking.bookingCode}</strong>
                            <span>Tạo {formatBookingDate(booking.createdAt.slice(0, 10))}</span>
                          </td>
                          <td data-label="Khách hàng">
                            {booking.contactName}
                            <span>{booking.contactPhone}</span>
                          </td>
                          <td data-label="Địa điểm / sân">
                            {field
                              ? stadiumNames.get(field.stadiumId) ?? `Địa điểm #${field.stadiumId}`
                              : 'Chưa xác định địa điểm'}
                            <span>{field?.name ?? `Sân #${booking.fieldId}`}</span>
                          </td>
                          <td data-label="Lịch đặt">
                            {formatBookingDate(booking.bookingDate)}
                            <span>
                              {formatBookingTime(booking.startTime)}
                              {' – '}
                              {formatBookingTime(booking.endTime)}
                            </span>
                          </td>
                          <td data-label="Tổng tiền">{formatBookingPrice(booking.totalPrice)}</td>
                          <td data-label="Trạng thái"><BookingStatusBadge status={booking.status} /></td>
                          <td data-label="Thao tác">
                            <Link
                              className="button button--secondary"
                              to={`/owner/bookings/${booking.id}`}
                            >
                              Chi tiết
                            </Link>
                          </td>
                        </tr>
                      )
                    })}
                  </tbody>
                </table>
              </div>
              <div className="owner-booking-pagination">
                <Pagination
                  currentPage={requestedPage}
                  totalPages={bookingsQuery.data.totalPages}
                  siblingCount={2}
                  onPageChange={changePage}
                />
              </div>
            </>
          )}
        </section>
      )}
    </PageContainer>
  )
}
