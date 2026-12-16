import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, expect, it, vi } from 'vitest'
import { apiClient } from '../../../api/apiClient'
import { BookingPaymentPanel } from './BookingPaymentPanel'

vi.mock('../../../api/apiClient', () => ({ apiClient: { get: vi.fn(), post: vi.fn() } }))
const get = vi.mocked(apiClient.get)
const post = vi.mocked(apiClient.post)
const enabled = { paymentMode: 'MOCK', mockObservations: true, mockCheckout: true }
const payment = { id: 7, bookingId: 3, method: 'MOCK', provider: 'MOCK', amount: 150000, status: 'PENDING' }
const failure = { attemptId: 'previous', outcome: 'FAILURE', commandKey: 'original', effectStatus: 'NOT_APPLIED' }

function mount(expires = Date.now() + 600000, allowed = true) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  render(<QueryClientProvider client={client}>
    <BookingPaymentPanel bookingId={3} bookingStatus="PENDING_PAYMENT" source="ONLINE_BOOKING"
      allowedActions={allowed ? ['MOCK_CHECKOUT'] : []} serverTime={new Date().toISOString()}
      expiresAt={new Date(expires).toISOString()} />
  </QueryClientProvider>)
}

beforeEach(() => {
  vi.resetAllMocks()
})

it('keeps both gateways hidden without checkout capability', async () => {
  get.mockResolvedValueOnce({ data: { ...enabled, mockCheckout: false } })
  mount()
  expect(await screen.findByText(/đang tắt/)).toBeVisible()
  expect(screen.queryByRole('combobox')).toBeNull()
  expect(get).toHaveBeenCalledTimes(1)
})

it('cannot infer capability after network failure', async () => {
  get.mockRejectedValueOnce(new Error('offline'))
  mount()
  expect(await screen.findByText(/Chưa tải được/)).toBeVisible()
  expect(screen.queryByRole('combobox')).toBeNull()
  expect(post).not.toHaveBeenCalled()
})

it('sends only outcome and key and reads the server result', async () => {
  get.mockResolvedValueOnce({ data: enabled }).mockResolvedValueOnce({ data: [] })
    .mockResolvedValueOnce({ data: [{ ...payment, status: 'PAID' }] })
    .mockResolvedValueOnce({ data: [{ ...failure, outcome: 'SUCCESS', effectStatus: 'APPLIED' }] })
  post.mockResolvedValue({ data: {} })
  mount()
  expect(await screen.findByText(/không phát sinh giao dịch thật/)).toBeVisible()
  await userEvent.click(await screen.findByRole('button', { name: 'Thanh toán mô phỏng' }))
  expect(await screen.findByText('Đã thanh toán mô phỏng.')).toBeVisible()
  expect(post).toHaveBeenCalledWith('/api/demo/bookings/3/checkout', { outcome: 'SUCCESS', commandKey: expect.any(String) })
  expect(screen.queryByRole('combobox')).toBeNull()
})

it('reloads failure and retries with its attempt identity', async () => {
  get.mockResolvedValueOnce({ data: enabled }).mockResolvedValueOnce({ data: [payment] })
    .mockResolvedValueOnce({ data: [failure] }).mockResolvedValue({ data: [] })
  post.mockResolvedValue({ data: {} })
  mount()
  const user = userEvent.setup()
  await user.selectOptions(await screen.findByRole('combobox'), 'TIMEOUT')
  await user.click(screen.getByRole('button', { name: /Thử lại mô phỏng/ }))
  await waitFor(() => expect(post).toHaveBeenCalledWith('/api/demo/bookings/3/checkout',
    { outcome: 'TIMEOUT', commandKey: expect.any(String), retryOf: 'previous' }))
})

it('rechecks unknown without issuing any new command', async () => {
  get.mockResolvedValueOnce({ data: enabled })
  for (let i = 0; i < 2; i++) {
    get.mockResolvedValueOnce({ data: [payment] }).mockResolvedValueOnce({ data: [{ ...failure, outcome: 'TIMEOUT' }] })
  }
  mount()
  await userEvent.click(await screen.findByRole('button', { name: 'Kiểm tra lại' }))
  await waitFor(() => expect(get).toHaveBeenCalledTimes(5))
  expect(screen.getByText(/Chưa rõ kết quả/)).toBeVisible()
  expect(screen.queryByRole('combobox')).toBeNull()
  expect(post).not.toHaveBeenCalled()
})

