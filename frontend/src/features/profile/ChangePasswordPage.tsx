import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { Link, useNavigate } from 'react-router-dom'

import { ApiError } from '../../api/apiError'
import { PageContainer } from '../../components/layout'
import { ErrorMessage, FormField } from '../../components/ui'
import {
  changePasswordSchema,
  type ChangePasswordFormValues,
} from './profileSchemas'
import { useChangePassword } from './useProfile'
import { useAuth } from '../auth'

export function ChangePasswordPage() {
  const { logout, user } = useAuth()
  const navigate = useNavigate()
  const changePasswordMutation = useChangePassword()
  const [submissionError, setSubmissionError] = useState<string | null>(null)
  const {
    formState: { errors, isSubmitting },
    handleSubmit,
    register,
    reset,
    setError,
  } = useForm<ChangePasswordFormValues>({
    resolver: zodResolver(changePasswordSchema),
    defaultValues: {
      currentPassword: '',
      newPassword: '',
      confirmPassword: '',
    },
  })

  const onSubmit = handleSubmit(async ({ confirmPassword: _confirmPassword, ...request }) => {
    setSubmissionError(null)

    try {
      await changePasswordMutation.mutateAsync(request)
      reset()
      const email = user?.email
      await logout()
      navigate('/login', { replace: true, state: { passwordChanged: true, email } })
    } catch (error) {
      if (error instanceof ApiError) {
        for (const [field, message] of Object.entries(error.validationErrors ?? {})) {
          if (field === 'currentPassword' || field === 'newPassword') {
            setError(field, { type: 'server', message })
          }
        }

        if (error.code === 'CURRENT_PASSWORD_INVALID') {
          setError('currentPassword', {
            type: 'server',
            message: 'Mật khẩu hiện tại không chính xác.',
          })
        }
      }

      setSubmissionError(error instanceof ApiError && error.code === 'CURRENT_PASSWORD_INVALID'
        ? 'Vui lòng kiểm tra lại mật khẩu hiện tại.'
        : error instanceof Error
          ? error.message
          : 'Không thể đổi mật khẩu vào lúc này.')
    }
  })

  return (
    <PageContainer className="change-password-page">
      <Link className="booking-detail-page__back" to="/account">← Về hồ sơ</Link>
      <section className="profile-form-card change-password-card" aria-labelledby="change-password-title">
        <div>
          <p className="page-eyebrow">Bảo mật tài khoản</p>
          <h1 id="change-password-title">Đổi mật khẩu</h1>
          <p>Mật khẩu mới phải có từ 8 đến 72 ký tự.</p>
        </div>

        {submissionError && (
          <ErrorMessage title="Đổi mật khẩu chưa thành công" message={submissionError} />
        )}
        <form className="auth-form" noValidate onSubmit={onSubmit}>
          <FormField
            label="Mật khẩu hiện tại"
            type="password"
            autoComplete="current-password"
            required
            autoFocus
            error={errors.currentPassword?.message}
            {...register('currentPassword')}
          />
          <FormField
            label="Mật khẩu mới"
            type="password"
            autoComplete="new-password"
            required
            error={errors.newPassword?.message}
            {...register('newPassword')}
          />
          <FormField
            label="Xác nhận mật khẩu mới"
            type="password"
            autoComplete="new-password"
            required
            error={errors.confirmPassword?.message}
            {...register('confirmPassword')}
          />
          <button className="button" type="submit" disabled={isSubmitting}>
            {isSubmitting ? 'Đang đổi mật khẩu...' : 'Đổi mật khẩu'}
          </button>
        </form>
      </section>
    </PageContainer>
  )
}
