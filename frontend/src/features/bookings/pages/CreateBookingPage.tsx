import { zodResolver } from '@hookform/resolvers/zod'
import { useQueryClient } from '@tanstack/react-query'
import {
  useCallback,
  useEffect,
  useMemo,
  useRef,
  useState,
  type FormEvent,
} from 'react'
import { useForm } from 'react-hook-form'
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router-dom'

import { ApiError } from '../../../api/apiError'
import { PageContainer } from '../../../components/layout'
import { EmptyState, ErrorMessage, FormField, LoadingSpinner } from '../../../components/ui'
import { useAuth } from '../../auth'
import { useStadium } from '../../stadiums/hooks/useStadiums'
import { bookingContactSchema, type BookingContactValues } from '../bookingSchemas'
import {
  AvailabilityGrid,
  BookingSummary,
  DatePicker,
  FieldSelector,
} from '../components'
import {
  availabilityQueryKeys,
  useCreateBooking,
  useFieldAvailability,
} from '../hooks/useBooking'
import type { AvailabilitySlot } from '../types/booking'
import type { BookingSuccessLocationState } from './BookingSuccessPage'

function parsePositiveId(value: string | null) {
  const id = Number(value)
  return Number.isSafeInteger(id) && id > 0 ? id : null
}

function getLocalDateValue(date = new Date()) {
  const localDate = new Date(date.getTime() - date.getTimezoneOffset() * 60_000)
  return localDate.toISOString().slice(0, 10)
}

function isDateValue(value: string | null): value is string {
  return Boolean(value && /^\d{4}-\d{2}-\d{2}$/.test(value))
}

function getConflictMessage(error: ApiError) {
  if (error.code === 'SLOT_ALREADY_BOOKED') {
    return 'Ca này vừa được người khác đặt. Lịch ca đã được tải lại, vui lòng chọn ca khác.'
  }

  if (error.code === 'SLOT_PRICE_CHANGED') {
    return 'Giá ca vừa thay đổi. Lịch ca đã được tải lại để bạn kiểm tra giá mới.'
  }

  if (error.code === 'FIELD_NOT_AVAILABLE' || error.code === 'SLOT_NOT_AVAILABLE') {
    return 'Sân hiện không còn nhận đặt lịch. Lịch trống đã được tải lại.'
  }

  return 'Không thể tạo booking do dữ liệu vừa thay đổi. Lịch trống đã được tải lại, vui lòng chọn lại.'
}

