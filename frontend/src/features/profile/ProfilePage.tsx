import { zodResolver } from '@hookform/resolvers/zod'
import { useEffect, useRef, useState, type ChangeEvent } from 'react'
import { useForm } from 'react-hook-form'
import { Link } from 'react-router-dom'

import { ApiError } from '../../api/apiError'
import { resolveApiAssetUrl } from '../../api/assetUrl'
import { PageContainer } from '../../components/layout'
import {
  ErrorMessage,
  FormField,
  LoadingSpinner,
  Modal,
  StatusBadge,
} from '../../components/ui'
import { useAuth, type UserRole } from '../auth'
import { profileSchema, type ProfileFormValues } from './profileSchemas'
import { deleteTemporaryAvatar, uploadAvatar } from './profileApi'
import type { Profile } from './types'
import { useProfile, useUpdateProfile } from './useProfile'

const roleLabels: Record<UserRole, string> = {
  CUSTOMER: 'Khách hàng',
  OWNER: 'Chủ sân',
  OWNER_STAFF: 'Nhân viên sân',
  ADMIN: 'Quản trị viên',
}

const MAX_AVATAR_SIZE = 5 * 1024 * 1024
const ALLOWED_AVATAR_TYPES = new Set(['image/jpeg', 'image/png', 'image/webp'])

function getInitials(fullName: string) {
  return fullName
    .split(/\s+/)
    .filter(Boolean)
    .slice(-2)
    .map((part) => part[0]?.toUpperCase())
    .join('')
}

export function ProfilePage() {
  const profileQuery = useProfile()

  if (profileQuery.isPending) {
    return (
      <PageContainer className="profile-page">
        <LoadingSpinner label="Đang tải hồ sơ..." size="large" />
      </PageContainer>
    )
  }

  if (profileQuery.isError || !profileQuery.data) {
    const message = profileQuery.error instanceof Error
      ? profileQuery.error.message
      : 'Không thể tải hồ sơ của bạn.'
    return (
      <PageContainer className="profile-page">
        <ErrorMessage message={message} onRetry={() => void profileQuery.refetch()} />
      </PageContainer>
    )
  }

  return <ProfileForm key={profileQuery.data.id} profile={profileQuery.data} />
}

