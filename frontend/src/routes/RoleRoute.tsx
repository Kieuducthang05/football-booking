import type { ReactNode } from 'react'
import { Navigate, Outlet, useLocation } from 'react-router-dom'

import { LoadingSpinner } from '../components/ui'
import { useAuth, type UserRole } from '../features/auth'

interface RoleRouteProps {
  allowedRoles: readonly UserRole[]
  children?: ReactNode
}

export function RoleRoute({ allowedRoles, children }: RoleRouteProps) {
  const { isAuthenticated, isLoading, user } = useAuth()
  const location = useLocation()

  if (isLoading) {
    return <LoadingSpinner label="Đang kiểm tra quyền truy cập" size="large" />
  }

  if (!isAuthenticated || !user) {
    return <Navigate to="/login" replace state={{ from: location }} />
  }

  if (!allowedRoles.includes(user.role)) {
    return <Navigate to="/forbidden" replace state={{ from: location }} />
  }

  return children ?? <Outlet />
}
