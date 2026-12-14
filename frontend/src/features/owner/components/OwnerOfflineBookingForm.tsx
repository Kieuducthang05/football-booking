import {
  useMemo,
  useState,
  type FormEvent,
} from 'react'

import { ApiError } from '../../../api/apiError'
import { AvailabilityGrid } from '../../bookings/components'
import { useFieldAvailability } from '../../bookings/hooks/useBooking'
import type { AvailabilitySlot } from '../../bookings/types/booking'
import { useCreateOwnerOfflineBooking } from '../hooks/useOwnerBookings'
import type { OwnerBookingCatalog } from '../types/ownerBooking'

interface OwnerOfflineBookingFormProps {
  catalog?: OwnerBookingCatalog
  catalogLoading: boolean
}

function todayInLocalTime() {
  const now = new Date()
  const offset = now.getTimezoneOffset() * 60_000
  return new Date(now.getTime() - offset).toISOString().slice(0, 10)
}

export function OwnerOfflineBookingForm({
  catalog,
  catalogLoading,
}: OwnerOfflineBookingFormProps) {
  const [open, setOpen] = useState(false)
  const [fieldId, setFieldId] = useState<number>()
  const [bookingDate, setBookingDate] = useState('')
  const [selectedSlot, setSelectedSlot] = useState<AvailabilitySlot | null>(null)
  const [customerId, setCustomerId] = useState('')
  const [contactName, setContactName] = useState('')
  const [contactPhone, setContactPhone] = useState('')
  const [notes, setNotes] = useState('')
  const availabilityQuery = useFieldAvailability(fieldId, bookingDate)
  const createMutation = useCreateOwnerOfflineBooking()
  const activeFields = useMemo(() => {
    const activeStadiumIds = new Set(
      catalog?.stadiums
        .filter((stadium) => stadium.status === 'ACTIVE')
        .map((stadium) => stadium.id),
    )
    return catalog?.fields.filter((field) => (
      field.status === 'ACTIVE' && activeStadiumIds.has(field.stadiumId)
    )) ?? []
  }, [catalog?.fields, catalog?.stadiums])
  const stadiumNames = useMemo(
    () => new Map(catalog?.stadiums.map((stadium) => [stadium.id, stadium.name])),
    [catalog?.stadiums],
  )

  const resetResult = () => {
    createMutation.reset()
    setSelectedSlot(null)
  }

  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    const parsedCustomerId = Number(customerId)
    if (!fieldId || !selectedSlot || !Number.isSafeInteger(parsedCustomerId) || parsedCustomerId <= 0) {
      return
    }

    createMutation.mutate({
      customerId: parsedCustomerId,
      fieldId,
      bookingDate,
      slotTemplateId: selectedSlot.slotTemplateId,
      contactName: contactName.trim(),
      contactPhone: contactPhone.trim(),
      notes: notes.trim() || undefined,
    }, {
      onSuccess: () => {
        setSelectedSlot(null)
        void availabilityQuery.refetch()
      },
      onError: (error) => {
        if (error instanceof ApiError && error.status === 409) {
          setSelectedSlot(null)
          void availabilityQuery.refetch()
        }
      },
    })
  }

  return (
    <section className="owner-entity-panel owner-offline-booking" aria-labelledby="owner-offline-booking-title">
      <div className="owner-section-heading">
        <div>
          <h2 id="owner-offline-booking-title">Tạo booking tiền mặt</h2>
          <p>Booking được xác nhận ngay; thanh toán bắt đầu ở trạng thái chưa thanh toán.</p>
        </div>
        <button
          className="button button--secondary"
          type="button"
          aria-expanded={open}
          onClick={() => {
            setOpen((current) => !current)
            resetResult()
          }}
        >
          {open ? 'Đóng biểu mẫu' : 'Tạo booking offline'}
        </button>
      </div>

      {open && (
        <form className="owner-offline-booking__form" onSubmit={submit}>
          <div className="owner-form-grid">
            <div className="form-field">
              <label htmlFor="offline-customer-id">Mã khách hàng *</label>
              <input
                id="offline-customer-id"
                inputMode="numeric"
                min="1"
                required
                type="number"
                value={customerId}
                onChange={(event) => setCustomerId(event.target.value)}
              />
              <small>Khách hàng phải là tài khoản CUSTOMER đang hoạt động.</small>
            </div>
            <div className="form-field">
              <label htmlFor="offline-field">Sân *</label>
              <select
                id="offline-field"
                required
                disabled={catalogLoading}
                value={fieldId ?? ''}
                onChange={(event) => {
                  setFieldId(event.target.value ? Number(event.target.value) : undefined)
                  resetResult()
                }}
              >
                <option value="">Chọn sân</option>
                {activeFields.map((field) => (
                  <option key={field.id} value={field.id}>
                    {field.name} — {stadiumNames.get(field.stadiumId) ?? `Địa điểm #${field.stadiumId}`}
                  </option>
                ))}
              </select>
            </div>
            <div className="form-field">
              <label htmlFor="offline-date">Ngày sử dụng *</label>
              <input
                id="offline-date"
                min={todayInLocalTime()}
                required
                type="date"
                value={bookingDate}
                onChange={(event) => {
                  setBookingDate(event.target.value)
                  resetResult()
                }}
              />
            </div>
            <div className="form-field">
              <label htmlFor="offline-contact-name">Tên liên hệ *</label>
              <input
                id="offline-contact-name"
                maxLength={100}
                required
                value={contactName}
                onChange={(event) => setContactName(event.target.value)}
              />
            </div>
            <div className="form-field">
              <label htmlFor="offline-contact-phone">Số điện thoại liên hệ *</label>
              <input
                id="offline-contact-phone"
                maxLength={16}
                pattern="\+[1-9][0-9]{7,14}"
                placeholder="+84901234567"
                required
                type="tel"
                value={contactPhone}
                onChange={(event) => setContactPhone(event.target.value)}
              />
            </div>
            <div className="form-field owner-form-grid__wide">
              <label htmlFor="offline-notes">Ghi chú</label>
              <textarea
                id="offline-notes"
                maxLength={1000}
                value={notes}
                onChange={(event) => setNotes(event.target.value)}
              />
            </div>
          </div>

          {availabilityQuery.isPending && fieldId && bookingDate && (
            <p role="status">Đang tải các ca...</p>
          )}
          {availabilityQuery.isError && (
            <p className="form-field__error" role="alert">
              Không thể tải lịch trống. Vui lòng thử lại.
            </p>
          )}
          {availabilityQuery.isSuccess && availabilityQuery.data.length === 0 && (
            <p role="status">Ngày này chưa có ca cố định để đặt.</p>
          )}
          {availabilityQuery.data && availabilityQuery.data.length > 0 && (
            <div className="owner-offline-booking__slots">
              <h3>Chọn ca còn trống *</h3>
              <AvailabilityGrid
                slots={availabilityQuery.data}
                selectedSlot={selectedSlot}
                disabled={createMutation.isPending}
                onSelect={(slot) => {
                  setSelectedSlot(slot)
                  createMutation.reset()
                }}
              />
            </div>
          )}

          {createMutation.isSuccess && (
            <p className="owner-save-success" role="status">
              Đã tạo booking {createMutation.data.bookingCode}. Thanh toán tiền mặt đang CHƯA THANH TOÁN.
            </p>
          )}
          {createMutation.isError && (
            <p className="form-field__error" role="alert">
              {createMutation.error instanceof ApiError && createMutation.error.code === 'CANCELLATION_POLICY_REQUIRED'
                ? 'Cần cấu hình chính sách hủy tại chi tiết địa điểm trước khi tạo booking.'
                : createMutation.error instanceof ApiError && createMutation.error.code === 'CANCELLATION_POLICY_INVALID'
                ? 'Chính sách hủy không hợp lệ. Hãy lưu phiên bản hợp lệ tại chi tiết địa điểm.'
                : createMutation.error instanceof ApiError && createMutation.error.status === 409
                ? 'Ca vừa được giữ bởi booking khác. Lịch trống đã được làm mới.'
                : createMutation.error.message || 'Không thể tạo booking offline.'}
            </p>
          )}

          <button
            className="button button--primary"
            type="submit"
            disabled={!selectedSlot || createMutation.isPending}
          >
            {createMutation.isPending ? 'Đang tạo...' : 'Tạo booking chưa thanh toán'}
          </button>
        </form>
      )}
    </section>
  )
}