function ProfileForm({ profile }: { profile: Profile }) {
  const updateMutation = useUpdateProfile()
  const { syncUser } = useAuth()
  const [submissionError, setSubmissionError] = useState<string | null>(null)
  const [isSaved, setIsSaved] = useState(false)
  const [isAvatarActionsOpen, setIsAvatarActionsOpen] = useState(false)
  const [isAvatarViewOpen, setIsAvatarViewOpen] = useState(false)
  const [selectedAvatar, setSelectedAvatar] = useState<File | null>(null)
  const [avatarPreviewUrl, setAvatarPreviewUrl] = useState<string | null>(null)
  const [avatarFileError, setAvatarFileError] = useState<string | null>(null)
  const [avatarUpdateError, setAvatarUpdateError] = useState<string | null>(null)
  const [isAvatarSaved, setIsAvatarSaved] = useState(false)
  const avatarInputRef = useRef<HTMLInputElement>(null)
  const {
    formState: { defaultValues, errors, isDirty, isSubmitting },
    handleSubmit,
    register,
    reset,
    setError,
  } = useForm<ProfileFormValues>({
    resolver: zodResolver(profileSchema),
    defaultValues: {
      fullName: profile.fullName,
      phone: profile.phone ?? '',
    },
  })

  useEffect(() => {
    const phone = profile.phone ?? ''
    if (!isDirty && (defaultValues?.fullName !== profile.fullName || defaultValues.phone !== phone)) {
      reset({ fullName: profile.fullName, phone })
    }
  }, [defaultValues, isDirty, profile.fullName, profile.phone, reset])

  useEffect(() => {
    if (!selectedAvatar) {
      setAvatarPreviewUrl(null)
      return
    }
    const objectUrl = URL.createObjectURL(selectedAvatar)
    setAvatarPreviewUrl(objectUrl)
    return () => URL.revokeObjectURL(objectUrl)
  }, [selectedAvatar])

  const displayedAvatarUrl = profile.avatarUrl ? resolveApiAssetUrl(profile.avatarUrl) : null

  const handleAvatarSelection = (event: ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0] ?? null
    event.target.value = ''
    setAvatarFileError(null)
    setAvatarUpdateError(null)
    setIsAvatarSaved(false)

    if (!file) return
    if (!ALLOWED_AVATAR_TYPES.has(file.type)) {
      setAvatarFileError('Chỉ hỗ trợ ảnh JPG, PNG hoặc WEBP.')
      setIsAvatarActionsOpen(true)
      return
    }
    if (file.size > MAX_AVATAR_SIZE) {
      setAvatarFileError('Ảnh đại diện không được vượt quá 5 MB.')
      setIsAvatarActionsOpen(true)
      return
    }
    setIsAvatarActionsOpen(false)
    setSelectedAvatar(file)
  }

  const saveSelectedAvatar = async () => {
    if (!selectedAvatar) return

    setAvatarUpdateError(null)
    let uploadedAvatarId: number | undefined
    try {
      uploadedAvatarId = (await uploadAvatar(selectedAvatar)).id
      const updatedProfile = await updateMutation.mutateAsync({
        fullName: profile.fullName,
        phone: profile.phone,
        avatarUrl: profile.avatarUrl,
        avatarFileId: uploadedAvatarId,
      })
      setSelectedAvatar(null)
      syncUser?.(updatedProfile)
      setIsAvatarSaved(true)
    } catch (error) {
      if (uploadedAvatarId) {
        void deleteTemporaryAvatar(uploadedAvatarId).catch(() => undefined)
      }
      setAvatarUpdateError(error instanceof Error
        ? error.message
        : 'Không thể đổi ảnh đại diện vào lúc này.')
    }
  }

  const onSubmit = handleSubmit(async (values) => {
    setSubmissionError(null)
    setIsSaved(false)

    try {
      const updatedProfile = await updateMutation.mutateAsync({
        fullName: values.fullName.trim(),
        phone: values.phone.trim() || null,
        avatarUrl: profile.avatarUrl,
      })
      reset({
        fullName: updatedProfile.fullName,
        phone: updatedProfile.phone ?? '',
      })
      syncUser?.(updatedProfile)
      setIsSaved(true)
    } catch (error) {
      if (error instanceof ApiError) {
        for (const [field, message] of Object.entries(error.validationErrors ?? {})) {
          if (field === 'fullName' || field === 'phone') {
            setError(field, { type: 'server', message })
          }
        }

        if (error.code === 'PHONE_ALREADY_EXISTS') {
          setError('phone', {
            type: 'server',
            message: 'Số điện thoại này đã được sử dụng bởi tài khoản khác.',
          })
        }
      }

      setSubmissionError(error instanceof ApiError && error.code === 'PHONE_ALREADY_EXISTS'
        ? 'Vui lòng sử dụng số điện thoại khác.'
        : error instanceof Error
          ? error.message
          : 'Không thể cập nhật hồ sơ vào lúc này.')
    }
  })

  return (
    <PageContainer className="profile-page">
      <header className="customer-page-header">
        <div>
          <p className="page-eyebrow">Tài khoản cá nhân</p>
          <h1>Hồ sơ của tôi</h1>
          <p>Cập nhật thông tin dùng cho tài khoản và các booking của bạn.</p>
        </div>
        <StatusBadge
          status={profile.status}
          label={profile.status === 'ACTIVE' ? 'Đang hoạt động' : profile.status}
        />
      </header>

      <div className="profile-layout">
        <aside className="profile-summary" aria-label="Thông tin tài khoản">
          <button
            className="profile-avatar"
            type="button"
            aria-label="Mở tùy chọn ảnh đại diện"
            onClick={() => {
              setAvatarFileError(null)
              setIsAvatarActionsOpen(true)
            }}
          >
            {displayedAvatarUrl
              ? <img src={displayedAvatarUrl} alt={`Ảnh đại diện của ${profile.fullName}`} />
              : <span aria-hidden="true">{getInitials(profile.fullName)}</span>}
            <span className="profile-avatar__hint" aria-hidden="true">Thay đổi</span>
          </button>
          <input
            ref={avatarInputRef}
            className="profile-avatar__input"
            type="file"
            accept="image/jpeg,image/png,image/webp"
            aria-label="Chọn ảnh đại diện từ thiết bị"
            onChange={handleAvatarSelection}
          />
          <h2>{profile.fullName}</h2>
          <p>{profile.email}</p>
          <dl>
            <div><dt>Vai trò</dt><dd>{roleLabels[profile.role]}</dd></div>
            <div>
              <dt>Ngày tham gia</dt>
              <dd>{new Intl.DateTimeFormat('vi-VN').format(new Date(profile.createdAt))}</dd>
            </div>
          </dl>
          <Link className="button button--secondary" to="/account/password">
            Đổi mật khẩu
          </Link>
          {profile.role === 'CUSTOMER' && (
            <Link className="button" to="/stadium-application" style={{ marginTop: '0.5rem' }}>
              Đăng ký địa điểm sân bóng
            </Link>
          )}
        </aside>

        <section className="profile-form-card" aria-labelledby="profile-form-title">
          <div>
            <h2 id="profile-form-title">Thông tin hồ sơ</h2>
            <p>Email được quản lý bởi tài khoản và không thể thay đổi tại đây.</p>
          </div>

          {submissionError && (
            <ErrorMessage title="Cập nhật chưa thành công" message={submissionError} />
          )}
          {isSaved && (
            <div className="auth-success" role="status">Hồ sơ đã được cập nhật.</div>
          )}
          {isAvatarSaved && (
            <div className="auth-success" role="status">Ảnh đại diện đã được cập nhật.</div>
          )}

          <form className="auth-form" noValidate onSubmit={onSubmit}>
            <FormField label="Email" name="email" type="email" value={profile.email} disabled />
            <FormField
              label="Họ và tên"
              autoComplete="name"
              required
              error={errors.fullName?.message}
              {...register('fullName')}
            />
            <FormField
              label="Số điện thoại"
              type="tel"
              autoComplete="tel"
              description="Có thể nhập 090… hoặc định dạng quốc tế +84…"
              error={errors.phone?.message}
              {...register('phone')}
            />
            <div className="profile-form-actions">
              <button
                className="button button--secondary"
                type="button"
                disabled={!isDirty || isSubmitting}
                onClick={() => {
                  reset({
                    fullName: profile.fullName,
                    phone: profile.phone ?? '',
                  })
                }}
              >
                Hoàn tác
              </button>
              <button
                className="button"
                type="submit"
                disabled={!isDirty || isSubmitting}
              >
                {isSubmitting ? 'Đang lưu...' : 'Lưu thay đổi'}
              </button>
            </div>
          </form>
        </section>
      </div>

      <Modal
        isOpen={isAvatarActionsOpen}
        title="Ảnh đại diện"
        onClose={() => setIsAvatarActionsOpen(false)}
      >
        <div className="profile-avatar-actions">
          <button
            className="button button--secondary"
            type="button"
            onClick={() => {
              setIsAvatarActionsOpen(false)
              setIsAvatarViewOpen(true)
            }}
          >
            Xem ảnh đại diện
          </button>
          <button
            className="button"
            type="button"
            onClick={() => avatarInputRef.current?.click()}
          >
            Đổi ảnh đại diện
          </button>
          <small>Chọn ảnh JPG, PNG hoặc WEBP từ thiết bị, tối đa 5 MB.</small>
          {avatarFileError && (
            <span className="form-field__error" role="alert">{avatarFileError}</span>
          )}
        </div>
      </Modal>

      <Modal
        isOpen={isAvatarViewOpen}
        title="Xem ảnh đại diện"
        onClose={() => setIsAvatarViewOpen(false)}
      >
        <div className="profile-avatar-view">
          {displayedAvatarUrl
            ? <img src={displayedAvatarUrl} alt={`Ảnh đại diện của ${profile.fullName}`} />
            : <span aria-label={`Ảnh đại diện mặc định của ${profile.fullName}`}>
                {getInitials(profile.fullName)}
              </span>}
        </div>
      </Modal>

      <Modal
        isOpen={Boolean(selectedAvatar)}
        title="Xác nhận ảnh đại diện mới"
        onClose={() => {
          if (!updateMutation.isPending) {
            setSelectedAvatar(null)
            setAvatarUpdateError(null)
          }
        }}
        footer={(
          <>
            <button
              className="button button--secondary"
              type="button"
              disabled={updateMutation.isPending}
              onClick={() => {
                setSelectedAvatar(null)
                setAvatarUpdateError(null)
                avatarInputRef.current?.click()
              }}
            >
              Chọn ảnh khác
            </button>
            <button
              className="button"
              type="button"
              disabled={updateMutation.isPending}
              onClick={() => void saveSelectedAvatar()}
            >
              {updateMutation.isPending ? 'Đang cập nhật...' : 'Lưu ảnh đại diện'}
            </button>
          </>
        )}
      >
        {avatarPreviewUrl && (
          <div className="profile-avatar-view profile-avatar-view--preview">
            <img src={avatarPreviewUrl} alt="Xem trước ảnh đại diện mới" />
          </div>
        )}
        <p className="profile-avatar-preview-name">{selectedAvatar?.name}</p>
        {avatarUpdateError && (
          <ErrorMessage title="Đổi ảnh chưa thành công" message={avatarUpdateError} />
        )}
      </Modal>
    </PageContainer>
  )
}
