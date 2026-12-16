import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useRef, useState } from 'react'
import { ApiError } from '../../../api/apiError'
import { Modal } from '../../../components/ui'
import { bookingError } from '../../bookings/components/bookingErrors'
import { formatBookingPrice } from '../../bookings/components'
import { paymentQueryKeys } from '../../payments/hooks/usePayments'
import { markCashPaid } from '../api/ownerBookingApi'
import { ownerBookingQueryKeys } from '../hooks/useOwnerBookings'
import type { OwnerBooking } from '../types/ownerBooking'

export function CashCollection({ booking }: { booking: OwnerBooking }) {
  const client = useQueryClient()
  const [open, setOpen] = useState(false)
  const [reason, setReason] = useState('')
  const [reference, setReference] = useState('')
  const [key, setKey] = useState(() => crypto.randomUUID())
  const sending = useRef(false)
  const mutation = useMutation({
    mutationFn: () => markCashPaid(booking.id, {
      commandKey: key, reason: reason.trim(), reference: reference.trim(),
    }),
    retry: false,
    onSuccess: () => setOpen(false),
    onSettled: async () => {
      await Promise.all([
        ownerBookingQueryKeys.all, paymentQueryKeys.booking(booking.id), ['owner-dashboard'],
      ].map(queryKey => client.invalidateQueries({ queryKey })))
      sending.current = false
    },
  })
  const status = booking.ownerActions?.paymentStatus
  const allowed = booking.status === 'CONFIRMED' && status === 'UNPAID'
    && (booking.allowedActions?.includes('MARK_PAID') ?? booking.pricingMode === 'HOURLY_LEGACY')
    && booking.ownerActions?.markPaid === true && !booking.ownerActions.complete
  const disabled = !reason.trim() || !reference.trim() || mutation.isPending
  function submit() {
    if (!allowed || disabled || sending.current) return
    sending.current = true
    mutation.mutate()
  }
  function close() {
    if (!sending.current) setOpen(false)
  }
  return (
    <section aria-label="Thu tiền tại sân">
      <p>Tiền mặt · <strong>{status === 'PAID' ? 'Đã thu tiền'
        : status === 'UNPAID' ? 'Chưa thu tiền' : 'Cần kiểm tra'}</strong></p>
      {allowed && <button className="button" type="button"
        disabled={mutation.isPending} onClick={() => setOpen(true)}>Ghi nhận thu tiền</button>}
      <Modal isOpen={open && allowed} title="Ghi nhận thu tiền mặt" onClose={close} footer={<>
        <button className="button button--secondary" type="button" disabled={mutation.isPending} onClick={close}>Quay lại</button>
        <button className="button" type="button" disabled={disabled} onClick={submit}>Xác nhận đã thu</button>
      </>}>
        <p>Chỉ xác nhận khi đã nhận đủ <strong>{formatBookingPrice(booking.totalPrice)}</strong> cho {booking.bookingCode}.</p>
        <div className="form-field">
          <label htmlFor="cash-reference">Mã biên nhận</label>
          <input id="cash-reference" maxLength={100} value={reference} disabled={mutation.isPending}
            onChange={e => { setReference(e.target.value); setKey(crypto.randomUUID()) }} />
        </div>
        <div className="form-field">
          <label htmlFor="cash-reason">Lý do thu</label>
          <input id="cash-reason" maxLength={500} value={reason} disabled={mutation.isPending}
            onChange={e => { setReason(e.target.value); setKey(crypto.randomUUID()) }} />
        </div>
        {mutation.error && <p role="alert">{bookingError(mutation.error, true) ?? (mutation.error instanceof ApiError && mutation.error.status === 409
          ? 'Đã có biên nhận hoặc booking không còn đủ điều kiện thu tiền.'
          : 'Chưa xác minh được kết quả. Hãy kiểm tra trạng thái trước khi thử lại.')}</p>}
      </Modal>
    </section>
  )
}
