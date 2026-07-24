import { zodResolver } from '@hookform/resolvers/zod'
import { useEffect, useState } from 'react'
import { useForm } from 'react-hook-form'
import { Link } from 'react-router-dom'

import { ApiError } from '../../../api/apiError'
import { PageContainer } from '../../../components/layout'
import {
  ConfirmDialog,
  ErrorMessage,
  FormField,
  LoadingSpinner,
  StatusBadge,
} from '../../../components/ui'
import { useAuth } from '../../auth'
import {
  useCancelOwnerRequest,
  useCreateOwnerRequest,
  useMyOwnerRequest,
} from '../hooks/useOwnerRequest'
import {
  createOwnerRequestSchema,
  toCreateOwnerRequestPayload,
  type CreateOwnerRequestFormValues,
} from '../ownerRequestSchemas'
import type { OwnerRequestStatus } from '../types/ownerRequestTypes'

const statusLabels: Record<OwnerRequestStatus, string> = {
  PENDING: 'Đang chờ duyệt',
  APPROVED: 'Đã phê duyệt',
  REJECTED: 'Đã từ chối',
  CANCELLED: 'Đã hủy',
}

function isSafeUrl(value: string) {
  try {
    const url = new URL(value)
    return url.protocol === 'http:' || url.protocol === 'https:'
  } catch {
    return false
  }
}