it('resumes unapplied success by replaying the original key', async () => {
  get.mockResolvedValueOnce({ data: enabled }).mockResolvedValueOnce({ data: [payment] })
    .mockResolvedValueOnce({ data: [{ ...failure, outcome: 'SUCCESS' }] }).mockResolvedValue({ data: [] })
  post.mockResolvedValue({ data: {} })
  mount()
  await userEvent.click(await screen.findByRole('button', { name: 'Áp dụng lại kết quả' }))
  expect(post).toHaveBeenCalledWith('/api/demo/bookings/3/checkout', { outcome: 'SUCCESS', commandKey: 'original' })
})

it('withholds retry at expiry', async () => {
  get.mockResolvedValueOnce({ data: enabled }).mockResolvedValueOnce({ data: [payment] })
    .mockResolvedValueOnce({ data: [failure] })
  mount(Date.now(), false)
  expect(await screen.findByText(/đã đóng/)).toBeVisible()
  expect(screen.queryByRole('combobox')).toBeNull()
})

it('reads each reserved amount and refreshes unresolved refunds without issuing a command', async () => {
  get.mockResolvedValueOnce({ data: enabled })
  for (const status of ['NEEDS_REVIEW', 'REFUNDED']) {
    const refunds = [{ id: 1, status, amount: 50000 }, { id: 2, status: 'REFUND_FAILED', amount: 10000 },
      { id: 3, status: 'REFUND_PENDING', amount: 15000 }]
    get.mockResolvedValueOnce({ data: [{ ...payment, status: 'PAID', refunds }] })
      .mockResolvedValueOnce({ data: [{ ...failure, outcome: 'SUCCESS', effectStatus: 'APPLIED' }] })
  }
  mount()
  expect(await screen.findByText(/Chưa rõ kết quả hoàn.*50.000/)).toBeVisible()
  expect(screen.getByText(/Hoàn thất bại.*10.000/)).toBeVisible()
  expect(screen.getByText(/Đang chờ hoàn.*15.000/)).toBeVisible()
  expect(screen.queryByText(/Đã hoàn mô phỏng/)).toBeNull()
  await userEvent.click(screen.getByRole('button', { name: 'Kiểm tra lại' }))
  expect(await screen.findByText(/Đã hoàn mô phỏng.*50.000/)).toBeVisible()
  expect(post).not.toHaveBeenCalled()
})

it('keeps applied payment and review visible despite out-of-order callbacks', async () => {
  get.mockResolvedValueOnce({ data: enabled }).mockResolvedValueOnce({ data: [{ ...payment, status: 'PAID' }] })
    .mockResolvedValueOnce({ data: [
      { ...failure, outcome: 'TIMEOUT' },
      { ...failure, callback: true, outcome: 'SUCCESS', effectStatus: 'APPLIED' },
      { ...failure, callback: true, attemptId: 'other', outcome: 'SUCCESS', effectStatus: 'NEEDS_REVIEW' },
      { ...failure, callback: true },
    ] })
  mount()
  expect(await screen.findByText('Đã thanh toán mô phỏng.')).toBeVisible()
  expect(screen.getByText(/giao dịch mô phỏng khác cần kiểm tra/)).toBeVisible()
  expect(screen.queryByText(/thất bại|Chưa rõ kết quả/)).toBeNull()
  expect(screen.queryByRole('combobox')).toBeNull()
  expect(post).not.toHaveBeenCalled()
})

it('uses the server interval across client clock skew and does not issue a transition at zero', async () => {
  get.mockResolvedValueOnce({ data: enabled }).mockResolvedValueOnce({ data: [] })
  const client = new QueryClient()
  render(<QueryClientProvider client={client}>
    <BookingPaymentPanel bookingId={3} bookingStatus="PENDING_PAYMENT" source="ONLINE_BOOKING"
      serverTime="2020-01-01T00:00:00Z" expiresAt="2020-01-01T00:00:01Z" allowedActions={['MOCK_CHECKOUT']} />
  </QueryClientProvider>)
  expect(await screen.findByRole('timer')).toHaveTextContent('00:01')
  await waitFor(() => expect(screen.getByRole('timer')).toHaveTextContent('00:00'), { timeout: 3000 })
  expect(screen.getByRole('button', { name: 'Thanh toán mô phỏng' })).toBeEnabled()
  expect(screen.queryByText('Đã hết hạn')).toBeNull()
  expect(post).not.toHaveBeenCalled()
  expect(get).toHaveBeenCalledTimes(2)
})

it('cannot infer permission from a future deadline and capability alone', async () => {
  get.mockResolvedValueOnce({ data: enabled }).mockResolvedValueOnce({ data: [] })
  mount(Date.now() + 600000, false)
  expect(await screen.findByRole('timer')).toBeVisible()
  expect(screen.queryByRole('combobox')).toBeNull()
  expect(post).not.toHaveBeenCalled()
})