export function CreateBookingPage() {
  const queryClient = useQueryClient()
  const { isAuthenticated, isLoading: isAuthLoading, user } = useAuth()
  const location = useLocation()
  const navigate = useNavigate()
  const [searchParams, setSearchParams] = useSearchParams()
  const today = useMemo(() => getLocalDateValue(), [])
  const requestedStadiumId = parsePositiveId(searchParams.get('stadiumId'))
  const requestedFieldId = parsePositiveId(searchParams.get('fieldId'))
  const requestedDate = searchParams.get('date')
  const requestedSlotId = parsePositiveId(searchParams.get('slotId'))
  const initialDate = isDateValue(requestedDate) && requestedDate >= today ? requestedDate : today
  const [bookingDate, setBookingDate] = useState(initialDate)
  const [selectedFieldId, setSelectedFieldId] = useState<number | null>(requestedFieldId)
  const [selectedSlot, setSelectedSlot] = useState<AvailabilitySlot | null>(null)
  const [submissionError, setSubmissionError] = useState<string | null>(null)
  const submitLockRef = useRef(false)
  const stadiumQuery = useStadium(requestedStadiumId ?? 0)
  const availabilityFieldId = selectedFieldId
    && stadiumQuery.data?.fields.some((field) => field.id === selectedFieldId)
    ? selectedFieldId
    : undefined
  const availabilityQuery = useFieldAvailability(availabilityFieldId, bookingDate)
  const createBookingMutation = useCreateBooking()

  const {
    formState: { errors, isSubmitting },
    getValues,
    handleSubmit,
    register,
    setValue,
  } = useForm<BookingContactValues>({
    resolver: zodResolver(bookingContactSchema),
    defaultValues: {
      contactName: user?.fullName ?? '',
      contactPhone: user?.phone ?? '',
      notes: '',
    },
  })

  const updateSearch = useCallback((updates: Record<string, string | null>) => {
    setSearchParams((current) => {
      const next = new URLSearchParams(current)

      for (const [key, value] of Object.entries(updates)) {
        if (value === null) {
          next.delete(key)
        } else {
          next.set(key, value)
        }
      }

      return next
    }, { replace: true })
  }, [setSearchParams])

  useEffect(() => {
    if (!user) return

    if (!getValues('contactName')) {
      setValue('contactName', user.fullName)
    }
    if (!getValues('contactPhone') && user.phone) {
      setValue('contactPhone', user.phone)
    }
  }, [getValues, setValue, user])

  useEffect(() => {
    if (requestedDate !== bookingDate) {
      updateSearch({ date: bookingDate })
    }
  }, [bookingDate, requestedDate, updateSearch])

  useEffect(() => {
    const fields = stadiumQuery.data?.fields
    if (!fields || fields.length === 0) return
    if (selectedFieldId && fields.some((field) => field.id === selectedFieldId)) return

    const fallbackFieldId = fields[0].id
    setSelectedFieldId(fallbackFieldId)
    setSelectedSlot(null)
    updateSearch({
      fieldId: String(fallbackFieldId),
      slotId: null,
    })
  }, [selectedFieldId, stadiumQuery.data?.fields, updateSearch])

  useEffect(() => {
    const slots = availabilityQuery.data
    if (!slots) return

    const requestedSlot = slots.find(
      (slot) => slot.slotTemplateId === requestedSlotId,
    )
    setSelectedSlot(
      requestedSlot?.status === 'AVAILABLE' ? requestedSlot : null,
    )
  }, [availabilityQuery.data, requestedSlotId])

  if (!requestedStadiumId) {
    return (
      <PageContainer className="booking-page">
        <ErrorMessage
          title="Thiếu thông tin cụm sân"
          message="Vui lòng mở trang chi tiết cụm sân và chọn một sân trước khi đặt lịch."
        />
        <Link className="booking-page__back" to="/fields">← Xem danh sách sân</Link>
      </PageContainer>
    )
  }

  if (stadiumQuery.isPending) {
    return (
      <PageContainer className="booking-page">
        <LoadingSpinner label="Đang tải thông tin sân..." size="large" />
      </PageContainer>
    )
  }

  if (stadiumQuery.isError) {
    const message = stadiumQuery.error instanceof Error
      ? stadiumQuery.error.message
      : 'Không thể tải thông tin sân.'

    return (
      <PageContainer className="booking-page">
        <ErrorMessage message={message} onRetry={() => void stadiumQuery.refetch()} />
      </PageContainer>
    )
  }

  const stadium = stadiumQuery.data
  const selectedField = stadium.fields.find((field) => field.id === selectedFieldId)
  const isBusy = isSubmitting || createBookingMutation.isPending

  const handleFieldChange = (fieldId: number) => {
    setSelectedFieldId(fieldId)
    setSelectedSlot(null)
    setSubmissionError(null)
    updateSearch({
      fieldId: String(fieldId),
      slotId: null,
    })
  }

  const handleDateChange = (date: string) => {
    if (date < today) return

    setBookingDate(date)
    setSelectedSlot(null)
    setSubmissionError(null)
    updateSearch({
      date,
      slotId: null,
    })
  }

  const handleSlotSelect = (slot: AvailabilitySlot) => {
    setSelectedSlot(slot)
    setSubmissionError(null)
    updateSearch({ slotId: String(slot.slotTemplateId) })
  }

  const clearSelectedSlot = () => {
    setSelectedSlot(null)
    updateSearch({ slotId: null })
  }

  const redirectToLogin = () => {
    navigate('/login', {
      state: {
        from: {
          pathname: location.pathname,
          search: location.search,
          hash: location.hash,
        },
      },
    })
  }

  const submitBooking = handleSubmit(async (values) => {
    if (submitLockRef.current
        || !selectedField
        || !selectedSlot
        || selectedSlot.status !== 'AVAILABLE') return
    if (!isAuthenticated) return redirectToLogin()

    submitLockRef.current = true
    setSubmissionError(null)
    createBookingMutation.reset()

    try {
      const booking = await createBookingMutation.mutateAsync({
        fieldId: selectedField.id,
        bookingDate,
        slotTemplateId: selectedSlot.slotTemplateId,
        contactName: values.contactName,
        contactPhone: values.contactPhone,
        notes: values.notes || undefined,
      })

      await queryClient.invalidateQueries({
        queryKey: availabilityQueryKeys.detail(selectedField.id, bookingDate),
      })

      const successState: BookingSuccessLocationState = {
        booking,
        stadiumName: stadium.name,
        fieldName: selectedField.name,
      }
      navigate('/booking/success', { replace: true, state: successState })
    } catch (error) {
      if (error instanceof ApiError && error.status === 409) {
        clearSelectedSlot()
        await queryClient.invalidateQueries({
          queryKey: availabilityQueryKeys.detail(selectedField.id, bookingDate),
        })
        setSubmissionError(getConflictMessage(error))
      } else {
        setSubmissionError(
          error instanceof Error
            ? error.message
            : 'Không thể tạo booking. Vui lòng thử lại.',
        )
      }
    } finally {
      submitLockRef.current = false
    }
  })

  const onSubmit = (event: FormEvent<HTMLFormElement>) => {
    if (!isAuthenticated) {
      event.preventDefault()
      redirectToLogin()
      return
    }

    void submitBooking(event)
  }

  return (
    <PageContainer className="booking-page">
      <nav className="breadcrumbs" aria-label="Đường dẫn">
        <Link to="/fields">Danh sách sân</Link>
        <span aria-hidden="true">/</span>
        <Link to={`/fields/${stadium.id}`}>{stadium.name}</Link>
        <span aria-hidden="true">/</span>
        <span>Đặt sân</span>
      </nav>

      <header className="booking-page__header">
        <p className="page-eyebrow">Đặt sân trực tuyến</p>
        <h1>Chọn lịch còn trống</h1>
        <p>Lịch và giá bên dưới được tải trực tiếp từ máy chủ.</p>
      </header>

      {stadium.fields.length === 0 ? (
        <EmptyState
          title="Chưa có sân khả dụng"
          description="Cụm sân này hiện chưa có sân con để đặt lịch."
          action={<Link className="button button--secondary" to={`/fields/${stadium.id}`}>Quay lại chi tiết sân</Link>}
        />
      ) : (
        <form className="booking-layout" noValidate onSubmit={onSubmit}>
          <div className="booking-main">
            <section className="booking-card" aria-labelledby="booking-selection-title">
              <div className="booking-card__heading">
                <span>1</span>
                <div>
                  <h2 id="booking-selection-title">Chọn sân và ngày</h2>
                  <p>Ngày quá khứ không thể được chọn.</p>
                </div>
              </div>
              <div className="booking-controls">
                <FieldSelector
                  fields={stadium.fields}
                  selectedFieldId={selectedFieldId}
                  disabled={isBusy}
                  onChange={handleFieldChange}
                />
                <DatePicker
                  value={bookingDate}
                  min={today}
                  disabled={isBusy}
                  onChange={handleDateChange}
                />
              </div>
            </section>

            <section className="booking-card" aria-labelledby="availability-title">
              <div className="booking-card__heading">
                <span>2</span>
                <div>
                  <h2 id="availability-title">Chọn ca</h2>
                  <p>Trạng thái và giá từng ca được tải trực tiếp từ máy chủ.</p>
                </div>
              </div>

              {availabilityQuery.isPending && (
                <LoadingSpinner label="Đang tải lịch trống..." />
              )}

              {availabilityQuery.isError && (
                <ErrorMessage
                  title="Không thể tải lịch trống"
                  message={availabilityQuery.error instanceof Error
                    ? availabilityQuery.error.message
                    : 'Vui lòng thử lại.'}
                  onRetry={() => void availabilityQuery.refetch()}
                />
              )}

              {availabilityQuery.isSuccess && availabilityQuery.data.length === 0 && (
                <EmptyState
                  title="Không có ca trong ngày"
                  description="Sân có thể đang đóng cửa hoặc chưa có lịch ca đã publish và đang hiệu lực."
                />
              )}

              {availabilityQuery.isSuccess && availabilityQuery.data.length > 0 && (
                <>
                  {availabilityQuery.isFetching && (
                    <p className="booking-refreshing" role="status">Đang cập nhật lịch trống...</p>
                  )}
                  <AvailabilityGrid
                    slots={availabilityQuery.data}
                    selectedSlot={selectedSlot}
                    disabled={isBusy || availabilityQuery.isFetching}
                    onSelect={handleSlotSelect}
                  />
                </>
              )}
            </section>

            <section className="booking-card" aria-labelledby="booking-contact-title">
              <div className="booking-card__heading">
                <span>3</span>
                <div>
                  <h2 id="booking-contact-title">Thông tin liên hệ</h2>
                  <p>Thông tin này được gửi đúng theo DTO tạo booking.</p>
                </div>
              </div>
              <div className="booking-contact-form">
                <FormField
                  label="Họ và tên liên hệ"
                  autoComplete="name"
                  required
                  error={errors.contactName?.message}
                  {...register('contactName')}
                />
                <FormField
                  label="Số điện thoại"
                  type="tel"
                  autoComplete="tel"
                  required
                  description="Dùng định dạng quốc tế, ví dụ +84901234567."
                  error={errors.contactPhone?.message}
                  {...register('contactPhone')}
                />
                <label className="booking-notes">
                  <span>Ghi chú</span>
                  <textarea
                    rows={4}
                    aria-invalid={Boolean(errors.notes)}
                    aria-describedby={errors.notes ? 'booking-notes-error' : undefined}
                    {...register('notes')}
                  />
                  {errors.notes && (
                    <small id="booking-notes-error" role="alert">{errors.notes.message}</small>
                  )}
                </label>
              </div>
            </section>
          </div>

          <aside className="booking-sidebar">
            {selectedField && selectedSlot ? (
              <BookingSummary
                stadiumName={stadium.name}
                fieldName={selectedField.name}
                bookingDate={bookingDate}
                slot={selectedSlot}
              />
            ) : (
              <section className="booking-summary booking-summary--empty">
                <h2>Thông tin đặt sân</h2>
                <p>Chọn một khung giờ còn trống để xem thông tin xác nhận.</p>
              </section>
            )}

            {submissionError && (
              <ErrorMessage title="Chưa thể tạo booking" message={submissionError} />
            )}

            <button
              className="button booking-submit"
              type="submit"
              disabled={
                isBusy
                || isAuthLoading
                || !selectedField
                || !selectedSlot
                || selectedSlot.status !== 'AVAILABLE'
                || availabilityQuery.isFetching
              }
            >
              {isBusy
                ? 'Đang tạo booking...'
                : isAuthenticated
                  ? 'Xác nhận đặt sân'
                  : 'Đăng nhập để đặt sân'}
            </button>
          </aside>
        </form>
      )}
    </PageContainer>
  )
}
