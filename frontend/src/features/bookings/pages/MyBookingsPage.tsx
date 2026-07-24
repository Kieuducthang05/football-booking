import { useEffect, useMemo } from 'react'
import { Link, useSearchParams } from 'react-router-dom'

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
} from '../components'
import { useMyBookings } from '../hooks/useBooking'
import type { BookingStatus } from '../types/booking'

const PAGE_SIZE = 8
const bookingStatuses = Object.keys(bookingStatusLabels) as BookingStatus[]

function readStatus(value: string | null): BookingStatus | 'ALL' {
  return bookingStatuses.find((status) => status === value) ?? 'ALL'
}

function readPage(value: string | null) {
  const page = Number(value)
  return Number.isSafeInteger(page) && page > 0 ? page : 1
}

export function MyBookingsPage() {
  const [searchParams, setSearchParams] = useSearchParams()
  const bookingsQuery = useMyBookings()
  const selectedStatus = readStatus(searchParams.get('status'))
  const requestedPage = readPage(searchParams.get('page'))
  const filteredBookings = useMemo(() => {
    const bookings = bookingsQuery.data ?? []
    return selectedStatus === 'ALL'
      ? bookings
      : bookings.filter((booking) => booking.status === selectedStatus)
  }, [bookingsQuery.data, selectedStatus])
  const totalPages = Math.max(1, Math.ceil(filteredBookings.length / PAGE_SIZE))
  const currentPage = Math.min(requestedPage, totalPages)
  const pageBookings = filteredBookings.slice(
    (currentPage - 1) * PAGE_SIZE,
    currentPage * PAGE_SIZE,
  )

  useEffect(() => {
    if (!bookingsQuery.data || requestedPage <= totalPages) return

    const nextParams = new URLSearchParams(searchParams)
    if (totalPages === 1) nextParams.delete('page')
    else nextParams.set('page', String(totalPages))
    setSearchParams(nextParams, { replace: true })
  }, [bookingsQuery.data, requestedPage, searchParams, setSearchParams, totalPages])

  const changeStatus = (status: BookingStatus | 'ALL') => {
    const nextParams = new URLSearchParams(searchParams)
    if (status === 'ALL') nextParams.delete('status')
    else nextParams.set('status', status)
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

  const errorMessage = bookingsQuery.error instanceof Error
    ? bookingsQuery.error.message
    : 'Không thể tải lịch đặt sân của bạn.'

  return (
    <PageContainer className="customer-bookings-page">
      <header className="customer-page-header">
        <div>
          <p className="page-eyebrow">Lịch đặt cá nhân</p>
          <h1>Booking của tôi</h1>
          <p>Xem trạng thái và thông tin các lịch đặt sân của bạn.</p>
        </div>
        <Link className="button" to="/fields">Đặt sân mới</Link>
      </header>

      <section className="booking-list-filter" aria-labelledby="booking-filter-title">
        <label id="booking-filter-title" htmlFor="booking-status-filter">
          Trạng thái
        </label>
        <select
          id="booking-status-filter"
          value={selectedStatus}
          onChange={(event) => changeStatus(event.target.value as BookingStatus | 'ALL')}
        >
          <option value="ALL">Tất cả trạng thái</option>
          {bookingStatuses.map((status) => (
            <option key={status} value={status}>{bookingStatusLabels[status]}</option>
          ))}
        </select>
      </section>

      {bookingsQuery.isPending && (
        <LoadingSpinner label="Đang tải lịch đặt sân..." size="large" />
      )}
      {bookingsQuery.isError && (
        <ErrorMessage message={errorMessage} onRetry={() => void bookingsQuery.refetch()} />
      )}

      {bookingsQuery.data && (
        <section className="customer-booking-results" aria-labelledby="booking-list-title">
          <div className="customer-booking-results__heading">
            <div>
              <h2 id="booking-list-title">Danh sách booking</h2>
              <p>{filteredBookings.length.toLocaleString('vi-VN')} kết quả</p>
            </div>
            {bookingsQuery.isFetching && (
              <span className="customer-booking-results__refreshing">Đang cập nhật...</span>
            )}
          </div>

          {pageBookings.length === 0 ? (
            <EmptyState
              title={selectedStatus === 'ALL' ? 'Chưa có booking' : 'Không có booking phù hợp'}
              description={selectedStatus === 'ALL'
                ? 'Bạn chưa có lịch đặt sân nào. Hãy chọn sân và khung giờ phù hợp để bắt đầu.'
                : 'Thử chọn trạng thái khác để xem các booking còn lại.'}
              action={selectedStatus === 'ALL'
                ? <Link className="button" to="/fields">Tìm sân</Link>
                : (
                  <button
                    className="button button--secondary"
                    type="button"
                    onClick={() => changeStatus('ALL')}
                  >
                    Xóa bộ lọc
                  </button>
                )}
            />
          ) : (
            <>
              <div className="customer-booking-list">
                {pageBookings.map((booking) => (
                  <article className="customer-booking-card" key={booking.id}>
                    <div className="customer-booking-card__heading">
                      <div>
                        <p>Mã booking</p>
                        <h2>{booking.bookingCode}</h2>
                      </div>
                      <BookingStatusBadge status={booking.status} />
                    </div>
                    <dl className="customer-booking-card__details">
                      <div>
                        <dt>Ngày đặt</dt>
                        <dd>{formatBookingDate(booking.bookingDate)}</dd>
                      </div>
                      <div>
                        <dt>Khung giờ</dt>
                        <dd>
                          {formatBookingTime(booking.startTime)} – {formatBookingTime(booking.endTime)}
                        </dd>
                      </div>
                      <div>
                        <dt>Sân</dt>
                        <dd>#{booking.fieldId}</dd>
                      </div>
                      <div>
                        <dt>Tổng tiền</dt>
                        <dd>{formatBookingPrice(booking.totalPrice)}</dd>
                      </div>
                    </dl>
                    <Link
                      className="button button--secondary customer-booking-card__action"
                      to={`/bookings/${booking.id}`}
                    >
                      Xem chi tiết
                    </Link>
                  </article>
                ))}
              </div>
              <Pagination
                currentPage={currentPage}
                totalPages={Math.ceil(filteredBookings.length / PAGE_SIZE)}
                onPageChange={changePage}
                siblingCount={2}
              />
            </>
          )}
        </section>
      )}
    </PageContainer>
  )
}
