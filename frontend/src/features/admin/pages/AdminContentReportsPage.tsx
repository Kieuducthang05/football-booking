import { useEffect, useState } from 'react'

import { PageContainer } from '../../../components/layout'
import {
  EmptyState,
  ErrorMessage,
  LoadingSpinner,
  Modal,
  Pagination,
  StatusBadge,
} from '../../../components/ui'
import {
  reportReasonLabels,
} from '../../community/components/communityFormatters'
import type { ContentReportStatus } from '../../community'
import {
  useAdminContentReport,
  useAdminContentReports,
  useAdminChatReportContext,
  useModerateCommunityContent,
  useResolveContentReport,
} from '../hooks/useContentReports'
import type {
  AdminContentReport,
  ModerateCommunityContentRequest,
  ResolveContentReportRequest,
} from '../types/contentReport'

const reportStatuses: Array<ContentReportStatus | 'ALL'> = [
  'ALL',
  'PENDING',
  'REVIEWING',
  'RESOLVED',
  'REJECTED',
]

const reportStatusLabels: Record<ContentReportStatus, string> = {
  PENDING: 'Chờ xử lý',
  REVIEWING: 'Đang xem xét',
  RESOLVED: 'Đã xử lý',
  REJECTED: 'Bác báo cáo',
}

const targetLabels = {
  POST: 'Bài viết',
  COMMENT: 'Bình luận',
  MESSAGE: 'Tin nhắn',
  USER: 'Người dùng',
} as const

function formatDate(value: string) {
  return new Intl.DateTimeFormat('vi-VN', {
    dateStyle: 'medium',
    timeStyle: 'short',
  }).format(new Date(value))
}