export function BecomeOwnerPage() {
  const { user } = useAuth()
  const isCustomer = user?.role === 'CUSTOMER'
  const myRequestQuery = useMyOwnerRequest({ enabled: isCustomer })
  const createMutation = useCreateOwnerRequest()
  const cancelMutation = useCancelOwnerRequest()

  const [showCancelDialog, setShowCancelDialog] = useState(false)
  const [submissionError, setSubmissionError] = useState<string | null>(null)
  const [isResubmitting, setIsResubmitting] = useState(false)

  const {
    formState: { errors, isSubmitting },
    handleSubmit,
    register,
    reset,
    setError,
  } = useForm<CreateOwnerRequestFormValues>({
    resolver: zodResolver(createOwnerRequestSchema),
    defaultValues: {
      businessName: '',
      contactPhone: user?.phone ?? '',
      verificationDocumentsText: '',
    },
  })

  // Pre-fill form values when user edits/resubmits request after rejection or cancellation
  useEffect(() => {
    if (myRequestQuery.data) {
      reset({
        businessName: myRequestQuery.data.businessName,
        contactPhone: myRequestQuery.data.contactPhone,
        verificationDocumentsText: myRequestQuery.data.verificationDocuments.join('\n'),
      })
    } else if (user?.phone) {
      reset({
        businessName: '',
        contactPhone: user.phone,
        verificationDocumentsText: '',
      })
    }
  }, [myRequestQuery.data, user?.phone, reset])

  if (user?.role === 'OWNER' || user?.role === 'OWNER_STAFF') {
    return (
      <PageContainer className="become-owner-page">
        <header className="customer-page-header">
          <div>
            <p className="page-eyebrow">Dành cho Chủ sân</p>
            <h1>Trở thành chủ sân</h1>
            <p>Tài khoản của bạn hiện tại đã có quyền Quản lý sân bóng.</p>
          </div>
          <StatusBadge status="ACTIVE" label="Đã là Chủ sân" />
        </header>

        <section className="profile-form-card">
          <div style={{ marginBottom: '1.5rem' }}>
            <h2>Quản lý cơ sở của bạn</h2>
            <p>
              Bạn đã có thể đăng ký sân bóng, thiết lập khung giờ và bảng giá, cũng như tiếp nhận lượt đặt sân từ khách hàng.
            </p>
          </div>
          <div>
            <Link className="button" to="/owner">
              Đến trang quản lý sân
            </Link>
          </div>
        </section>
      </PageContainer>
    )
  }

  if (user?.role === 'ADMIN') {
    return (
      <PageContainer className="become-owner-page">
        <header className="customer-page-header">
          <div>
            <p className="page-eyebrow">Quản trị viên</p>
            <h1>Trở thành chủ sân</h1>
            <p>Bạn đang đăng nhập bằng tài khoản Quản trị viên hệ thống.</p>
          </div>
          <StatusBadge status="ACTIVE" label="Quản trị viên" />
        </header>

        <section className="profile-form-card">
          <div style={{ marginBottom: '1.5rem' }}>
            <h2>Bảng điều khiển Admin</h2>
            <p>
              Với vai trò Admin, bạn có quyền xem và phê duyệt các yêu cầu đăng ký làm chủ sân từ khách hàng.
            </p>
          </div>
          <div>
            <Link className="button" to="/admin/owner-requests">
              Xem danh sách yêu cầu
            </Link>
          </div>
        </section>
      </PageContainer>
    )
  }

  if (myRequestQuery.isPending) {
    return (
      <PageContainer className="become-owner-page">
        <LoadingSpinner label="Đang tải thông tin yêu cầu chủ sân..." size="large" />
      </PageContainer>
    )
  }

  if (myRequestQuery.isError) {
    return (
      <PageContainer className="become-owner-page">
        <ErrorMessage
          message={
            myRequestQuery.error instanceof Error
              ? myRequestQuery.error.message
              : 'Không thể tải thông tin yêu cầu đăng ký chủ sân.'
          }
          onRetry={() => void myRequestQuery.refetch()}
        />
      </PageContainer>
    )
  }

  const myRequest = myRequestQuery.data

  const onSubmit = handleSubmit(async (values) => {
    setSubmissionError(null)
    try {
      const payload = toCreateOwnerRequestPayload(values)
      await createMutation.mutateAsync(payload)
      setIsResubmitting(false)
    } catch (error) {
      if (error instanceof ApiError) {
        if (error.validationErrors) {
          for (const [field, message] of Object.entries(error.validationErrors)) {
            if (field === 'businessName' || field === 'contactPhone') {
              setError(field, { type: 'server', message })
            } else if (field === 'verificationDocuments') {
              setError('verificationDocumentsText', { type: 'server', message })
            }
          }
        }
        if (error.code === 'OWNER_REQUEST_PENDING_EXISTS') {
          setSubmissionError('Bạn hiện đã có một yêu cầu đăng ký đang chờ xử lý.')
          return
        }
      }

      setSubmissionError(
        error instanceof Error
          ? error.message
          : 'Không thể gửi yêu cầu đăng ký chủ sân vào lúc này.',
      )
    }
  })

  const handleCancelRequest = async () => {
    setSubmissionError(null)
    try {
      await cancelMutation.mutateAsync()
      setShowCancelDialog(false)
    } catch (error) {
      setSubmissionError(
        error instanceof Error
          ? error.message
          : 'Không thể hủy yêu cầu đăng ký lúc này.',
      )
    }
  }

  return (
    <PageContainer className="become-owner-page">
      <header className="customer-page-header">
        <div>
          <p className="page-eyebrow">Đăng ký làm đối tác</p>
          <h1>Trở thành chủ sân</h1>
          <p>Đăng ký cơ sở kinh doanh của bạn để quản lý lịch đặt sân và tiếp cận hàng nghìn khách hàng.</p>
        </div>
        {myRequest && (
          <StatusBadge
            status={myRequest.status}
            label={statusLabels[myRequest.status]}
          />
        )}
      </header>

      {submissionError && (
        <div style={{ marginBottom: '1.5rem' }}>
          <ErrorMessage title="Có lỗi xảy ra" message={submissionError} />
        </div>
      )}

      {/* Render request details if PENDING */}
      {myRequest?.status === 'PENDING' && (
        <section className="profile-form-card" aria-label="Yêu cầu đang chờ duyệt">
          <div style={{ marginBottom: '1.5rem' }}>
            <h2 style={{ display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
              Yêu cầu của bạn đang chờ phê duyệt
            </h2>
            <p>
              Hồ sơ đăng ký của bạn đã được tiếp nhận và đang được Ban quản trị hệ thống kiểm tra. Chúng tôi sẽ phản hồi trong thời gian sớm nhất.
            </p>
          </div>

          <div style={{ display: 'grid', gap: '1rem', marginBottom: '1.5rem' }}>
            <div>
              <strong>Tên cơ sở kinh doanh:</strong>
              <p>{myRequest.businessName}</p>
            </div>
            <div>
              <strong>Số điện thoại liên hệ:</strong>
              <p>{myRequest.contactPhone}</p>
            </div>
            <div>
              <strong>Giấy tờ minh chứng ({myRequest.verificationDocuments.length}):</strong>
              <ul style={{ paddingLeft: '1.25rem', marginTop: '0.25rem' }}>
                {myRequest.verificationDocuments.map((docUrl, idx) => (
                  <li key={`${docUrl}-${idx}`}>
                    {isSafeUrl(docUrl) ? (
                      <a href={docUrl} target="_blank" rel="noreferrer">
                        {docUrl}
                      </a>
                    ) : (
                      <span>{docUrl}</span>
                    )}
                  </li>
                ))}
              </ul>
            </div>
            <div>
              <strong>Ngày gửi yêu cầu:</strong>
              <p>{new Intl.DateTimeFormat('vi-VN', { dateStyle: 'medium', timeStyle: 'short' }).format(new Date(myRequest.createdAt))}</p>
            </div>
          </div>

          <div>
            <button
              className="button button--secondary"
              type="button"
              disabled={cancelMutation.isPending}
              onClick={() => setShowCancelDialog(true)}
            >
              Hủy yêu cầu đăng ký
            </button>
          </div>
        </section>
      )}

      {/* Render request details if APPROVED */}
      {myRequest?.status === 'APPROVED' && (
        <section className="profile-form-card" aria-label="Yêu cầu đã được phê duyệt">
          <div style={{ marginBottom: '1.5rem' }}>
            <h2>Yêu cầu đăng ký đã được phê duyệt!</h2>
            <p>
              Chúc mừng <strong>{myRequest.businessName}</strong>! Bạn đã trở thành Chủ sân trên hệ thống Football Booking.
            </p>
          </div>
          <div>
            <Link className="button" to="/owner">
              Đến trang quản lý sân bóng
            </Link>
          </div>
        </section>
      )}

      {/* Render request details if REJECTED and not resubmitting */}
      {myRequest?.status === 'REJECTED' && !isResubmitting && (
        <section className="profile-form-card" aria-label="Yêu cầu bị từ chối">
          <div style={{ marginBottom: '1.5rem' }}>
            <h2>Yêu cầu đăng ký bị từ chối</h2>
            <p>Rất tiếc, hồ sơ của bạn chưa đáp ứng đủ yêu cầu của hệ thống.</p>
          </div>

          <div
            style={{
              padding: '1rem',
              backgroundColor: 'rgba(239, 68, 68, 0.1)',
              borderLeft: '4px solid #ef4444',
              borderRadius: '4px',
              marginBottom: '1.5rem',
            }}
          >
            <strong>Lý do từ chối:</strong>
            <p style={{ marginTop: '0.25rem' }}>
              {myRequest.rejectionReason || 'Không có lý do cụ thể.'}
            </p>
          </div>

          <div>
            <button
              className="button"
              type="button"
              onClick={() => setIsResubmitting(true)}
            >
              Gửi lại yêu cầu đăng ký mới
            </button>
          </div>
        </section>
      )}

      {/* Render registration form when: no request exists, or CANCELLED, or user clicked resubmit on REJECTED */}
      {(!myRequest || myRequest.status === 'CANCELLED' || (myRequest.status === 'REJECTED' && isResubmitting)) && (
        <section className="profile-form-card" aria-labelledby="become-owner-form-title">
          <div>
            <h2 id="become-owner-form-title">Thông tin đăng ký chủ sân</h2>
            <p>Vui lòng điền đầy đủ các thông tin dưới đây để gửi Ban quản trị xem xét.</p>
          </div>

          <form className="auth-form" noValidate onSubmit={onSubmit}>
            <FormField
              label="Tên cơ sở kinh doanh / Tên sân"
              required
              placeholder="Ví dụ: Sân bóng đá Thống Nhất"
              description="Tên thương hiệu hoặc tên sân bóng bạn muốn đăng ký."
              error={errors.businessName?.message}
              {...register('businessName')}
            />

            <FormField
              label="Số điện thoại liên hệ"
              type="tel"
              required
              placeholder="Ví dụ: 0901234567 hoặc +84901234567"
              description="Số điện thoại chính để quản trị viên liên hệ xác minh."
              error={errors.contactPhone?.message}
              {...register('contactPhone')}
            />

            <div className="form-field">
              <label htmlFor="verificationDocumentsText">
                Đường dẫn giấy tờ / minh chứng <span aria-hidden="true"> *</span>
              </label>
              <textarea
                id="verificationDocumentsText"
                rows={4}
                placeholder={'https://example.com/giay-phep-kinh-doanh.pdf\nhttps://example.com/mat-bang-san.png'}
                aria-invalid={Boolean(errors.verificationDocumentsText)}
                {...register('verificationDocumentsText')}
              />
              <small>
                Nhập các URL HTTPS chứa ảnh/tài liệu xác minh (giấy phép kinh doanh, hợp đồng thuê sân...). Mỗi đường dẫn 1 dòng.
              </small>
              {errors.verificationDocumentsText && (
                <span className="form-field__error" role="alert">
                  {errors.verificationDocumentsText.message}
                </span>
              )}
            </div>

            <div className="profile-form-actions">
              {myRequest?.status === 'REJECTED' && isResubmitting && (
                <button
                  className="button button--secondary"
                  type="button"
                  onClick={() => setIsResubmitting(false)}
                >
                  Quay lại
                </button>
              )}
              <button
                className="button"
                type="submit"
                disabled={isSubmitting || createMutation.isPending}
              >
                {isSubmitting || createMutation.isPending
                  ? 'Đang gửi...'
                  : 'Gửi yêu cầu đăng ký'}
              </button>
            </div>
          </form>
        </section>
      )}

      {/* Confirm Dialog for canceling request */}
      <ConfirmDialog
        isOpen={showCancelDialog}
        title="Xác nhận hủy yêu cầu"
        message="Bạn có chắc chắn muốn hủy yêu cầu đăng ký làm chủ sân này không?"
        confirmLabel="Hủy yêu cầu"
        cancelLabel="Đóng"
        isDangerous
        isLoading={cancelMutation.isPending}
        onCancel={() => setShowCancelDialog(false)}
        onConfirm={() => void handleCancelRequest()}
      />
    </PageContainer>
  )
}
