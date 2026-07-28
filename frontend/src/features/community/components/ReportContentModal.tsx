import { useEffect, useState } from 'react'

import { Modal } from '../../../components/ui'
import { reportContentSchema, reportReasons } from '../schemas/commentSchemas'
import { useCommunityReport } from '../hooks/useCommunityReport'
import type {
  ContentReportReason,
  ContentTargetType,
} from '../types/community'
import { reportReasonLabels } from './communityFormatters'

interface ReportContentModalProps {
  isOpen: boolean
  targetType: ContentTargetType
  targetId: number
  onClose: () => void
  onReported?: () => void
}

export function ReportContentModal({
  isOpen,
  targetType,
  targetId,
  onClose,
  onReported,
}: ReportContentModalProps) {
  const [reason, setReason] = useState<ContentReportReason>()
  const [description, setDescription] = useState('')
  const [error, setError] = useState<string>()
  const reportMutation = useCommunityReport()

  useEffect(() => {
    if (!isOpen) {
      setReason(undefined)
      setDescription('')
      setError(undefined)
      reportMutation.reset()
    }
  }, [isOpen]) // eslint-disable-line react-hooks/exhaustive-deps

  const submit = async () => {
    if (reportMutation.isPending) return
    const result = reportContentSchema.safeParse({ reason, description })
    if (!result.success) {
      setError(result.error.issues[0]?.message)
      return
    }

    setError(undefined)
    try {
      await reportMutation.mutateAsync({
        targetType,
        targetId,
        reason: result.data.reason,
        description: result.data.description || null,
      })
      onReported?.()
      onClose()
    } catch (submitError) {
      setError(submitError instanceof Error
        ? submitError.message
        : 'Không thể gửi báo cáo. Vui lòng thử lại.')
    }
  }

  return (
    <Modal
      isOpen={isOpen}
      title="Báo cáo nội dung"
      onClose={onClose}
      footer={(
        <>
          <button
            className="button button--secondary"
            type="button"
            disabled={reportMutation.isPending}
            onClick={onClose}
          >
            Hủy
          </button>
          <button
            className="button button--danger"
            type="button"
            disabled={reportMutation.isPending}
            onClick={() => void submit()}
          >
            {reportMutation.isPending ? 'Đang gửi...' : 'Gửi báo cáo'}
          </button>
        </>
      )}
    >
      <div className="community-modal-form">
        <p>Báo cáo sẽ được quản trị viên xem xét. Danh tính của bạn không hiển thị cho tác giả.</p>
        <label>
          <span>Lý do <strong aria-hidden="true">*</strong></span>
          <select
            value={reason ?? ''}
            onChange={(event) => setReason(
              event.target.value
                ? event.target.value as ContentReportReason
                : undefined,
            )}
          >
            <option value="">Chọn lý do</option>
            {reportReasons.map((item) => (
              <option value={item} key={item}>{reportReasonLabels[item]}</option>
            ))}
          </select>
        </label>
        <label>
          <span>Mô tả thêm</span>
          <textarea
            value={description}
            maxLength={1_000}
            rows={4}
            placeholder="Cung cấp thêm thông tin để quản trị viên xem xét..."
            onChange={(event) => setDescription(event.target.value)}
          />
          <small>{description.length}/1000</small>
        </label>
        {error && <p className="form-field__error" role="alert">{error}</p>}
      </div>
    </Modal>
  )
}
