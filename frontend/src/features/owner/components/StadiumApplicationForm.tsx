import { zodResolver } from '@hookform/resolvers/zod'
import { useMemo, useState } from 'react'
import { useForm } from 'react-hook-form'

import { ApiError } from '../../../api/apiError'
import { ErrorMessage } from '../../../components/ui'
import { useAuth } from '../../auth/useAuth'
import { OwnerAddressStep } from '../../owner-request/components/OwnerAddressStep'
import { OwnerBusinessStep } from '../../owner-request/components/OwnerBusinessStep'
import { OwnerEvidenceStep } from '../../owner-request/components/OwnerEvidenceStep'
import {
  useDeleteOwnerEvidence,
  useUploadOwnerEvidence,
} from '../../owner-request/hooks/useOwnerRequest'
import {
  createOwnerRequestSchema,
  toCreateOwnerRequestPayload,
  type CreateOwnerRequestFormValues,
} from '../../owner-request/ownerRequestSchemas'
import type {
  EvidenceCategory,
  OwnerEvidence,
} from '../../owner-request/types/ownerRequestTypes'
import type { CreateOwnerStadiumRequest } from '../types/ownerStadium'

const formFields = new Set<keyof CreateOwnerRequestFormValues>([
  'businessName',
  'representativeName',
  'contactPhone',
  'contactEmail',
  'businessDescription',
  'addressLine',
  'ward',
  'city',
  'googleMapsUrl',
  'locationNote',
])

interface StadiumApplicationFormProps {
  onSubmit: (payload: CreateOwnerStadiumRequest) => Promise<void>
  onCancel: () => void
}

export function StadiumApplicationForm({
  onSubmit,
  onCancel,
}: StadiumApplicationFormProps) {
  const { user } = useAuth()
  const uploadMutation = useUploadOwnerEvidence()
  const deleteMutation = useDeleteOwnerEvidence()
  const [evidences, setEvidences] = useState<OwnerEvidence[]>([])
  const [evidenceError, setEvidenceError] = useState<string>()
  const [submissionError, setSubmissionError] = useState<string>()
  const [confirmed, setConfirmed] = useState(false)
  const {
    formState: { errors, isSubmitting },
    handleSubmit,
    register,
    setError,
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
      city: '',
      googleMapsUrl: '',
      locationNote: '',
    },
  })
  const values = watch()
  const addressPreview = useMemo(
    () => [values.addressLine, values.ward, values.city]
      .map((value) => value?.trim())
      .filter(Boolean)
      .join(', '),
    [values.addressLine, values.ward, values.city],
  )

  const uploadEvidence = async (
    file: File,
    category: EvidenceCategory,
    title?: string,
  ): Promise<OwnerEvidence> => {
    setEvidenceError(undefined)
    const result = await uploadMutation.mutateAsync({ file, category, title })
    return {
      id: result.id,
      fileId: result.id,
      sourceType: 'FILE',
      category: result.category,
      title: result.title,
      originalFileName: result.originalFileName,
      contentType: result.contentType,
      fileSize: result.fileSize,
      status: result.status,
      uploadState: 'UPLOADED',
    }
  }

  const removeEvidence = async (item: OwnerEvidence) => {
    setEvidenceError(undefined)
    try {
      if (item.sourceType === 'FILE' && item.id) {
        await deleteMutation.mutateAsync(item.id)
      }
      setEvidences((current) => current.filter((candidate) => candidate !== item))
    } catch (error) {
      setEvidenceError(error instanceof Error
        ? error.message
        : 'Không thể xóa minh chứng. Vui lòng thử lại.')
    }
  }

  const submit = handleSubmit(async (formValues) => {
    setSubmissionError(undefined)
    if (uploadMutation.isPending) {
      setSubmissionError('Vui lòng chờ tệp đang tải lên hoàn tất.')
      return
    }
    if (evidences.length === 0) {
      setEvidenceError('Vui lòng thêm ít nhất một tài liệu minh chứng.')
      return
    }
    if (!confirmed) {
      setSubmissionError('Vui lòng xác nhận thông tin trước khi gửi xét duyệt.')
      return
    }
    try {
      await onSubmit(toCreateOwnerRequestPayload(formValues, evidences))
    } catch (error) {
      if (error instanceof ApiError) {
        for (const [field, message] of Object.entries(error.validationErrors ?? {})) {
          if (formFields.has(field as keyof CreateOwnerRequestFormValues)) {
            setError(field as keyof CreateOwnerRequestFormValues, {
              type: 'server',
              message,
            })
          }
        }
      }
      setSubmissionError(error instanceof Error
        ? error.message
        : 'Không thể gửi địa điểm để xét duyệt.')
    }
  })

  return (
    <form className="owner-entity-form" noValidate onSubmit={submit}>
      {submissionError && (
        <ErrorMessage title="Chưa thể gửi hồ sơ địa điểm" message={submissionError} />
      )}

      <OwnerBusinessStep register={register} errors={errors} />
      <OwnerAddressStep
        register={register}
        errors={errors}
        addressPreview={addressPreview}
        googleMapsUrl={values.googleMapsUrl}
      />
      <OwnerEvidenceStep
        items={evidences}
        deletingId={deleteMutation.variables}
        uploading={uploadMutation.isPending}
        error={evidenceError}
        onChange={(items) => {
          setEvidenceError(undefined)
          setEvidences(items)
        }}
        onRemove={(item) => void removeEvidence(item)}
        onUpload={uploadEvidence}
      />

      <label className="owner-confirmation">
        <input
          type="checkbox"
          checked={confirmed}
          onChange={(event) => setConfirmed(event.target.checked)}
        />
        <span>
          <strong>Tôi xác nhận thông tin trên là chính xác.</strong>
          <small>Địa điểm chỉ hoạt động sau khi được quản trị viên phê duyệt.</small>
        </span>
      </label>

      <div className="owner-form-actions">
        <button
          className="button button--secondary"
          type="button"
          disabled={isSubmitting}
          onClick={onCancel}
        >
          Hủy
        </button>
        <button
          className="button"
          type="submit"
          disabled={isSubmitting || uploadMutation.isPending || !confirmed}
        >
          {isSubmitting ? 'Đang gửi...' : 'Gửi địa điểm để xét duyệt'}
        </button>
      </div>
    </form>
  )
}
