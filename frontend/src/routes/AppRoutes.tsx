import { Navigate, Outlet, Route, Routes } from 'react-router-dom'

import { AppLayout } from '../components/layout'
import {
  ForbiddenPage,
  LoginPage,
  RegisterPage,
  SessionPage,
  useAuth,
  type UserRole,
} from '../features/auth'
import {
  BookingDetailPage,
  BookingSuccessPage,
  CreateBookingPage,
  MyBookingsPage,
} from '../features/bookings'
import { ChangePasswordPage, ProfilePage } from '../features/profile'
import { StadiumDetailPage, StadiumListPage } from '../features/stadiums'
import { HomePage } from '../pages/HomePage'
import { ProtectedRoute } from './ProtectedRoute'
import { RoleRoute } from './RoleRoute'

function PublicLayout() {
  return (
    <AppLayout role="public">
      <Outlet />
    </AppLayout>
  )
}

function getLayoutRole(role: UserRole): 'customer' | 'owner' | 'admin' {
  if (role === 'ADMIN') {
    return 'admin'
  }

  if (role === 'OWNER' || role === 'OWNER_STAFF') {
    return 'owner'
  }

  return 'customer'
}

function AuthenticatedLayout() {
  const { logout, user } = useAuth()

  if (!user) {
    return null
  }

  return (
    <AppLayout
      role={getLayoutRole(user.role)}
      userName={user.fullName}
      onLogout={() => void logout()}
    >
      <Outlet />
    </AppLayout>
  )
}

export function AppRoutes() {
  return (
    <Routes>
      <Route element={<PublicLayout />}>
        <Route path="/" element={<HomePage />} />
        <Route path="/login" element={<LoginPage />} />
        <Route path="/register" element={<RegisterPage />} />
        <Route path="/fields" element={<StadiumListPage />} />
        <Route path="/fields/:id" element={<StadiumDetailPage />} />
        <Route path="/booking" element={<CreateBookingPage />} />
        <Route path="/booking/success" element={<BookingSuccessPage />} />
      </Route>

      <Route element={<ProtectedRoute />}>
        <Route element={<AuthenticatedLayout />}>
          <Route path="/account" element={<ProfilePage />} />
          <Route path="/account/password" element={<ChangePasswordPage />} />
          <Route path="/forbidden" element={<ForbiddenPage />} />

          <Route element={<RoleRoute allowedRoles={['CUSTOMER']} />}>
            <Route path="/bookings" element={<MyBookingsPage />} />
            <Route path="/bookings/:id" element={<BookingDetailPage />} />
          </Route>

          <Route element={<RoleRoute allowedRoles={['OWNER', 'OWNER_STAFF']} />}>
            <Route
              path="/owner"
              element={<SessionPage title="Khu vực chủ sân" description="Tài khoản của bạn có quyền quản lý sân bóng." />}
            />
          </Route>

          <Route element={<RoleRoute allowedRoles={['ADMIN']} />}>
            <Route
              path="/admin"
              element={<SessionPage title="Khu vực quản trị" description="Tài khoản của bạn có quyền quản trị hệ thống." />}
            />
          </Route>
        </Route>
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  )
}
