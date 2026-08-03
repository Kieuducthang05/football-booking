import { Navigate, Outlet, Route, Routes } from 'react-router-dom'

import { AppLayout, OwnerLayout } from '../components/layout'
import {
  ForbiddenPage,
  ForgotPasswordPage,
  LoginPage,
  RegisterPage,
  useAuth,
  type UserRole,
} from '../features/auth'
import {
  AdminBookingsPage,
  AdminContentReportsPage,
  AdminDashboardPage,
  AdminStadiumApplicationsPage,
  AdminStadiumApplicationDetailPage,
  AdminStadiumsPage,
  AdminUsersPage,
} from '../features/admin'
import {
  BookingDetailPage,
  BookingSuccessPage,
  CreateBookingPage,
  MyBookingsPage,
} from '../features/bookings'
import {
  CommunityFeedPage,
  CommunityPostDetailPage,
} from '../features/community'
import { ConversationPage, MessagesPage } from '../features/chat'
import { ChangePasswordPage, ProfilePage } from '../features/profile'
import { NotificationsPage } from '../features/notifications'
import { StadiumApplicationPage } from '../features/stadium-application'
import {
  OwnerBookingDetailPage,
  OwnerBookingListPage,
  OwnerDashboardPage,
  OwnerSchedulesPage,
  OwnerStadiumDetailPage,
  OwnerStadiumFormPage,
  OwnerStadiumListPage,
} from '../features/owner'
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
        <Route path="/forgot-password" element={<ForgotPasswordPage />} />
        <Route path="/register" element={<RegisterPage />} />
        <Route path="/fields/:id" element={<StadiumDetailPage />} />
        <Route path="/booking" element={<CreateBookingPage />} />
        <Route path="/booking/success" element={<BookingSuccessPage />} />
      </Route>

      <Route element={<ProtectedRoute loginReason="stadium-search" />}>
        <Route element={<AuthenticatedLayout />}>
          <Route path="/fields" element={<StadiumListPage />} />
        </Route>
      </Route>

      <Route element={<ProtectedRoute />}>
        <Route element={<AuthenticatedLayout />}>
          <Route path="/account" element={<ProfilePage />} />
          <Route path="/account/password" element={<ChangePasswordPage />} />
          <Route path="/notifications" element={<NotificationsPage />} />
          <Route path="/messages" element={<MessagesPage />} />
          <Route
            path="/messages/:conversationId"
            element={<ConversationPage />}
          />
          <Route path="/community" element={<CommunityFeedPage />} />
          <Route
            path="/community/posts/:postId"
            element={<CommunityPostDetailPage />}
          />
          <Route path="/forbidden" element={<ForbiddenPage />} />

          <Route element={<RoleRoute allowedRoles={['CUSTOMER']} />}>
            <Route path="/bookings" element={<MyBookingsPage />} />
            <Route path="/bookings/:id" element={<BookingDetailPage />} />
          </Route>

          <Route element={<RoleRoute allowedRoles={['CUSTOMER', 'OWNER']} />}>
            <Route path="/stadium-application" element={<StadiumApplicationPage />} />
          </Route>

          <Route element={<RoleRoute allowedRoles={['ADMIN']} />}>
            <Route path="/admin" element={<AdminDashboardPage />} />
            <Route path="/admin/users" element={<AdminUsersPage />} />
            <Route path="/admin/stadium-applications" element={<AdminStadiumApplicationsPage />} />
            <Route path="/admin/stadium-applications/:id" element={<AdminStadiumApplicationDetailPage />} />
            <Route path="/admin/stadiums" element={<AdminStadiumsPage />} />
            <Route path="/admin/bookings" element={<AdminBookingsPage />} />
            <Route
              path="/admin/content-reports"
              element={<AdminContentReportsPage />}
            />
          </Route>
        </Route>

        <Route element={<RoleRoute allowedRoles={['OWNER']} />}>
          <Route element={<OwnerLayout />}>
            <Route path="/owner" element={<OwnerDashboardPage />} />
            <Route path="/owner/stadiums" element={<OwnerStadiumListPage />} />
            <Route
              path="/owner/stadiums/:stadiumId"
              element={<OwnerStadiumDetailPage />}
            />
            <Route
              path="/owner/stadiums/:stadiumId/edit"
              element={<OwnerStadiumFormPage />}
            />
            <Route path="/owner/bookings" element={<OwnerBookingListPage />} />
            <Route
              path="/owner/bookings/:id"
              element={<OwnerBookingDetailPage />}
            />
            <Route
              path="/owner/schedules"
              element={<OwnerSchedulesPage />}
            />
            <Route path="/owner/profile" element={<ProfilePage />} />
          </Route>
        </Route>
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  )
}
