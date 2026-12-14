import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { beforeEach, expect, it, vi } from 'vitest'
import { ApiError } from '../../../api/apiError'
import { getCancellationPolicy, saveCancellationPolicy } from '../api/ownerCancellationPolicyApi'
import { CancellationPolicyForm } from './CancellationPolicyForm'

vi.mock('../api/ownerCancellationPolicyApi', () => ({ getCancellationPolicy: vi.fn(), saveCancellationPolicy: vi.fn() }))

const example = [{ cutoffMinutes: 0, refundPercentage: 0 }, { cutoffMinutes: 1440, refundPercentage: 100 }]
const saved = { id: 11, stadiumId: 21, version: 1, createdAt: '2026-12-15T00:00:00Z', tiers: example }
function mount() {
  return render(<QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false }, mutations: { retry: false } } })}>
    <CancellationPolicyForm stadiumId={21} />
  </QueryClientProvider>)
}

beforeEach(() => {
  vi.resetAllMocks()
  vi.mocked(getCancellationPolicy).mockRejectedValue(new ApiError('Missing', { code: 'CANCELLATION_POLICY_REQUIRED', status: 409 }))
  vi.mocked(saveCancellationPolicy).mockResolvedValue(saved)
})

it('requires an explicit example selection and saves the server version', async () => {
  const user = userEvent.setup(); mount()
  await screen.findByText(/Chưa có chính sách/)
  expect(screen.queryByLabelText('Mốc phút 1')).toBeNull()
  expect(saveCancellationPolicy).not.toHaveBeenCalled()
  await user.click(screen.getByRole('button', { name: 'Dùng ví dụ 24 giờ hoàn 100%' }))
  await user.click(screen.getByRole('button', { name: 'Lưu phiên bản mới' }))
  await screen.findByText('Đã lưu phiên bản 1.')
  expect(saveCancellationPolicy).toHaveBeenCalledWith(21, example)
})

it('rejects duplicate cutoffs and decreasing percentages before save', async () => {
  const user = userEvent.setup(); mount()
  await screen.findByText(/Chưa có chính sách/)
  await user.click(screen.getByRole('button', { name: 'Dùng ví dụ 24 giờ hoàn 100%' }))
  await user.clear(screen.getByLabelText('Mốc phút 2')); await user.type(screen.getByLabelText('Mốc phút 2'), '0')
  await user.click(screen.getByRole('button', { name: 'Lưu phiên bản mới' }))
  expect(await screen.findByRole('alert')).toHaveTextContent('Cần mốc 0 phút')
  expect(saveCancellationPolicy).not.toHaveBeenCalled()
  await user.clear(screen.getByLabelText('Mốc phút 2')); await user.type(screen.getByLabelText('Mốc phút 2'), '60')
  await user.clear(screen.getByLabelText('Tỷ lệ hoàn 1')); await user.type(screen.getByLabelText('Tỷ lệ hoàn 1'), '90')
  await user.clear(screen.getByLabelText('Tỷ lệ hoàn 2')); await user.type(screen.getByLabelText('Tỷ lệ hoàn 2'), '50')
  await user.click(screen.getByRole('button', { name: 'Lưu phiên bản mới' }))
  expect(saveCancellationPolicy).not.toHaveBeenCalled()
})

it('loads a persisted version and displays a failed save without discarding edits', async () => {
  vi.mocked(getCancellationPolicy).mockResolvedValue(saved)
  vi.mocked(saveCancellationPolicy).mockRejectedValue(new ApiError('Denied', { status: 404 }))
  const user = userEvent.setup(); mount()
  await screen.findByText('Phiên bản 1')
  await user.clear(screen.getByLabelText('Tỷ lệ hoàn 2')); await user.type(screen.getByLabelText('Tỷ lệ hoàn 2'), '75')
  await user.click(screen.getByRole('button', { name: 'Lưu phiên bản mới' }))
  await waitFor(() => expect(screen.getByRole('alert')).toHaveTextContent('Denied'))
  expect(screen.getByLabelText('Tỷ lệ hoàn 2')).toHaveValue(75)
  expect(screen.getByText('Phiên bản 1')).toBeInTheDocument()
})

it('shows authorization/load failures and offers a refetch', async () => {
  vi.mocked(getCancellationPolicy).mockRejectedValue(new ApiError('Không tìm thấy sân', { status: 404 }))
  const user = userEvent.setup(); mount()
  expect(await screen.findByRole('alert')).toHaveTextContent('Không tìm thấy sân')
  expect(screen.queryByRole('button', { name: 'Lưu phiên bản mới' })).toBeNull()
  vi.mocked(getCancellationPolicy).mockResolvedValue(saved)
  await user.click(screen.getByRole('button', { name: 'Tải lại' }))
  await screen.findByText('Phiên bản 1')
})
