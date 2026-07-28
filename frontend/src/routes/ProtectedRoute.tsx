import type { ReactNode } from 'react'
import { Navigate, Outlet, useLocation } from 'react-router-dom'

import { LoadingSpinner } from '../components/ui'
import { useAuth } from '../features/auth'

interface ProtectedRouteProps {
  children?: ReactNode
  loginReason?: 'stadium-search'
}

export function ProtectedRoute({ children, loginReason }: ProtectedRouteProps) {
  const { isAuthenticated, isLoading } = useAuth()
  const location = useLocation()

  if (isLoading) {
    return <LoadingSpinner label="Đang kiểm tra quyền truy cập" size="large" />
  }

  if (!isAuthenticated) {
    return <Navigate to="/login" replace state={{ from: location, loginReason }} />
  }

  return children ?? <Outlet />
}
