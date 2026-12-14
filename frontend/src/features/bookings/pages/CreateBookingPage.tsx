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
import { resolveApiAssetUrl } from '../../../api/assetUrl'
import { PageContainer } from '../../../components/layout'
import { EmptyState, ErrorMessage, FormField, LoadingSpinner } from '../../../components/ui'
import { useAuth } from '../../auth'
import { useStadium } from '../../stadiums/hooks/useStadiums'
import { bookingContactSchema, type BookingContactValues } from '../bookingSchemas'
import {
  AvailableFieldGrid,
  BookingSummary,
  DatePicker,
  StadiumShiftGrid,
  stadiumShiftKey,
} from '../components'
import {
  availabilityQueryKeys,
  useCreateBooking,
  useStadiumAvailability,
} from '../hooks/useBooking'
import type { AvailabilitySlot, AvailableFieldSlot, StadiumAvailabilitySlot } from '../types/booking'
import type { CreateBookingRequest } from '../types/booking'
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
  if (error.code === 'CANCELLATION_POLICY_REQUIRED') return 'Chủ sân chưa cấu hình chính sách hủy. Vui lòng liên hệ chủ sân trước khi đặt.'
  if (error.code === 'CANCELLATION_POLICY_INVALID') return 'Chính sách hủy của sân không hợp lệ. Vui lòng liên hệ chủ sân.'
  if (error.code === 'SLOT_ALREADY_BOOKED') {
    return 'Sân này vừa được người khác đặt. Danh sách sân trống đã được tải lại, vui lòng chọn sân khác.'
  }
  if (error.code === 'SLOT_PRICE_CHANGED') {
    return 'Giá ca vừa thay đổi. Danh sách sân trống đã được tải lại để bạn kiểm tra giá mới.'
  }
  if (error.code === 'FIELD_NOT_AVAILABLE' || error.code === 'SLOT_NOT_AVAILABLE') {
    return 'Sân đã chọn hiện không còn nhận đặt lịch. Danh sách sân trống đã được tải lại.'
  }
  return 'Không thể tạo booking do dữ liệu vừa thay đổi. Danh sách sân trống đã được tải lại, vui lòng chọn lại.'
}

interface SelectedFieldIdentity {
  fieldId: number
  slotTemplateId: number
}

interface PendingCreateCommand {
  intent: string
  idempotencyKey: string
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
  const [selectedShiftKey, setSelectedShiftKey] = useState<string | null>(null)
  const [selectedFieldIdentity, setSelectedFieldIdentity] = useState<SelectedFieldIdentity | null>(null)
  const [submissionError, setSubmissionError] = useState<string | null>(null)
  const submitLockRef = useRef(false)
  const pendingCreateCommandRef = useRef<PendingCreateCommand | null>(null)
  const stadiumQuery = useStadium(requestedStadiumId ?? 0)
  const availabilityQuery = useStadiumAvailability(requestedStadiumId ?? undefined, bookingDate)
  const createBookingMutation = useCreateBooking()

