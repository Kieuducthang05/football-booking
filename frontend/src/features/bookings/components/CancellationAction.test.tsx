import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, expect, it, vi } from 'vitest'
import { apiClient } from '../../../api/apiClient'
import { ApiError } from '../../../api/apiError'
import { CancellationAction } from './CancellationAction'

vi.mock('../../../api/apiClient', () => ({ apiClient: { get: vi.fn(), patch: vi.fn() } }))
const get = vi.mocked(apiClient.get)
const patch = vi.mocked(apiClient.patch)
const quote = { paidAmount: 150001, entitlement: 75001, newRefund: 75001, refundPercentage: 50, token: 'preview', method: 'MOCK' }
const button = { name: 'Hủy booking' }

function mount(owner = false, enabled = true) {
  get.mockResolvedValueOnce({ data: { bookingCancellation: enabled } })
  const client = new QueryClient()
  render(<QueryClientProvider client={client}>
    <CancellationAction bookingId={3} owner={owner} />
  </QueryClientProvider>)
  return client
}

beforeEach(() => vi.resetAllMocks())

it('hides cancellation without a server capability', async () => {
  const client = mount(false, false)
  await waitFor(() => expect(client.getQueryData(['payment-capabilities'])).toBeDefined())
  expect(screen.queryByRole('button', button)).toBeNull()
})

it('requires owner reason and sends only the reason and preview token', async () => {
  mount(true)
  get.mockResolvedValueOnce({ data: { ...quote, method: 'CASH', refundPercentage: 100, entitlement: 150001, newRefund: 150001 } })
  patch.mockResolvedValueOnce({ data: {} })
  await userEvent.click(await screen.findByRole('button', button))
  expect(await screen.findByText(/giao tiền mặt/)).toBeVisible()
  const confirm = within(screen.getByRole('dialog')).getByRole('button', button)
  expect(confirm).toBeDisabled()
  await userEvent.type(screen.getByLabelText('Lý do hủy'), '  Sửa sân  ')
  await userEvent.click(confirm)
  expect(patch).toHaveBeenCalledWith('/api/owner/bookings/3/cancel', { reason: 'Sửa sân' },
    { headers: { 'Cancellation-Preview': 'preview' } })
})

it('requires a fresh quote after cutoff conflict and displays a zero refund', async () => {
  mount()
  get.mockResolvedValueOnce({ data: quote }).mockResolvedValueOnce({ data: {
    ...quote, entitlement: 0, newRefund: 0, refundPercentage: 0, token: 'changed',
  } })
  patch.mockRejectedValueOnce(new ApiError('conflict', { code: 'CANCEL_PREVIEW_CHANGED' }))
  await userEvent.click(await screen.findByRole('button', button))
  expect(await screen.findByText(/Được hoàn 75\.001/)).toBeVisible()
  const confirm = within(screen.getByRole('dialog')).getByRole('button', button)
  await userEvent.click(confirm)
  expect(await screen.findByRole('alert')).toHaveTextContent(/đã thay đổi/)
  expect(confirm).toBeDisabled()
  await userEvent.click(screen.getByText('Xem lại mức hoàn'))
  expect(await screen.findByText(/Được hoàn 0/)).toBeVisible()
  expect(confirm).toBeEnabled()
  expect(patch).toHaveBeenCalledTimes(1)
})

it('does not submit once the server reports startAt reached', async () => {
  mount()
  get.mockRejectedValueOnce(new ApiError('conflict', { code: 'CANCEL_STARTED' }))
  await userEvent.click(await screen.findByRole('button', button))
  expect(await screen.findByRole('alert')).toHaveTextContent(/Ca đã bắt đầu/)
  expect(within(screen.getByRole('dialog')).getByRole('button', button)).toBeDisabled()
  expect(patch).not.toHaveBeenCalled()
})
