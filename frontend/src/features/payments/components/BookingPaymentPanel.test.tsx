import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'

import { createPayment, getBookingPayments } from '../api/paymentApi'
import type { Payment } from '../types/payment'
import { BookingPaymentPanel } from './BookingPaymentPanel'

vi.mock('../api/mockCheckout', () => ({
  getCapabilities: vi.fn().mockResolvedValue({ paymentMode: 'VNPAY', mockCheckout: false }),
}))

vi.mock('../api/paymentApi', () => ({
  createPayment: vi.fn(),
  getBookingPayments: vi.fn(),
}))

function renderPanel() {
  const queryClient = new QueryClient({
    defaultOptions: {
      queries: { retry: false },
      mutations: { retry: false },
    },
  })
  render(
    <QueryClientProvider client={queryClient}>
      <BookingPaymentPanel bookingId={101} bookingStatus="PENDING_PAYMENT" />
    </QueryClientProvider>,
  )
}

describe('BookingPaymentPanel customer payment methods', () => {
  it('never offers CASH and submits only an online payment method', async () => {
    const user = userEvent.setup()
    const created: Payment = {
      id: 501,
      bookingId: 101,
      amount: 400_000,
      method: 'VNPAY',
      status: 'PENDING',
      provider: 'VNPAY',
      paymentReference: 'PAY-501',
      createdAt: '2026-09-20T10:00:00Z',
      updatedAt: '2026-09-20T10:00:00Z',
      version: 0,
      refunds: [],
    }
    vi.mocked(getBookingPayments).mockResolvedValue([])
    vi.mocked(createPayment).mockResolvedValue(created)
    renderPanel()

    const method = await screen.findByLabelText('Phương thức thanh toán')
    expect(method).toHaveValue('VNPAY')
    expect(screen.queryByRole('option', { name: 'Tiền mặt tại sân' })).not.toBeInTheDocument()
    expect(screen.getAllByRole('option')).toHaveLength(1)
    expect(screen.getByRole('option', { name: 'VNPay' })).toHaveValue('VNPAY')
    await user.click(screen.getByRole('button', { name: 'Thanh toán' }))

    await waitFor(() => {
      expect(createPayment).toHaveBeenCalledTimes(1)
      expect(vi.mocked(createPayment).mock.calls[0]?.[0]).toEqual({
        bookingId: 101,
        method: 'VNPAY',
      })
    })
  })
})