export function AdminContentReportsPage() {
  const [page, setPage] = useState(0)
  const [status, setStatus] = useState<ContentReportStatus | 'ALL'>('PENDING')
  const [selectedId, setSelectedId] = useState<number>()
  const [resolutionAction, setResolutionAction] = useState<ResolveContentReportRequest['status']>()
  const [moderationAction, setModerationAction] = useState<ModerateCommunityContentRequest['action']>()
  const [reason, setReason] = useState('')
  const [actionError, setActionError] = useState<string>()
  const [resultMessage, setResultMessage] = useState<string>()
  const [contextReportId, setContextReportId] = useState<number>()
  const [auditReason, setAuditReason] = useState('')
  const [contextError, setContextError] = useState<string>()
  const filters = { status: status === 'ALL' ? undefined : status, page, size: 20 }
  const reportsQuery = useAdminContentReports(filters)
  const detailQuery = useAdminContentReport(selectedId)
  const resolveMutation = useResolveContentReport()
  const moderationMutation = useModerateCommunityContent()
  const contextMutation = useAdminChatReportContext()

  useEffect(() => setPage(0), [status])

  const closeAction = () => {
    setResolutionAction(undefined)
    setModerationAction(undefined)
    setReason('')
    setActionError(undefined)
  }

  const resolve = async () => {
    if (!selectedId || !resolutionAction || !reason.trim()) {
      setActionError('Hãy nhập kết quả xử lý.')
      return
    }

    setActionError(undefined)
    try {
      await resolveMutation.mutateAsync({
        reportId: selectedId,
        payload: { status: resolutionAction, resolution: reason.trim() },
      })
      setResultMessage(resolutionAction === 'RESOLVED'
        ? 'Đã xử lý báo cáo và lưu audit.'
        : 'Đã bác báo cáo và lưu audit.')
      closeAction()
    } catch (error) {
      setActionError(error instanceof Error ? error.message : 'Không thể xử lý báo cáo.')
    }
  }

  const moderate = async () => {
    const report = detailQuery.data
    if (!report || !moderationAction) return
    if (report.targetType !== 'POST' && report.targetType !== 'COMMENT') {
      setActionError('Loại nội dung này không hỗ trợ thao tác kiểm duyệt tại đây.')
      return
    }
    if (!reason.trim()) {
      setActionError('Hãy nhập lý do kiểm duyệt.')
      return
    }

    setActionError(undefined)
    try {
      await moderationMutation.mutateAsync({
        targetType: report.targetType,
        targetId: report.targetId,
        action: moderationAction,
        reason: reason.trim() || undefined,
      })
      setResultMessage(moderationAction === 'hide'
        ? 'Đã ẩn nội dung và lưu audit.'
        : 'Đã khôi phục nội dung và lưu audit.')
      closeAction()
    } catch (error) {
      setActionError(error instanceof Error ? error.message : 'Không thể kiểm duyệt nội dung.')
    }
  }

  const reports = reportsQuery.data

  const loadMessageContext = async () => {
    const normalizedAuditReason = auditReason.trim().replace(/\s+/g, ' ')
    if (!contextReportId || normalizedAuditReason.length < 10) {
      setContextError('Lý do nghiệp vụ phải có ít nhất 10 ký tự.')
      return
    }
    setContextError(undefined)
    try {
      await contextMutation.mutateAsync({
        reportId: contextReportId,
        auditReason: normalizedAuditReason,
      })
    } catch (error) {
      setContextError(error instanceof Error
        ? error.message
        : 'Không thể tải ngữ cảnh tin nhắn.')
    }
  }

  const closeMessageContext = () => {
    setContextReportId(undefined)
    setAuditReason('')
    setContextError(undefined)
    contextMutation.reset()
  }

  return (
    <PageContainer className="admin-page admin-content-reports">
      <header className="admin-page-header">
        <div>
          <p className="page-eyebrow">Community safety</p>
          <h1>Báo cáo nội dung</h1>
          <p>Xem xét bằng chứng, kiểm duyệt nội dung và lưu lại quyết định minh bạch.</p>
        </div>
        <label className="admin-header-filter">
          <span className="sr-only">Lọc trạng thái báo cáo</span>
          <select
            value={status}
            onChange={(event) => setStatus(event.target.value as ContentReportStatus | 'ALL')}
          >
            {reportStatuses.map((item) => (
              <option value={item} key={item}>
                {item === 'ALL' ? 'Tất cả trạng thái' : reportStatusLabels[item]}
              </option>
            ))}
          </select>
        </label>
      </header>

      {resultMessage && <p className="admin-result" role="status">{resultMessage}</p>}

      {reportsQuery.isPending ? (
        <LoadingSpinner label="Đang tải báo cáo..." size="large" />
      ) : reportsQuery.isError ? (
        <ErrorMessage
          message={reportsQuery.error instanceof Error
            ? reportsQuery.error.message
            : 'Không thể tải danh sách báo cáo.'}
          onRetry={() => void reportsQuery.refetch()}
        />
      ) : !reports || reports.content.length === 0 ? (
        <EmptyState
          title="Không có báo cáo phù hợp"
          description="Các báo cáo mới sẽ xuất hiện tại đây."
        />
      ) : (
        <>
          <div className="content-report-list">
            {reports.content.map((report) => (
              <article className="content-report-card" key={report.id}>
                <div className="content-report-card__meta">
                  <StatusBadge
                    status={report.status}
                    label={reportStatusLabels[report.status]}
                  />
                  <time dateTime={report.createdAt}>{formatDate(report.createdAt)}</time>
                </div>
                <h2>{targetLabels[report.targetType]} #{report.targetId}</h2>
                <p><strong>{reportReasonLabels[report.reason]}</strong></p>
                {report.description && <p>{report.description}</p>}
                <button
                  className="button button--secondary"
                  type="button"
                  onClick={() => {
                    setSelectedId(report.id)
                    setResultMessage(undefined)
                  }}
                >
                  Xem và xử lý
                </button>
              </article>
            ))}
          </div>
          <Pagination
            currentPage={reports.page + 1}
            totalPages={reports.totalPages}
            onPageChange={(nextPage) => setPage(nextPage - 1)}
          />
        </>
      )}

      <Modal
        isOpen={selectedId !== undefined}
        title={`Chi tiết báo cáo #${selectedId ?? ''}`}
        onClose={() => {
          setSelectedId(undefined)
          closeAction()
        }}
      >
        {detailQuery.isPending ? (
          <LoadingSpinner label="Đang tải chi tiết..." />
        ) : detailQuery.isError || !detailQuery.data ? (
          <ErrorMessage
            message={detailQuery.error instanceof Error
              ? detailQuery.error.message
              : 'Không thể tải chi tiết báo cáo.'}
            onRetry={() => void detailQuery.refetch()}
          />
        ) : (
          <ReportDetail
            report={detailQuery.data}
            disabled={resolveMutation.isPending || moderationMutation.isPending}
            onResolve={setResolutionAction}
            onModerate={setModerationAction}
            onViewMessageContext={(reportId) => {
              setSelectedId(undefined)
              setContextReportId(reportId)
            }}
          />
        )}
      </Modal>

      <Modal
        isOpen={contextReportId !== undefined}
        title="Ngữ cảnh tin nhắn được báo cáo"
        onClose={closeMessageContext}
        footer={(
          <>
            <button
              className="button button--secondary"
              type="button"
              onClick={closeMessageContext}
            >
              Đóng
            </button>
            {!contextMutation.data && (
              <button
                className="button"
                type="button"
                disabled={contextMutation.isPending}
                onClick={() => void loadMessageContext()}
              >
                {contextMutation.isPending ? 'Đang tải...' : 'Xem và ghi audit'}
              </button>
            )}
          </>
        )}
      >
        {!contextMutation.data ? (
          <div className="community-modal-form">
            <p>
              Mỗi lần xem đều được ghi vào audit bất biến. Chỉ nhập lý do nghiệp vụ
              cụ thể liên quan tới báo cáo này.
            </p>
            <label>
              <span>Lý do xem ngữ cảnh</span>
              <textarea
                rows={3}
                minLength={10}
                maxLength={500}
                required
                value={auditReason}
                onChange={(event) => setAuditReason(event.target.value)}
              />
            </label>
            {contextError && (
              <p className="form-field__error" role="alert">{contextError}</p>
            )}
          </div>
        ) : (
          <div className="admin-chat-context">
            <p>
              Conversation #{contextMutation.data.conversationId} · Tin được báo cáo
              #{contextMutation.data.reportedMessageId}
            </p>
            {contextMutation.data.messages.map((message) => (
              <article
                className={message.reported ? 'admin-chat-context__reported' : ''}
                key={message.id}
              >
                <header>
                  <strong>{message.senderName}</strong>
                  <time dateTime={message.createdAt}>{formatDate(message.createdAt)}</time>
                </header>
                <p>{message.content || '[Tin nhắn không có nội dung văn bản]'}</p>
                {message.reported && <small>Tin nhắn được báo cáo</small>}
              </article>
            ))}
          </div>
        )}
      </Modal>

      <Modal
        isOpen={Boolean(resolutionAction || moderationAction)}
        title={resolutionAction
          ? (resolutionAction === 'RESOLVED' ? 'Xác nhận xử lý báo cáo' : 'Bác báo cáo')
          : (moderationAction === 'hide' ? 'Ẩn nội dung' : 'Khôi phục nội dung')}
        onClose={closeAction}
        footer={(
          <>
            <button className="button button--secondary" type="button" onClick={closeAction}>
              Hủy
            </button>
            <button
              className={moderationAction === 'hide' ? 'button button--danger' : 'button'}
              type="button"
              disabled={resolveMutation.isPending || moderationMutation.isPending}
              onClick={() => void (resolutionAction ? resolve() : moderate())}
            >
              {resolveMutation.isPending || moderationMutation.isPending
                ? 'Đang xử lý...'
                : 'Xác nhận'}
            </button>
          </>
        )}
      >
        <div className="community-modal-form">
          <label>
            <span>{resolutionAction ? 'Kết quả xử lý' : 'Lý do kiểm duyệt'}</span>
            <textarea
              value={reason}
              rows={4}
              maxLength={1_000}
              onChange={(event) => setReason(event.target.value)}
            />
          </label>
          {actionError && <p className="form-field__error" role="alert">{actionError}</p>}
        </div>
      </Modal>
    </PageContainer>
  )
}

