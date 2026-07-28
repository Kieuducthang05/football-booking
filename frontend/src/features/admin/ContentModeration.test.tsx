import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import {
  getAdminChatReportContext,
  getAdminContentReport,
  getAdminContentReports,
  moderateCommunityContent,
  resolveAdminContentReport,
} from './api/moderationApi'
import { AdminContentReportsPage } from './pages/AdminContentReportsPage'
import type { AdminContentReport } from './types/contentReport'

vi.mock('./api/moderationApi', () => ({
  getAdminContentReports: vi.fn(),
  getAdminContentReport: vi.fn(),
  getAdminChatReportContext: vi.fn(),
  moderateCommunityContent: vi.fn(),
  resolveAdminContentReport: vi.fn(),
}))

const mockedGetReports = vi.mocked(getAdminContentReports)
const mockedGetReport = vi.mocked(getAdminContentReport)
const mockedGetChatContext = vi.mocked(getAdminChatReportContext)
const mockedModerate = vi.mocked(moderateCommunityContent)

const report: AdminContentReport = {
  id: 22,
  reporterId: 7,
  targetType: 'POST',
  targetId: 41,
  reason: 'HARASSMENT',
  description: 'Nội dung công kích người khác.',
  status: 'PENDING',
  reviewedBy: null,
  resolution: null,
  reviewedAt: null,
  createdAt: '2026-07-28T10:00:00Z',
  updatedAt: '2026-07-28T10:00:00Z',
}

function renderPage() {
  const queryClient = new QueryClient({
    defaultOptions: {
      queries: { retry: false },
      mutations: { retry: false },
    },
  })
  render(
    <MemoryRouter>
      <QueryClientProvider client={queryClient}>
        <AdminContentReportsPage />
      </QueryClientProvider>
    </MemoryRouter>,
  )
}

describe('community moderation', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mockedGetReports.mockResolvedValue({
      content: [report],
      page: 0,
      size: 20,
      totalElements: 1,
      totalPages: 1,
      first: true,
      last: true,
    })
    mockedGetReport.mockResolvedValue(report)
    mockedModerate.mockResolvedValue()
    vi.mocked(resolveAdminContentReport).mockResolvedValue({
      ...report,
      status: 'RESOLVED',
      resolution: 'Đã xử lý.',
    })
  })

  it('loads report detail and sends a required audit reason when hiding a post', async () => {
    const user = userEvent.setup()
    renderPage()

    expect(await screen.findByText('Nội dung công kích người khác.')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Xem và xử lý' }))
    expect(await screen.findByText('Người báo cáo')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Ẩn nội dung' }))
    await user.click(screen.getByRole('button', { name: 'Xác nhận' }))
    expect(screen.getByRole('alert')).toHaveTextContent('Hãy nhập lý do kiểm duyệt')

    await user.type(screen.getByLabelText('Lý do kiểm duyệt'), 'Vi phạm tiêu chuẩn cộng đồng')
    await user.click(screen.getByRole('button', { name: 'Xác nhận' }))

    await waitFor(() => expect(mockedModerate).toHaveBeenCalledWith({
      targetType: 'POST',
      targetId: 41,
      action: 'hide',
      reason: 'Vi phạm tiêu chuẩn cộng đồng',
    }))
    expect(await screen.findByRole('status')).toHaveTextContent('Đã ẩn nội dung')
  })

  it('validates and normalizes the audit reason before loading message context', async () => {
    const messageReport: AdminContentReport = {
      ...report,
      targetType: 'MESSAGE',
      targetId: 81,
    }
    mockedGetReports.mockResolvedValue({
      content: [messageReport],
      page: 0,
      size: 20,
      totalElements: 1,
      totalPages: 1,
      first: true,
      last: true,
    })
    mockedGetReport.mockResolvedValue(messageReport)
    mockedGetChatContext.mockResolvedValue({
      reportId: 22,
      conversationId: 8,
      reportedMessageId: 81,
      messages: [{
        id: 81,
        senderId: 7,
        senderName: 'Người gửi',
        type: 'TEXT',
        content: 'Nội dung cần kiểm tra',
        status: 'ACTIVE',
        editedAt: null,
        createdAt: '2026-07-28T10:00:00Z',
        reported: true,
      }],
    })
    const user = userEvent.setup()
    renderPage()

    await user.click(await screen.findByRole('button', { name: 'Xem và xử lý' }))
    await user.click(await screen.findByRole('button', { name: 'Xem ngữ cảnh tin nhắn' }))
    expect(screen.getAllByRole('dialog')).toHaveLength(1)

    const reasonInput = screen.getByLabelText('Lý do xem ngữ cảnh')
    await user.type(reasonInput, 'quá ngắn')
    await user.click(screen.getByRole('button', { name: 'Xem và ghi audit' }))
    expect(screen.getByRole('alert')).toHaveTextContent('ít nhất 10 ký tự')
    expect(mockedGetChatContext).not.toHaveBeenCalled()

    await user.clear(reasonInput)
    await user.type(reasonInput, '  Điều tra   báo cáo quấy rối  ')
    await user.click(screen.getByRole('button', { name: 'Xem và ghi audit' }))

    await waitFor(() => expect(mockedGetChatContext).toHaveBeenCalledWith(
      22,
      'Điều tra báo cáo quấy rối',
    ))
    expect(await screen.findByText('Nội dung cần kiểm tra')).toBeInTheDocument()
    expect(screen.getAllByRole('dialog')).toHaveLength(1)
  })
})
