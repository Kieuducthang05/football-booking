import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { Link, Navigate, useNavigate } from 'react-router-dom'

import { ApiError } from '../../api/apiError'
import { PageContainer } from '../../components/layout'
import { ErrorMessage, FormField, LoadingSpinner } from '../../components/ui'
import * as authApi from './authApi'
import { getAuthErrorMessage } from './authErrors'
import { getDefaultAuthenticatedPath } from './authRouting'
import { registerSchema, type RegisterFormValues } from './authSchemas'
import type { RegisterRequest } from './types'
import { useAuth } from './useAuth'

const registerFields = new Set<keyof RegisterFormValues>([
  'fullName',
  'email',
  'phone',
  'password',
])

export function RegisterPage() {
  const { isAuthenticated, isLoading, user } = useAuth()
  const navigate = useNavigate()
  const [submissionError, setSubmissionError] = useState<string | null>(null)
  const {
    formState: { errors, isSubmitting },
    handleSubmit,
    register,
    setError,
  } = useForm<RegisterFormValues>({
    resolver: zodResolver(registerSchema),
    defaultValues: {
      fullName: '',
      email: '',
      phone: '',
      password: '',
      confirmPassword: '',
    },
  })

  if (isLoading) {
    return <LoadingSpinner label="Đang kiểm tra phiên đăng nhập" size="large" />
  }

  if (isAuthenticated && user) {
    return <Navigate to={getDefaultAuthenticatedPath(user.role)} replace />
  }

  const onSubmit = handleSubmit(async ({ confirmPassword: _confirmPassword, ...values }) => {
    setSubmissionError(null)
    const request: RegisterRequest = {
      ...values,
      phone: values.phone || undefined,
    }

    try {
      await authApi.register(request)
      navigate('/login', {
        replace: true,
        state: { registered: true, email: values.email },
      })
    } catch (error) {
      if (error instanceof ApiError) {
        for (const [field, message] of Object.entries(error.validationErrors ?? {})) {
          if (registerFields.has(field as keyof RegisterFormValues)) {
            setError(field as keyof RegisterFormValues, { type: 'server', message })
          }
        }

        if (error.code === 'EMAIL_ALREADY_EXISTS') {
          setError('email', { type: 'server', message: 'Email này đã được đăng ký.' })
        }
        if (error.code === 'PHONE_ALREADY_EXISTS') {
          setError('phone', { type: 'server', message: 'Số điện thoại này đã được đăng ký.' })
        }
      }

      setSubmissionError(getAuthErrorMessage(
        error,
        'Không thể đăng ký vào lúc này. Vui lòng thử lại.',
      ))
    }
  })

  return (
    <PageContainer>
      <section className="auth-page" aria-labelledby="register-title">
        <div className="auth-card auth-card--wide">
          <div className="auth-card__header">
            <p className="auth-card__eyebrow">Tạo tài khoản khách hàng</p>
            <h1 id="register-title">Đăng ký</h1>
            <p>Thông tin của bạn được dùng để xác nhận và quản lý lịch đặt sân.</p>
          </div>

          {submissionError && <ErrorMessage title="Đăng ký chưa thành công" message={submissionError} />}

          <form className="auth-form" noValidate onSubmit={onSubmit}>
            <FormField
              label="Họ và tên"
              autoComplete="name"
              autoFocus
              required
              error={errors.fullName?.message}
              {...register('fullName')}
            />
            <FormField
              label="Email"
              type="email"
              autoComplete="email"
              required
              error={errors.email?.message}
              {...register('email')}
            />
            <FormField
              label="Số điện thoại"
              type="tel"
              autoComplete="tel"
              description="Không bắt buộc. Có thể nhập 090… hoặc định dạng quốc tế +84…"
              error={errors.phone?.message}
              {...register('phone')}
            />
            <FormField
              label="Mật khẩu"
              type="password"
              autoComplete="new-password"
              description="Từ 8 đến 72 ký tự."
              required
              error={errors.password?.message}
              {...register('password')}
            />
            <FormField
              label="Xác nhận mật khẩu"
              type="password"
              autoComplete="new-password"
              required
              error={errors.confirmPassword?.message}
              {...register('confirmPassword')}
            />
            <button className="button auth-form__submit" type="submit" disabled={isSubmitting}>
              {isSubmitting ? 'Đang tạo tài khoản…' : 'Tạo tài khoản'}
            </button>
          </form>

          <p className="auth-card__switch">
            Đã có tài khoản? <Link to="/login">Đăng nhập</Link>
          </p>
        </div>
      </section>
    </PageContainer>
  )
}