function ReportDetail({
  report,
  disabled,
  onResolve,
  onModerate,
  onViewMessageContext,
}: {
  report: AdminContentReport
  disabled: boolean
  onResolve: (status: ResolveContentReportRequest['status']) => void
  onModerate: (action: ModerateCommunityContentRequest['action']) => void
  onViewMessageContext: (reportId: number) => void
}) {
  const canModerate = report.targetType === 'POST' || report.targetType === 'COMMENT'
  const canResolve = report.status === 'PENDING' || report.status === 'REVIEWING'

  return (
    <div className="content-report-detail">
      <dl>
        <div><dt>Đối tượng</dt><dd>{targetLabels[report.targetType]} #{report.targetId}</dd></div>
        <div><dt>Lý do</dt><dd>{reportReasonLabels[report.reason]}</dd></div>
        <div><dt>Người báo cáo</dt><dd>#{report.reporterId}</dd></div>
        <div><dt>Trạng thái</dt><dd>{reportStatusLabels[report.status]}</dd></div>
      </dl>
      {report.description && <p>{report.description}</p>}
      {report.resolution && (
        <div className="content-report-detail__resolution">
          <strong>Kết quả đã lưu</strong>
          <p>{report.resolution}</p>
        </div>
      )}
      <div className="content-report-detail__actions">
        {report.targetType === 'MESSAGE' && (
          <button
            className="button button--secondary"
            type="button"
            disabled={disabled}
            onClick={() => onViewMessageContext(report.id)}
          >
            Xem ngữ cảnh tin nhắn
          </button>
        )}
        {canModerate && (
          <>
            <button
              className="button button--danger"
              type="button"
              disabled={disabled}
              onClick={() => onModerate('hide')}
            >
              Ẩn nội dung
            </button>
            <button
              className="button button--secondary"
              type="button"
              disabled={disabled}
              onClick={() => onModerate('restore')}
            >
              Khôi phục
            </button>
          </>
        )}
        {canResolve && (
          <>
            <button
              className="button"
              type="button"
              disabled={disabled}
              onClick={() => onResolve('RESOLVED')}
            >
              Đánh dấu đã xử lý
            </button>
            <button
              className="button button--secondary"
              type="button"
              disabled={disabled}
              onClick={() => onResolve('REJECTED')}
            >
              Bác báo cáo
            </button>
          </>
        )}
      </div>
    </div>
  )
}
