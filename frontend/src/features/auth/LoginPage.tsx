import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom'

import { ApiError } from '../../api/apiError'
import { PageContainer } from '../../components/layout'
import { ErrorMessage, FormField, LoadingSpinner } from '../../components/ui'
import { getAuthErrorMessage } from './authErrors'
import { getDefaultAuthenticatedPath } from './authRouting'
import { loginSchema, type LoginFormValues } from './authSchemas'
import { useAuth } from './useAuth'

interface LoginLocationState {
  from?: {
    pathname?: string
    search?: string
    hash?: string
  }
  registered?: boolean
  email?: string
}

export function LoginPage() {
  const { isAuthenticated, isLoading, login, user } = useAuth()
  const location = useLocation()
  const navigate = useNavigate()
  const locationState = location.state as LoginLocationState | null
  const [submissionError, setSubmissionError] = useState<string | null>(null)
  const {
    formState: { errors, isSubmitting },
    handleSubmit,
    register,
    setError,
  } = useForm<LoginFormValues>({
    resolver: zodResolver(loginSchema),
    defaultValues: {
      email: locationState?.email ?? '',
      password: '',
    },
  })

  if (isLoading) {
    return <LoadingSpinner label="Đang kiểm tra phiên đăng nhập" size="large" />
  }

  if (isAuthenticated && user) {
    const requestedPath = locationState?.from
      ? `${locationState.from.pathname ?? ''}${locationState.from.search ?? ''}${locationState.from.hash ?? ''}`
      : ''
    return <Navigate to={requestedPath || getDefaultAuthenticatedPath(user.role)} replace />
  }

  const onSubmit = handleSubmit(async (values) => {
    setSubmissionError(null)

    try {
      const loggedInUser = await login(values)
      const requestedPath = locationState?.from
        ? `${locationState.from.pathname ?? ''}${locationState.from.search ?? ''}${locationState.from.hash ?? ''}`
        : ''
      navigate(requestedPath || getDefaultAuthenticatedPath(loggedInUser.role), { replace: true })
    } catch (error) {
      if (error instanceof ApiError) {
        for (const [field, message] of Object.entries(error.validationErrors ?? {})) {
          if (field === 'email' || field === 'password') {
            setError(field, { type: 'server', message })
          }
        }
      }

      setSubmissionError(getAuthErrorMessage(
        error,
        'Không thể đăng nhập vào lúc này. Vui lòng thử lại.',
      ))
    }
  })

  return (
    <PageContainer>
      <section className="auth-page" aria-labelledby="login-title">
        <div className="auth-card">
          <div className="auth-card__header">
            <p className="auth-card__eyebrow">Chào mừng trở lại</p>
            <h1 id="login-title">Đăng nhập</h1>
            <p>Đăng nhập để đặt sân và quản lý lịch của bạn.</p>
          </div>

          {locationState?.registered && (
            <div className="auth-success" role="status">
              Đăng ký thành công. Bạn có thể đăng nhập ngay bây giờ.
            </div>
          )}

          {submissionError && <ErrorMessage title="Đăng nhập chưa thành công" message={submissionError} />}

          <form className="auth-form" noValidate onSubmit={onSubmit}>
            <FormField
              label="Email"
              type="email"
              autoComplete="email"
              autoFocus
              required
              error={errors.email?.message}
              {...register('email')}
            />
            <FormField
              label="Mật khẩu"
              type="password"
              autoComplete="current-password"
              required
              error={errors.password?.message}
              {...register('password')}
            />
            <button className="button auth-form__submit" type="submit" disabled={isSubmitting}>
              {isSubmitting ? 'Đang đăng nhập…' : 'Đăng nhập'}
            </button>
          </form>

          <p className="auth-card__switch">
            Chưa có tài khoản? <Link to="/register">Đăng ký</Link>
          </p>
        </div>
      </section>
    </PageContainer>
  )
}
