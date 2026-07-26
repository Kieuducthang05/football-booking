import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { Link, useNavigate } from 'react-router-dom'

import { ApiError } from '../../api/apiError'
import { PageContainer } from '../../components/layout'
import { ErrorMessage, FormField } from '../../components/ui'
import { forgotPassword, resetPassword } from './authApi'
import { getAuthErrorMessage } from './authErrors'
import {
  forgotPasswordSchema,
  resetPasswordSchema,
  type ForgotPasswordFormValues,
  type ResetPasswordFormValues,
} from './authSchemas'

export function ForgotPasswordPage() {
  const navigate = useNavigate()
  const [email, setEmail] = useState<string | null>(null)
  const [submissionError, setSubmissionError] = useState<string | null>(null)
  const [isResending, setIsResending] = useState(false)

  const requestForm = useForm<ForgotPasswordFormValues>({
    resolver: zodResolver(forgotPasswordSchema),
    defaultValues: { email: '' },
  })
  const resetForm = useForm<ResetPasswordFormValues>({
    resolver: zodResolver(resetPasswordSchema),
    defaultValues: { code: '', newPassword: '', confirmPassword: '' },
  })

  const requestCode = requestForm.handleSubmit(async (values) => {
    setSubmissionError(null)
    try {
      await forgotPassword({ email: values.email })
      setEmail(values.email.trim().toLowerCase())
    } catch (error) {
      if (error instanceof ApiError) {
        const message = error.validationErrors?.email
        if (message) {
          requestForm.setError('email', { type: 'server', message })
        }
      }
      setSubmissionError(getAuthErrorMessage(
        error,
        'Không thể gửi mã xác nhận vào lúc này. Vui lòng thử lại.',
      ))
    }
  })

  const submitNewPassword = resetForm.handleSubmit(async (values) => {
    if (!email) {
      return
    }
    setSubmissionError(null)
    try {
      await resetPassword({
        email,
        code: values.code,
        newPassword: values.newPassword,
      })
      navigate('/login', {
        replace: true,
        state: { passwordReset: true, email },
      })
    } catch (error) {
      if (error instanceof ApiError) {
        for (const [field, message] of Object.entries(error.validationErrors ?? {})) {
          if (field === 'code' || field === 'newPassword') {
            resetForm.setError(field, { type: 'server', message })
          }
        }
      }
      setSubmissionError(getAuthErrorMessage(
        error,
        'Không thể đặt lại mật khẩu vào lúc này. Vui lòng thử lại.',
      ))
    }
  })

  const resendCode = async () => {
    if (!email || isResending) {
      return
    }
    setSubmissionError(null)
    setIsResending(true)
    try {
      await forgotPassword({ email })
    } catch (error) {
      setSubmissionError(getAuthErrorMessage(
        error,
        'Không thể gửi lại mã xác nhận. Vui lòng thử lại.',
      ))
    } finally {
      setIsResending(false)
    }
  }

  return (
    <PageContainer>
      <section className="auth-page" aria-labelledby="forgot-password-title">
        <div className="auth-card">
          <div className="auth-card__header">
            <p className="auth-card__eyebrow">Khôi phục tài khoản</p>
            <h1 id="forgot-password-title">Quên mật khẩu</h1>
            <p>
              {email
                ? `Nhập mã 6 số đã gửi tới ${email}.`
                : 'Nhập email tài khoản để nhận mã xác nhận 6 số.'}
            </p>
          </div>

          {submissionError && (
            <ErrorMessage title="Chưa thể hoàn tất yêu cầu" message={submissionError} />
          )}

          {!email ? (
            <form className="auth-form" noValidate onSubmit={requestCode}>
              <FormField
                label="Email"
                type="email"
                autoComplete="email"
                autoFocus
                required
                error={requestForm.formState.errors.email?.message}
                {...requestForm.register('email')}
              />
              <button
                className="button auth-form__submit"
                type="submit"
                disabled={requestForm.formState.isSubmitting}
              >
                {requestForm.formState.isSubmitting ? 'Đang gửi mã…' : 'Gửi mã xác nhận'}
              </button>
            </form>
          ) : (
            <form className="auth-form" noValidate onSubmit={submitNewPassword}>
              <FormField
                label="Mã xác nhận"
                type="text"
                inputMode="numeric"
                autoComplete="one-time-code"
                maxLength={6}
                autoFocus
                required
                description="Mã có hiệu lực trong 10 phút và tối đa 5 lần thử."
                error={resetForm.formState.errors.code?.message}
                {...resetForm.register('code')}
              />
              <FormField
                label="Mật khẩu mới"
                type="password"
                autoComplete="new-password"
                required
                error={resetForm.formState.errors.newPassword?.message}
                {...resetForm.register('newPassword')}
              />
              <FormField
                label="Xác nhận mật khẩu mới"
                type="password"
                autoComplete="new-password"
                required
                error={resetForm.formState.errors.confirmPassword?.message}
                {...resetForm.register('confirmPassword')}
              />
              <button
                className="button auth-form__submit"
                type="submit"
                disabled={resetForm.formState.isSubmitting}
              >
                {resetForm.formState.isSubmitting ? 'Đang cập nhật…' : 'Đặt lại mật khẩu'}
              </button>
              <button
                className="button button--ghost"
                type="button"
                disabled={isResending}
                onClick={() => void resendCode()}
              >
                {isResending ? 'Đang gửi lại…' : 'Gửi lại mã'}
              </button>
            </form>
          )}

          <p className="auth-card__switch">
            <Link to="/login">Quay lại đăng nhập</Link>
          </p>
        </div>
      </section>
    </PageContainer>
  )
}
