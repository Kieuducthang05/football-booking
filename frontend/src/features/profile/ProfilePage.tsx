import { zodResolver } from '@hookform/resolvers/zod'
import { useEffect, useState, type ChangeEvent } from 'react'
import { useForm } from 'react-hook-form'
import { Link } from 'react-router-dom'

import { ApiError } from '../../api/apiError'
import { resolveApiAssetUrl } from '../../api/assetUrl'
import { PageContainer } from '../../components/layout'
import {
  ErrorMessage,
  FormField,
  LoadingSpinner,
  StatusBadge,
} from '../../components/ui'
import { useAuth, type UserRole } from '../auth'
import { profileSchema, type ProfileFormValues } from './profileSchemas'
import { deleteTemporaryAvatar, uploadAvatar } from './profileApi'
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
  const updateMutation = useUpdateProfile()
  const { syncUser } = useAuth()
  const [submissionError, setSubmissionError] = useState<string | null>(null)
  const [isSaved, setIsSaved] = useState(false)
  const [selectedAvatar, setSelectedAvatar] = useState<File | null>(null)
  const [avatarPreviewUrl, setAvatarPreviewUrl] = useState<string | null>(null)
  const [avatarFileError, setAvatarFileError] = useState<string | null>(null)
  const {
    formState: { errors, isDirty, isSubmitting },
    handleSubmit,
    register,
    reset,
    setError,
    watch,
  } = useForm<ProfileFormValues>({
    resolver: zodResolver(profileSchema),
    defaultValues: {
      fullName: '',
      phone: '',
      avatarUrl: '',
    },
  })

  useEffect(() => {
    if (!profileQuery.data) return
    reset({
      fullName: profileQuery.data.fullName,
      phone: profileQuery.data.phone ?? '',
      avatarUrl: profileQuery.data.avatarUrl ?? '',
    })
  }, [profileQuery.data, reset])

  useEffect(() => {
    if (!selectedAvatar) {
      setAvatarPreviewUrl(null)
      return
    }
    const objectUrl = URL.createObjectURL(selectedAvatar)
    setAvatarPreviewUrl(objectUrl)
    return () => URL.revokeObjectURL(objectUrl)
  }, [selectedAvatar])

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

  const profile = profileQuery.data
  const avatarUrl = watch('avatarUrl')
  const displayedAvatarUrl = avatarPreviewUrl
    || (avatarUrl ? resolveApiAssetUrl(avatarUrl) : null)

  const handleAvatarSelection = (event: ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0] ?? null
    event.target.value = ''
    setAvatarFileError(null)
    setIsSaved(false)

    if (!file) return
    if (!ALLOWED_AVATAR_TYPES.has(file.type)) {
      setAvatarFileError('Chỉ hỗ trợ ảnh JPG, PNG hoặc WEBP.')
      return
    }
    if (file.size > MAX_AVATAR_SIZE) {
      setAvatarFileError('Ảnh đại diện không được vượt quá 5 MB.')
      return
    }
    setSelectedAvatar(file)
  }

  const onSubmit = handleSubmit(async (values) => {
    setSubmissionError(null)
    setIsSaved(false)

    let uploadedAvatarId: number | undefined
    try {
      if (selectedAvatar) {
        uploadedAvatarId = (await uploadAvatar(selectedAvatar)).id
      }
      const updatedProfile = await updateMutation.mutateAsync({
        fullName: values.fullName.trim(),
        phone: values.phone.trim() || null,
        avatarUrl: values.avatarUrl.trim() || null,
        ...(uploadedAvatarId ? { avatarFileId: uploadedAvatarId } : {}),
      })
      reset({
        fullName: updatedProfile.fullName,
        phone: updatedProfile.phone ?? '',
        avatarUrl: updatedProfile.avatarUrl ?? '',
      })
      setSelectedAvatar(null)
      syncUser?.(updatedProfile)
      setIsSaved(true)
    } catch (error) {
      if (uploadedAvatarId) {
        void deleteTemporaryAvatar(uploadedAvatarId).catch(() => undefined)
      }
      if (error instanceof ApiError) {
        for (const [field, message] of Object.entries(error.validationErrors ?? {})) {
          if (field === 'fullName' || field === 'phone' || field === 'avatarUrl') {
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
          <div className="profile-avatar">
            {displayedAvatarUrl
              ? <img src={displayedAvatarUrl} alt={`Ảnh đại diện của ${profile.fullName}`} />
              : <span aria-hidden="true">{getInitials(profile.fullName)}</span>}
          </div>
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
            <FormField
              label="Đường dẫn ảnh đại diện"
              type="url"
              autoComplete="url"
              placeholder="https://example.com/avatar.jpg"
              description="Không bắt buộc. Backend hỗ trợ URL ảnh HTTP hoặc HTTPS."
              error={errors.avatarUrl?.message}
              {...register('avatarUrl')}
            />
            <div className="profile-avatar-upload">
              <span className="profile-avatar-upload__label">Hoặc tải ảnh từ thiết bị</span>
              <label className="button button--secondary profile-avatar-upload__button">
                Chọn ảnh
                <input
                  type="file"
                  accept="image/jpeg,image/png,image/webp"
                  aria-label="Chọn ảnh đại diện từ thiết bị"
                  onChange={handleAvatarSelection}
                />
              </label>
              <small>JPG, PNG hoặc WEBP, tối đa 5 MB.</small>
              {selectedAvatar && (
                <div className="profile-avatar-upload__selection">
                  <span title={selectedAvatar.name}>{selectedAvatar.name}</span>
                  <button
                    type="button"
                    onClick={() => setSelectedAvatar(null)}
                    aria-label="Bỏ ảnh đại diện đã chọn"
                  >
                    Bỏ chọn
                  </button>
                </div>
              )}
              {avatarFileError && (
                <span className="form-field__error" role="alert">{avatarFileError}</span>
              )}
            </div>
            <div className="profile-form-actions">
              <button
                className="button button--secondary"
                type="button"
                disabled={(!isDirty && !selectedAvatar) || isSubmitting}
                onClick={() => {
                  reset({
                    fullName: profile.fullName,
                    phone: profile.phone ?? '',
                    avatarUrl: profile.avatarUrl ?? '',
                  })
                  setSelectedAvatar(null)
                  setAvatarFileError(null)
                }}
              >
                Hoàn tác
              </button>
              <button
                className="button"
                type="submit"
                disabled={(!isDirty && !selectedAvatar) || isSubmitting}
              >
                {isSubmitting ? 'Đang lưu...' : 'Lưu thay đổi'}
              </button>
            </div>
          </form>
        </section>
      </div>
    </PageContainer>
  )
}
