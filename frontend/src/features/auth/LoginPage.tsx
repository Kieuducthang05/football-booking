import { zodResolver } from '@hookform/resolvers/zod'
import { useCallback, useState } from 'react'
import { useForm } from 'react-hook-form'
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom'

import { ApiError } from '../../api/apiError'
import { PageContainer } from '../../components/layout'
import { ErrorMessage, FormField, LoadingSpinner } from '../../components/ui'
import { getAuthErrorMessage } from './authErrors'
import { getDefaultAuthenticatedPath } from './authRouting'
import { loginSchema, type LoginFormValues } from './authSchemas'
import { GoogleSignInButton } from './GoogleSignInButton'
import { useAuth } from './useAuth'

interface LoginLocationState {
  from?: {
    pathname?: string
    search?: string
    hash?: string
  }
  loginReason?: 'stadium-search'
  registered?: boolean
  passwordReset?: boolean
  passwordChanged?: boolean
  email?: string
}

export function LoginPage() {
  const { isAuthenticated, isLoading, login, loginWithGoogle, user } = useAuth()
  const location = useLocation()
  const navigate = useNavigate()
  const locationState = location.state as LoginLocationState | null
  const [submissionError, setSubmissionError] = useState<string | null>(null)
  const [isGoogleSubmitting, setIsGoogleSubmitting] = useState(false)
  const googleClientId = import.meta.env.VITE_GOOGLE_CLIENT_ID?.trim()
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
  const onGoogleLoadError = useCallback(() => {
    setSubmissionError('Không thể tải dịch vụ đăng nhập Google. Vui lòng thử lại sau.')
  }, [])
  const showGoogleConfigurationHelp = () => {
    setSubmissionError(
      'Đăng nhập Google chưa được cấu hình. Hãy thêm VITE_GOOGLE_CLIENT_ID vào frontend/.env.local rồi khởi động lại frontend.',
    )
  }

  if (isLoading) {
    return <LoadingSpinner label="Đang kiểm tra phiên đăng nhập" size="large" />
  }

  if (isAuthenticated && user) {
    const requestedPath = locationState?.from
      ? `${locationState.from.pathname ?? ''}${locationState.from.search ?? ''}${locationState.from.hash ?? ''}`
      : ''
    return <Navigate to={requestedPath || getDefaultAuthenticatedPath(user.role)} replace />
  }

  const navigateAfterLogin = (role: Parameters<typeof getDefaultAuthenticatedPath>[0]) => {
    const requestedPath = locationState?.from
      ? `${locationState.from.pathname ?? ''}${locationState.from.search ?? ''}${locationState.from.hash ?? ''}`
      : ''
    navigate(requestedPath || getDefaultAuthenticatedPath(role), { replace: true })
  }

  const onSubmit = handleSubmit(async (values) => {
    setSubmissionError(null)

    try {
      const loggedInUser = await login(values)
      navigateAfterLogin(loggedInUser.role)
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

  const onGoogleCredential = async (credential: string) => {
    if (!loginWithGoogle || isGoogleSubmitting) {
      return
    }
    setSubmissionError(null)
    setIsGoogleSubmitting(true)
    try {
      const loggedInUser = await loginWithGoogle(credential)
      navigateAfterLogin(loggedInUser.role)
    } catch (error) {
      setSubmissionError(getAuthErrorMessage(
        error,
        'Không thể đăng nhập bằng Google vào lúc này. Vui lòng thử lại.',
      ))
    } finally {
      setIsGoogleSubmitting(false)
    }
  }

  return (
    <PageContainer>
      <section className="auth-page" aria-labelledby="login-title">
        <div className="auth-card">
          <div className="auth-card__header">
            <p className="auth-card__eyebrow">Chào mừng trở lại</p>
            <h1 id="login-title">Đăng nhập</h1>
            <p>Đăng nhập để đặt sân và quản lý lịch của bạn.</p>
          </div>

          {locationState?.loginReason === 'stadium-search' && (
            <div className="auth-notice" role="status">
              Vui lòng đăng nhập để có thể tìm sân.
            </div>
          )}

          {locationState?.registered && (
            <div className="auth-success" role="status">
              Đăng ký thành công. Bạn có thể đăng nhập ngay bây giờ.
            </div>
          )}

          {locationState?.passwordReset && (
            <div className="auth-success" role="status">
              Đặt lại mật khẩu thành công. Bạn có thể đăng nhập bằng mật khẩu mới.
            </div>
          )}

          {locationState?.passwordChanged && (
            <div className="auth-success" role="status">
              Đổi mật khẩu thành công. Vui lòng đăng nhập lại bằng mật khẩu mới.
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
            <div className="auth-form__helper">
              <Link to="/forgot-password">Quên mật khẩu?</Link>
            </div>
            <button className="button auth-form__submit" type="submit" disabled={isSubmitting}>
              {isSubmitting ? 'Đang đăng nhập…' : 'Đăng nhập'}
            </button>
          </form>

          <div className="auth-divider"><span>hoặc</span></div>
          {googleClientId ? (
            <div className={isGoogleSubmitting ? 'google-sign-in-wrapper google-sign-in-wrapper--disabled' : 'google-sign-in-wrapper'}>
              <GoogleSignInButton
                clientId={googleClientId}
                disabled={isGoogleSubmitting}
                onCredential={(credential) => void onGoogleCredential(credential)}
                onLoadError={onGoogleLoadError}
              />
              {isGoogleSubmitting && <small>Đang xác minh tài khoản Google…</small>}
            </div>
          ) : (
            <div className="google-sign-in-wrapper">
              <button
                className="google-sign-in-fallback"
                type="button"
                onClick={showGoogleConfigurationHelp}
              >
                <span className="google-sign-in-fallback__icon" aria-hidden="true">G</span>
                <span>Đăng nhập bằng Google</span>
              </button>
              <small>Quản trị viên cần cấu hình Google Client ID để kích hoạt.</small>
            </div>
          )}

          <p className="auth-card__switch">
            Chưa có tài khoản? <Link to="/register">Đăng ký</Link>
          </p>
        </div>
      </section>
    </PageContainer>
  )
}