  const selectedShift = availabilityQuery.data?.find(
    (slot) => stadiumShiftKey(slot) === selectedShiftKey,
  ) ?? null
  const selectedField = selectedShift?.availableFields.find(
    (field) => field.fieldId === selectedFieldIdentity?.fieldId
      && field.slotTemplateId === selectedFieldIdentity.slotTemplateId,
  ) ?? null
  const selectedSlot = useMemo<AvailabilitySlot | null>(() => {
    if (!selectedShift || !selectedField) return null
    return {
      slotTemplateId: selectedField.slotTemplateId,
      bookingDate: selectedShift.bookingDate,
      startTime: selectedShift.startTime,
      endTime: selectedShift.endTime,
      durationMinutes: selectedShift.durationMinutes,
      priceAmount: selectedField.priceAmount,
      status: 'AVAILABLE',
    }
  }, [selectedField, selectedShift])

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
        if (value === null) next.delete(key)
        else next.set(key, value)
      }
      return next
    }, { replace: true })
  }, [setSearchParams])

  useEffect(() => {
    if (!user) return
    if (!getValues('contactName')) setValue('contactName', user.fullName)
    if (!getValues('contactPhone') && user.phone) setValue('contactPhone', user.phone)
  }, [getValues, setValue, user])

  useEffect(() => {
    if (requestedDate !== bookingDate) updateSearch({ date: bookingDate })
  }, [bookingDate, requestedDate, updateSearch])

  useEffect(() => {
    if (!availabilityQuery.data || !requestedFieldId || !requestedSlotId) return
    const restoredShift = availabilityQuery.data.find((shift) => (
      shift.availableFields.some((field) => (
        field.fieldId === requestedFieldId && field.slotTemplateId === requestedSlotId
      ))
    ))
    if (!restoredShift) return

    setSelectedShiftKey(stadiumShiftKey(restoredShift))
    setSelectedFieldIdentity({ fieldId: requestedFieldId, slotTemplateId: requestedSlotId })
  }, [availabilityQuery.data, requestedFieldId, requestedSlotId])

  if (!requestedStadiumId) {
    return (
      <PageContainer className="booking-page">
        <ErrorMessage
          title="Thiếu thông tin cụm sân"
          message="Vui lòng mở trang chi tiết cụm sân rồi chọn đặt sân."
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
  const isBusy = isSubmitting || createBookingMutation.isPending

  const handleDateChange = (date: string) => {
    if (date < today) return
    setBookingDate(date)
    setSelectedShiftKey(null)
    setSelectedFieldIdentity(null)
    setSubmissionError(null)
    updateSearch({ date, fieldId: null, slotId: null })
  }

  const handleShiftSelect = (shift: StadiumAvailabilitySlot) => {
    setSelectedShiftKey(stadiumShiftKey(shift))
    setSelectedFieldIdentity(null)
    setSubmissionError(null)
    updateSearch({ fieldId: null, slotId: null })
  }

  const handleFieldSelect = (field: AvailableFieldSlot) => {
    setSelectedFieldIdentity({ fieldId: field.fieldId, slotTemplateId: field.slotTemplateId })
    setSubmissionError(null)
    updateSearch({ fieldId: String(field.fieldId), slotId: String(field.slotTemplateId) })
  }

  const clearSelectedField = () => {
    setSelectedFieldIdentity(null)
    updateSearch({ fieldId: null, slotId: null })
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
    if (submitLockRef.current || !selectedField || !selectedSlot) return
    if (!isAuthenticated) return redirectToLogin()

    submitLockRef.current = true
    setSubmissionError(null)
    createBookingMutation.reset()

    const request: CreateBookingRequest = {
      fieldId: selectedField.fieldId,
      bookingDate,
      slotTemplateId: selectedField.slotTemplateId,
      contactName: values.contactName,
      contactPhone: values.contactPhone,
      notes: values.notes || undefined,
    }
    const intent = JSON.stringify(request)
    if (pendingCreateCommandRef.current?.intent !== intent) {
      pendingCreateCommandRef.current = {
        intent,
        idempotencyKey: crypto.randomUUID(),
      }
    }

    try {
      const booking = await createBookingMutation.mutateAsync({
        request,
        idempotencyKey: pendingCreateCommandRef.current.idempotencyKey,
      })

      pendingCreateCommandRef.current = null

      await queryClient.invalidateQueries({
        queryKey: availabilityQueryKeys.stadium(stadium.id, bookingDate),
      })

      const successState: BookingSuccessLocationState = {
        booking,
        stadiumName: stadium.name,
        fieldName: selectedField.fieldName,
      }
      navigate('/booking/success', { replace: true, state: successState })
    } catch (error) {
      if (error instanceof ApiError && error.status !== undefined) {
        pendingCreateCommandRef.current = null
      }
      if (error instanceof ApiError && error.status === 409) {
        clearSelectedField()
        await queryClient.invalidateQueries({
          queryKey: availabilityQueryKeys.stadium(stadium.id, bookingDate),
        })
        setSubmissionError(getConflictMessage(error))
      } else {
        setSubmissionError(
          error instanceof Error ? error.message : 'Không thể tạo booking. Vui lòng thử lại.',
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
        <h1>Chọn ca trước, chọn sân sau</h1>
        <p>Chọn ca phù hợp để xem đúng các sân đang còn trống trong ca đó.</p>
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
            <section className="booking-card" aria-labelledby="booking-date-title">
              <div className="booking-card__heading">
                <span>1</span>
                <div>
                  <h2 id="booking-date-title">Chọn ngày</h2>
                  <p>Ngày quá khứ không thể được chọn.</p>
                </div>
              </div>
              <div className="booking-controls booking-controls--single">
                <DatePicker value={bookingDate} min={today} disabled={isBusy} onChange={handleDateChange} />
              </div>
            </section>

            <section className="booking-card" aria-labelledby="availability-title">
              <div className="booking-card__heading">
                <span>2</span>
                <div>
                  <h2 id="availability-title">Chọn ca</h2>
                  <p>Mỗi ca cho biết số sân con còn trống và khoảng giá hiện tại.</p>
                </div>
              </div>

              {availabilityQuery.isPending && <LoadingSpinner label="Đang tải các ca..." />}
              {availabilityQuery.isError && (
                <ErrorMessage
                  title="Không thể tải các ca"
                  message={availabilityQuery.error instanceof Error
                    ? availabilityQuery.error.message
                    : 'Vui lòng thử lại.'}
                  onRetry={() => void availabilityQuery.refetch()}
                />
              )}
              {availabilityQuery.isSuccess && availabilityQuery.data.length === 0 && (
                <EmptyState
                  title="Không có ca trong ngày"
                  description="Các sân có thể đang đóng cửa hoặc chưa có lịch ca đã publish."
                />
              )}
              {availabilityQuery.isSuccess && availabilityQuery.data.length > 0 && (
                <>
                  {availabilityQuery.isFetching && (
                    <p className="booking-refreshing" role="status">Đang cập nhật các ca...</p>
                  )}
                  <StadiumShiftGrid
                    slots={availabilityQuery.data}
                    selectedSlot={selectedShift}
                    disabled={isBusy || availabilityQuery.isFetching}
                    onSelect={handleShiftSelect}
                  />
                </>
              )}
            </section>

            <section className="booking-card" aria-labelledby="booking-field-title">
              <div className="booking-card__heading">
                <span>3</span>
                <div>
                  <h2 id="booking-field-title">Chọn sân còn trống</h2>
                  <p>Danh sách sân chỉ xuất hiện sau khi bạn chọn ca.</p>
                </div>
              </div>

              {!selectedShift ? (
                <div className="booking-step-placeholder">
                  Chọn một ca ở bước 2 để xem các sân còn trống.
                </div>
              ) : (
                <div className="booking-field-selection">
                  {stadium.diagramImageUrl ? (
                    <figure className="booking-stadium-diagram">
                      <img
                        src={resolveApiAssetUrl(stadium.diagramImageUrl)}
                        alt={`Sơ đồ sân ${stadium.name}`}
                      />
                      <figcaption>Sơ đồ sân do chủ sân cung cấp</figcaption>
                    </figure>
                  ) : (
                    <p className="booking-stadium-diagram__empty">
                      Chủ sân chưa cập nhật sơ đồ sân đấu.
                    </p>
                  )}
                  <AvailableFieldGrid
                    fields={selectedShift.availableFields}
                    selectedField={selectedField}
                    disabled={isBusy || availabilityQuery.isFetching}
                    onSelect={handleFieldSelect}
                  />
                </div>
              )}
            </section>

            <section className="booking-card" aria-labelledby="booking-contact-title">
              <div className="booking-card__heading">
                <span>4</span>
                <div>
                  <h2 id="booking-contact-title">Thông tin liên hệ</h2>
                  <p>Chủ sân sẽ dùng thông tin này để liên hệ về booking.</p>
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
                fieldName={selectedField.fieldName}
                bookingDate={bookingDate}
                slot={selectedSlot}
              />
            ) : (
              <section className="booking-summary booking-summary--empty">
                <h2>Thông tin đặt sân</h2>
                <p>Chọn ca và một sân còn trống để xem thông tin xác nhận.</p>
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
