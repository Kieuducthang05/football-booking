import { zodResolver } from '@hookform/resolvers/zod'
import { useEffect, useMemo, useState } from 'react'
import { useForm, type FieldPath } from 'react-hook-form'
import { Link } from 'react-router-dom'

import { ApiError } from '../../../api/apiError'
import { PageContainer } from '../../../components/layout'
import {
  ConfirmDialog,
  ErrorMessage,
  LoadingSpinner,
  StatusBadge,
} from '../../../components/ui'
import { useAuth } from '../../auth'
import { OwnerAddressStep } from '../components/OwnerAddressStep'
import { OwnerBusinessStep } from '../components/OwnerBusinessStep'
import { OwnerEvidenceStep } from '../components/OwnerEvidenceStep'
import { OwnerRequestReviewStep } from '../components/OwnerRequestReviewStep'
import { evidenceCategoryLabels } from '../components/ownerEvidenceLabels'
import {
  useCancelOwnerRequest,
  useCreateOwnerRequest,
  useDeleteOwnerEvidence,
  useMyOwnerRequest,
  useUploadOwnerEvidence,
} from '../hooks/useOwnerRequest'
import {
  createOwnerRequestSchema,
  toCreateOwnerRequestPayload,
  type CreateOwnerRequestFormValues,
} from '../ownerRequestSchemas'
import type {
  EvidenceCategory,
  OwnerEvidence,
  OwnerRequestResponse,
  OwnerRequestStatus,
} from '../types/ownerRequestTypes'

type RegistrationStep = 1 | 2 | 3 | 4

const registrationSteps: Array<{ id: RegistrationStep; label: string; shortLabel: string }> = [
  { id: 1, label: 'Thông tin cơ sở', shortLabel: 'Thông tin' },
  { id: 2, label: 'Địa chỉ và vị trí', shortLabel: 'Địa chỉ' },
  { id: 3, label: 'Tài liệu minh chứng', shortLabel: 'Minh chứng' },
  { id: 4, label: 'Kiểm tra và gửi', shortLabel: 'Xác nhận' },
]

const stepFields: Record<1 | 2, FieldPath<CreateOwnerRequestFormValues>[]> = {
  1: ['businessName', 'representativeName', 'contactPhone', 'contactEmail', 'businessDescription'],
  2: ['addressLine', 'ward', 'district', 'city', 'googleMapsUrl', 'locationNote'],
}

const statusLabels: Record<OwnerRequestStatus, string> = {
  PENDING: 'Đang chờ duyệt',
  APPROVED: 'Đã phê duyệt',
  REJECTED: 'Đã từ chối',
  CANCELLED: 'Đã hủy',
}

function isSafeHttpsUrl(value: string) {
  try {
    return new URL(value).protocol === 'https:'
  } catch {
    return false
  }
}

function formatDateTime(value: string) {
  return new Intl.DateTimeFormat('vi-VN', {
    dateStyle: 'medium',
    timeStyle: 'short',
  }).format(new Date(value))
}

function evidenceFromRequest(request: OwnerRequestResponse): OwnerEvidence[] {
  if (request.evidences?.length) {
    return request.evidences.filter((item) => item.sourceType === 'LINK')
  }

  return request.verificationDocuments
    .filter(isSafeHttpsUrl)
    .map((url, index) => ({
      sourceType: 'LINK' as const,
      category: 'OTHER' as const,
      title: `Tài liệu minh chứng ${index + 1}`,
      externalUrl: url,
      uploadState: 'UPLOADED' as const,
    }))
}

