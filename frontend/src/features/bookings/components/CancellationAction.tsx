import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useRef, useState } from 'react'
import { apiClient } from '../../../api/apiClient'
import { ApiError } from '../../../api/apiError'
import { Modal } from '../../../components/ui'
import { bookingError } from './bookingErrors'
import { getCapabilities } from '../../payments/api/mockCheckout'
import { paymentQueryKeys } from '../../payments/hooks/usePayments'
import { ownerBookingQueryKeys } from '../../owner/hooks/useOwnerBookings'
import { availabilityQueryKeys, bookingQueryKeys } from '../hooks/useBooking'
import type { Booking } from '../types/booking'
import { formatBookingPrice } from './index'

interface Preview {
  token: string
  method: 'MOCK' | 'CASH' | null
  paidAmount: number
  entitlement: number
  newRefund: number
  refundPercentage: number
}

const errors: Record<string, string> = {
  CANCEL_STARTED: 'Ca đã bắt đầu. Bạn không thể hủy booking này.',
  CANCEL_NOT_ALLOWED: 'Trạng thái hiện tại không cho phép hủy.',
  CANCEL_PREVIEW_CHANGED: 'Mức hoàn hoặc giao dịch đã thay đổi. Vui lòng xem lại trước khi hủy.',
  CANCEL_REPLAY_CONFLICT: 'Booking đã được hủy ở nơi khác.',
  CANCELLATION_POLICY_REQUIRED: 'Booking thiếu chính sách hủy tại thời điểm đặt.',
  CANCEL_PAYMENT_INVALID: 'Cần kiểm tra giao dịch trước khi hủy.',
  REFUND_PAID_SOURCE_INVALID: 'Chưa xác minh được khoản đã thu.',
}

export function CancellationAction({ bookingId, owner = false }: { bookingId: number, owner?: boolean }) {
  const client = useQueryClient()
  const [open, setOpen] = useState(false)
  const [reason, setReason] = useState('')
  const sending = useRef(false)
  const capabilities = useQuery({
    queryKey: ['payment-capabilities'], queryFn: getCapabilities, retry: false,
  })
  const enabled = capabilities.isSuccess && capabilities.data?.bookingCancellation === true
  const path = (owner ? '/api/owner/bookings/' : '/api/bookings/') + bookingId
  const preview = useQuery({
    queryKey: ['cancellation-preview', path],
    queryFn: async () => (await apiClient.get<Preview>(path + '/cancellation-preview')).data,
    enabled: enabled && open, retry: false, gcTime: 0, staleTime: 0, refetchOnWindowFocus: false,
  })
  const cancel = useMutation({
    mutationFn: async (token: string) => (await apiClient.patch<Booking>(path + '/cancel',
      owner ? { reason: reason.trim() } : undefined, { headers: { 'Cancellation-Preview': token } })).data,
    retry: false,
    onSuccess: data => {
      if (!owner) client.setQueryData(bookingQueryKeys.detail(bookingId), data)
      setOpen(false)
    },
    onSettled: async () => {
      await Promise.all([
        bookingQueryKeys.all, ownerBookingQueryKeys.all, paymentQueryKeys.booking(bookingId),
        availabilityQueryKeys.all, ['stadium-availability'], ['owner-dashboard'],
      ].map(queryKey => client.invalidateQueries({ queryKey })))
      sending.current = false
    },
  })
  if (!enabled) return null
  const error = cancel.error ?? preview.error
  const quote = preview.data
  const disabled = preview.isFetching || !quote?.token || !!error || cancel.isPending || (owner && !reason.trim())
  function submit() {
    if (disabled || sending.current || !quote) return
    sending.current = true
    cancel.mutate(quote.token)
  }
  function close() {
    if (!sending.current) {
      setOpen(false)
      setReason('')
      cancel.reset()
    }
  }
  return (
    <>
      <button className="button button--danger-outline" type="button" onClick={() => setOpen(true)}>Hủy booking</button>
      <Modal isOpen={open} title="Xác nhận hủy booking" onClose={close} footer={
        <>
          <button className="button button--secondary" type="button" onClick={close} disabled={cancel.isPending}>Giữ booking</button>
          <button className="button button--danger" type="button" disabled={disabled} onClick={submit}>Hủy booking</button>
        </>
      }>
        {error ? <>
          <p role="alert">{(error instanceof ApiError && errors[error.code]) || bookingError(error, owner) || 'Không thể xác nhận hủy. Hãy kiểm tra lại booking.'}</p>
          <button type="button" className="button button--secondary" onClick={() => {
            cancel.reset()
            void preview.refetch()
          }}>Xem lại mức hoàn</button>
        </> : preview.isFetching ? <p>Đang tính mức hoàn…</p> : quote && <>
          <p>Lượt giữ sân sẽ được giải phóng. Bạn không thể hoàn tác sau khi hủy.</p>
          {quote.method === 'MOCK' && <p>Thanh toán mô phỏng — không phát sinh giao dịch thật</p>}
          {quote.paidAmount > 0 ? <>
            <p>Đã thu {formatBookingPrice(quote.paidAmount)} · Mức hoàn {quote.refundPercentage}%</p>
            <p><strong>Được hoàn {formatBookingPrice(quote.entitlement)}{quote.method === 'MOCK' && ' (mô phỏng)'}</strong></p>
            {quote.newRefund !== quote.entitlement && <p>Khoản hoàn bổ sung {formatBookingPrice(quote.newRefund)}</p>}
            {quote.newRefund > 0 && <p>{quote.method === 'CASH'
              ? 'Chủ sân cần giao tiền mặt và xác nhận riêng.'
              : 'Khoản hoàn sẽ chờ xử lý sau khi hủy.'}</p>}
          </> : <p>Chưa ghi nhận thanh toán. Không tạo khoản hoàn khi hủy.</p>}
        </>}
        {owner && <label>Lý do hủy
          <textarea required maxLength={500} value={reason} disabled={cancel.isPending}
            onChange={event => setReason(event.target.value)} />
        </label>}
      </Modal>
    </>
  )
}