function OwnerRequestDetails({ request }: { request: OwnerRequestResponse }) {
  const fullAddress = [
    request.addressLine,
    request.ward,
    request.district,
    request.city,
  ].filter(Boolean).join(', ')
  const evidences: OwnerEvidence[] = request.evidences?.length
    ? request.evidences
    : request.verificationDocuments.map((url, index) => ({
        sourceType: 'LINK' as const,
        category: 'OTHER' as const,
        title: `Tài liệu minh chứng ${index + 1}`,
        externalUrl: url,
      }))

  return (
    <div className="owner-request-details">
      <dl className="owner-request-details__grid">
        <div><dt>Tên cơ sở</dt><dd>{request.businessName}</dd></div>
        <div><dt>Người đại diện</dt><dd>{request.representativeName || 'Chưa cung cấp'}</dd></div>
        <div><dt>Số điện thoại</dt><dd>{request.contactPhone}</dd></div>
        <div><dt>Email</dt><dd>{request.contactEmail || 'Chưa cung cấp'}</dd></div>
        {fullAddress && <div className="owner-request-details__full"><dt>Địa chỉ</dt><dd>{fullAddress}</dd></div>}
        <div><dt>Ngày gửi</dt><dd>{formatDateTime(request.createdAt)}</dd></div>
        <div><dt>Số minh chứng</dt><dd>{evidences.length} tài liệu</dd></div>
      </dl>

      {request.googleMapsUrl && isSafeHttpsUrl(request.googleMapsUrl) && (
        <a
          className="owner-request-details__map"
          href={request.googleMapsUrl}
          target="_blank"
          rel="noopener noreferrer"
        >
          Mở vị trí trên Google Maps
        </a>
      )}

      {evidences.length > 0 && (
        <ul className="owner-request-details__evidences">
          {evidences.map((item, index) => (
            <li key={`${item.id ?? item.externalUrl}-${index}`}>
              <div>
                <strong>{item.title || item.originalFileName || `Minh chứng ${index + 1}`}</strong>
                <span>{evidenceCategoryLabels[item.category]}</span>
              </div>
              {item.sourceType === 'LINK' && item.externalUrl && isSafeHttpsUrl(item.externalUrl) && (
                <a href={item.externalUrl} target="_blank" rel="noopener noreferrer">Mở tài liệu</a>
              )}
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}

export function BecomeOwnerPage() {
  const { user } = useAuth()
  const isCustomer = user?.role === 'CUSTOMER'
  const myRequestQuery = useMyOwnerRequest({ enabled: isCustomer })
  const createMutation = useCreateOwnerRequest()
  const cancelMutation = useCancelOwnerRequest()
  const uploadMutation = useUploadOwnerEvidence()
  const deleteEvidenceMutation = useDeleteOwnerEvidence()

  const [activeStep, setActiveStep] = useState<RegistrationStep>(1)
  const [showCancelDialog, setShowCancelDialog] = useState(false)
  const [submissionError, setSubmissionError] = useState<string | null>(null)
  const [evidenceError, setEvidenceError] = useState<string>()
  const [isResubmitting, setIsResubmitting] = useState(false)
  const [evidences, setEvidences] = useState<OwnerEvidence[]>([])
  const [confirmed, setConfirmed] = useState(false)

  const {
    formState: { errors, isSubmitting },
    handleSubmit,
    register,
    reset,
    setError,
    trigger,
    watch,
  } = useForm<CreateOwnerRequestFormValues>({
    resolver: zodResolver(createOwnerRequestSchema),
    mode: 'onTouched',
    defaultValues: {
      businessName: '',
      representativeName: user?.fullName ?? '',
      contactPhone: user?.phone ?? '',
      contactEmail: user?.email ?? '',
      businessDescription: '',
      addressLine: '',
      ward: '',
      district: '',
      city: '',
      googleMapsUrl: '',
      locationNote: '',
    },
  })

  const watchedValues = watch()
  const addressPreview = useMemo(
    () => [
      watchedValues.addressLine,
      watchedValues.ward,
      watchedValues.district,
      watchedValues.city,
    ].map((value) => value?.trim()).filter(Boolean).join(', '),
    [
      watchedValues.addressLine,
      watchedValues.ward,
      watchedValues.district,
      watchedValues.city,
    ],
  )

  useEffect(() => {
    const request = myRequestQuery.data
    reset({
      businessName: request?.businessName ?? '',
      representativeName: request?.representativeName ?? user?.fullName ?? '',
      contactPhone: request?.contactPhone ?? user?.phone ?? '',
      contactEmail: request?.contactEmail ?? user?.email ?? '',
      businessDescription: request?.businessDescription ?? '',
      addressLine: request?.addressLine ?? '',
      ward: request?.ward ?? '',
      district: request?.district ?? '',
      city: request?.city ?? '',
      googleMapsUrl: request?.googleMapsUrl ?? '',
      locationNote: request?.locationNote ?? '',
    })
    setEvidences(request ? evidenceFromRequest(request) : [])
  }, [myRequestQuery.data, reset, user?.email, user?.fullName, user?.phone])

  if (user?.role === 'OWNER' || user?.role === 'OWNER_STAFF') {
    return (
      <PageContainer className="become-owner-page">
        <header className="customer-page-header">
          <div>
            <p className="page-eyebrow">Khu vực chủ sân</p>
            <h1>Quản lý cơ sở của bạn</h1>
            <p>Tài khoản của bạn đã có quyền quản lý sân bóng.</p>
          </div>
          <StatusBadge status="ACTIVE" label="Đã là chủ sân" />
        </header>
        <section className="owner-status-card owner-status-card--success">
          <div>
            <h2>Bắt đầu quản lý sân bóng</h2>
            <p>Thiết lập sân, khung giờ, bảng giá và tiếp nhận lượt đặt sân từ khách hàng.</p>
          </div>
          <Link className="button" to="/owner">Đến trang quản lý sân</Link>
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
            <h1>Yêu cầu đăng ký chủ sân</h1>
            <p>Xem và xét duyệt hồ sơ đăng ký của khách hàng.</p>
          </div>
          <StatusBadge status="ACTIVE" label="Quản trị viên" />
        </header>
        <section className="owner-status-card">
          <div>
            <h2>Danh sách hồ sơ chờ xử lý</h2>
            <p>Kiểm tra thông tin cơ sở, vị trí và tài liệu minh chứng trước khi xét duyệt.</p>
          </div>
          <Link className="button" to="/admin/owner-requests">Xem danh sách yêu cầu</Link>
        </section>
      </PageContainer>
    )
  }

  if (myRequestQuery.isPending) {
    return (
      <PageContainer className="become-owner-page">
        <LoadingSpinner label="Đang tải hồ sơ đăng ký chủ sân..." size="large" />
      </PageContainer>
    )
  }

  if (myRequestQuery.isError) {
    return (
      <PageContainer className="become-owner-page">
        <ErrorMessage
          message={myRequestQuery.error instanceof Error
            ? myRequestQuery.error.message
            : 'Không thể tải hồ sơ đăng ký chủ sân.'}
          onRetry={() => void myRequestQuery.refetch()}
        />
      </PageContainer>
    )
  }

  const myRequest = myRequestQuery.data
  const shouldShowForm = !myRequest
    || myRequest.status === 'CANCELLED'
    || (myRequest.status === 'REJECTED' && isResubmitting)

  const uploadEvidence = async (
    file: File,
    category: EvidenceCategory,
    title?: string,
  ) => {
    setEvidenceError(undefined)
    const result = await uploadMutation.mutateAsync({ file, category, title })
    return {
      id: result.id,
      fileId: result.id,
      sourceType: 'FILE' as const,
      category: result.category,
      title: result.title,
      originalFileName: result.originalFileName,
      contentType: result.contentType,
      fileSize: result.fileSize,
      status: result.status,
      uploadState: 'UPLOADED' as const,
    }
  }

  const removeEvidence = async (item: OwnerEvidence) => {
    setEvidenceError(undefined)
    try {
      if (item.sourceType === 'FILE' && item.id) {
        await deleteEvidenceMutation.mutateAsync(item.id)
      }
      setEvidences((current) => current.filter((candidate) => candidate !== item))
    } catch (error) {
      setEvidenceError(error instanceof Error
        ? error.message
        : 'Không thể xóa minh chứng. Vui lòng thử lại.')
    }
  }

  const goNext = async () => {
    setSubmissionError(null)
    if (activeStep === 1 || activeStep === 2) {
      const valid = await trigger(stepFields[activeStep], { shouldFocus: true })
      if (!valid) return
    }
    if (activeStep === 3) {
      if (uploadMutation.isPending) {
        setEvidenceError('Vui lòng chờ tệp đang tải lên hoàn tất.')
        return
      }
      if (evidences.length === 0) {
        setEvidenceError('Vui lòng thêm ít nhất một tài liệu minh chứng.')
        return
      }
      setEvidenceError(undefined)
    }
    setActiveStep((activeStep + 1) as RegistrationStep)
  }

  const onSubmit = handleSubmit(async (values) => {
    setSubmissionError(null)
    if (!confirmed) {
      setSubmissionError('Vui lòng xác nhận thông tin trước khi gửi hồ sơ.')
      return
    }
    if (uploadMutation.isPending || evidences.some((item) => item.uploadState !== 'UPLOADED')) {
      setSubmissionError('Vui lòng hoàn tất việc tải minh chứng trước khi gửi hồ sơ.')
      return
    }
    if (evidences.length === 0) {
      setSubmissionError('Hồ sơ cần có ít nhất một tài liệu minh chứng.')
      setActiveStep(3)
      return
    }

    try {
      await createMutation.mutateAsync(toCreateOwnerRequestPayload(values, evidences))
      setIsResubmitting(false)
    } catch (error) {
      if (error instanceof ApiError) {
        const formFields = new Set<keyof CreateOwnerRequestFormValues>([
          'businessName',
          'representativeName',
          'contactPhone',
          'contactEmail',
          'businessDescription',
          'addressLine',
          'ward',
          'district',
          'city',
          'googleMapsUrl',
          'locationNote',
        ])
        for (const [field, message] of Object.entries(error.validationErrors ?? {})) {
          if (formFields.has(field as keyof CreateOwnerRequestFormValues)) {
            setError(field as keyof CreateOwnerRequestFormValues, { type: 'server', message })
          }
        }
        if (error.code === 'OWNER_REQUEST_PENDING_EXISTS') {
          setSubmissionError('Bạn đã có một hồ sơ đang chờ xét duyệt.')
          return
        }
      }
      setSubmissionError(error instanceof Error
        ? error.message
        : 'Không thể gửi hồ sơ vào lúc này. Vui lòng thử lại.')
    }
  })

  const handleCancelRequest = async () => {
    setSubmissionError(null)
    try {
      await cancelMutation.mutateAsync()
      setShowCancelDialog(false)
    } catch (error) {
      setSubmissionError(error instanceof Error
        ? error.message
        : 'Không thể hủy hồ sơ vào lúc này.')
    }
  }

  const startResubmission = () => {
    setActiveStep(1)
    setConfirmed(false)
    setSubmissionError(null)
    setIsResubmitting(true)
  }

  return (
    <PageContainer className="become-owner-page">
      <header className="customer-page-header owner-registration-header">
        <div>
          <p className="page-eyebrow">Đăng ký đối tác sân bóng</p>
          <h1>Trở thành chủ sân</h1>
          <p>Hoàn tất hồ sơ để đưa sân bóng của bạn đến gần hơn với người chơi.</p>
        </div>
        {myRequest && (
          <StatusBadge status={myRequest.status} label={statusLabels[myRequest.status]} />
        )}
      </header>

      {submissionError && (
        <div className="owner-registration-alert">
          <ErrorMessage title="Chưa thể hoàn tất" message={submissionError} />
        </div>
      )}

      {myRequest?.status === 'PENDING' && (
        <section className="owner-status-card owner-status-card--pending" aria-label="Hồ sơ đang chờ duyệt">
          <div className="owner-status-card__heading">
            <span className="owner-status-card__icon" aria-hidden="true">✓</span>
            <div>
              <h2>Hồ sơ đã được gửi thành công</h2>
              <p>Quản trị viên đang kiểm tra thông tin. Bạn sẽ nhận được thông báo khi có kết quả.</p>
            </div>
          </div>
          <OwnerRequestDetails request={myRequest} />
          <div className="owner-status-card__actions">
            <button
              className="button button--secondary"
              type="button"
              disabled={cancelMutation.isPending}
              onClick={() => setShowCancelDialog(true)}
            >
              Hủy hồ sơ đăng ký
            </button>
          </div>
        </section>
      )}

      {myRequest?.status === 'APPROVED' && (
        <section className="owner-status-card owner-status-card--success" aria-label="Hồ sơ đã được phê duyệt">
          <div className="owner-status-card__heading">
            <span className="owner-status-card__icon" aria-hidden="true">✓</span>
            <div>
              <h2>Hồ sơ đã được phê duyệt</h2>
              <p>Chúc mừng <strong>{myRequest.businessName}</strong> đã trở thành đối tác của Football Booking.</p>
            </div>
          </div>
          <Link className="button" to="/owner">Đến trang quản lý sân</Link>
        </section>
      )}

      {myRequest?.status === 'REJECTED' && !isResubmitting && (
        <section className="owner-status-card owner-status-card--rejected" aria-label="Hồ sơ bị từ chối">
          <div className="owner-status-card__heading">
            <span className="owner-status-card__icon" aria-hidden="true">!</span>
            <div>
              <h2>Hồ sơ cần được cập nhật</h2>
              <p>Hãy xem lý do bên dưới, điều chỉnh thông tin và gửi lại hồ sơ.</p>
            </div>
          </div>
          <div className="owner-rejection-reason">
            <span>Lý do từ chối</span>
            <strong>{myRequest.rejectionReason || 'Quản trị viên chưa cung cấp lý do cụ thể.'}</strong>
          </div>
          <OwnerRequestDetails request={myRequest} />
          <button className="button" type="button" onClick={startResubmission}>
            Cập nhật và gửi lại hồ sơ
          </button>
        </section>
      )}

      {shouldShowForm && (
        <section className="owner-registration-card" aria-labelledby="become-owner-form-title">
          <div className="owner-registration-card__intro">
            <div>
              <h2 id="become-owner-form-title">Hồ sơ đăng ký chủ sân</h2>
              <p>Các trường có dấu <span aria-hidden="true">*</span> là bắt buộc.</p>
            </div>
            <span>Bước {activeStep}/4</span>
          </div>

          <ol className="owner-registration-progress" aria-label="Tiến trình đăng ký">
            {registrationSteps.map((step) => {
              const isCurrent = activeStep === step.id
              const isCompleted = activeStep > step.id
              return (
                <li
                  key={step.id}
                  className={`${isCurrent ? 'is-current' : ''}${isCompleted ? ' is-completed' : ''}`}
                  aria-current={isCurrent ? 'step' : undefined}
                >
                  <button
                    type="button"
                    disabled={!isCompleted}
                    aria-label={`${step.label}${isCompleted ? ', đã hoàn thành' : ''}`}
                    onClick={() => isCompleted && setActiveStep(step.id)}
                  >
                    <span>{isCompleted ? '✓' : step.id}</span>
                    <strong>{step.shortLabel}</strong>
                  </button>
                </li>
              )
            })}
          </ol>

          <form noValidate onSubmit={onSubmit}>
            {activeStep === 1 && <OwnerBusinessStep register={register} errors={errors} />}
            {activeStep === 2 && (
              <OwnerAddressStep
                register={register}
                errors={errors}
                addressPreview={addressPreview}
                googleMapsUrl={watchedValues.googleMapsUrl}
              />
            )}
            {activeStep === 3 && (
              <OwnerEvidenceStep
                items={evidences}
                deletingId={deleteEvidenceMutation.variables}
                uploading={uploadMutation.isPending}
                error={evidenceError}
                onChange={(items) => {
                  setEvidenceError(undefined)
                  setEvidences(items)
                }}
                onRemove={(item) => void removeEvidence(item)}
                onUpload={uploadEvidence}
              />
            )}
            {activeStep === 4 && (
              <OwnerRequestReviewStep
                values={watchedValues}
                evidences={evidences}
                confirmed={confirmed}
                onConfirmed={setConfirmed}
                onEditStep={(step) => setActiveStep(step as RegistrationStep)}
              />
            )}

            <div className="owner-registration-actions">
              <div>
                {myRequest?.status === 'REJECTED' && isResubmitting && activeStep === 1 && (
                  <button
                    className="button button--secondary"
                    type="button"
                    onClick={() => setIsResubmitting(false)}
                  >
                    Hủy chỉnh sửa
                  </button>
                )}
              </div>
              <div>
                {activeStep > 1 && (
                  <button
                    className="button button--secondary"
                    type="button"
                    onClick={() => setActiveStep((activeStep - 1) as RegistrationStep)}
                  >
                    Quay lại
                  </button>
                )}
                {activeStep < 4 ? (
                  <button className="button" type="button" onClick={() => void goNext()}>
                    Tiếp tục
                  </button>
                ) : (
                  <button
                    className="button"
                    type="submit"
                    disabled={!confirmed || isSubmitting || createMutation.isPending || uploadMutation.isPending}
                  >
                    {isSubmitting || createMutation.isPending
                      ? 'Đang gửi hồ sơ...'
                      : 'Gửi yêu cầu xét duyệt'}
                  </button>
                )}
              </div>
            </div>
          </form>
        </section>
      )}

      <ConfirmDialog
        isOpen={showCancelDialog}
        title="Xác nhận hủy hồ sơ"
        message="Bạn có chắc chắn muốn hủy hồ sơ đăng ký chủ sân đang chờ xét duyệt không?"
        confirmLabel="Hủy hồ sơ"
        cancelLabel="Giữ lại"
        isDangerous
        isLoading={cancelMutation.isPending}
        onCancel={() => setShowCancelDialog(false)}
        onConfirm={() => void handleCancelRequest()}
      />
    </PageContainer>
  )
}
