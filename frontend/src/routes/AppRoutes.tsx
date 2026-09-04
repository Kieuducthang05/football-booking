import { Suspense, lazy } from 'react'
import { Navigate, Outlet, Route, Routes } from 'react-router-dom'

import { AppLayout, OwnerLayout } from '../components/layout'
import { LoadingSpinner } from '../components/ui'
import { useAuth, type UserRole } from '../features/auth'
import { ProtectedRoute } from './ProtectedRoute'
import { RoleRoute } from './RoleRoute'

import { HomePage } from '../pages/HomePage'
const LoginPage = lazy(() =>
  import('../features/auth/LoginPage').then((m) => ({ default: m.LoginPage })),
)
const ForgotPasswordPage = lazy(() =>
  import('../features/auth/ForgotPasswordPage').then((m) => ({
    default: m.ForgotPasswordPage,
  })),
)
const RegisterPage = lazy(() =>
  import('../features/auth/RegisterPage').then((m) => ({
    default: m.RegisterPage,
  })),
)
const ForbiddenPage = lazy(() =>
  import('../features/auth/SessionPage').then((m) => ({
    default: m.ForbiddenPage,
  })),
)

// Stadium pages
const StadiumListPage = lazy(() =>
  import('../features/stadiums/pages/StadiumListPage').then((m) => ({
    default: m.StadiumListPage,
  })),
)
const StadiumDetailPage = lazy(() =>
  import('../features/stadiums/pages/StadiumDetailPage').then((m) => ({
    default: m.StadiumDetailPage,
  })),
)

// Booking pages
const CreateBookingPage = lazy(() =>
  import('../features/bookings/pages/CreateBookingPage').then((m) => ({
    default: m.CreateBookingPage,
  })),
)
const BookingSuccessPage = lazy(() =>
  import('../features/bookings/pages/BookingSuccessPage').then((m) => ({
    default: m.BookingSuccessPage,
  })),
)
const MyBookingsPage = lazy(() =>
  import('../features/bookings/pages/MyBookingsPage').then((m) => ({
    default: m.MyBookingsPage,
  })),
)
const BookingDetailPage = lazy(() =>
  import('../features/bookings/pages/BookingDetailPage').then((m) => ({
    default: m.BookingDetailPage,
  })),
)

// Profile pages
const ProfilePage = lazy(() =>
  import('../features/profile/ProfilePage').then((m) => ({
    default: m.ProfilePage,
  })),
)
const ChangePasswordPage = lazy(() =>
  import('../features/profile/ChangePasswordPage').then((m) => ({
    default: m.ChangePasswordPage,
  })),
)

// Notifications & Chat pages
const NotificationsPage = lazy(() =>
  import('../features/notifications/pages/NotificationsPage').then((m) => ({
    default: m.NotificationsPage,
  })),
)
const MessagesPage = lazy(() =>
  import('../features/chat/pages/MessagesPage').then((m) => ({
    default: m.MessagesPage,
  })),
)
const ConversationPage = lazy(() =>
  import('../features/chat/pages/ConversationPage').then((m) => ({
    default: m.ConversationPage,
  })),
)

// Community pages
const CommunityFeedPage = lazy(() =>
  import('../features/community/pages/CommunityFeedPage').then((m) => ({
    default: m.CommunityFeedPage,
  })),
)
const CommunityPostDetailPage = lazy(() =>
  import('../features/community/pages/CommunityPostDetailPage').then((m) => ({
    default: m.CommunityPostDetailPage,
  })),
)

// Stadium application pages
const StadiumApplicationPage = lazy(() =>
  import(
    '../features/stadium-application/pages/StadiumApplicationPage'
  ).then((m) => ({ default: m.StadiumApplicationPage })),
)

// Admin pages
const AdminDashboardPage = lazy(() =>
  import('../features/admin/pages/AdminDashboardPage').then((m) => ({
    default: m.AdminDashboardPage,
  })),
)
const AdminUsersPage = lazy(() =>
  import('../features/admin/pages/AdminUsersPage').then((m) => ({
    default: m.AdminUsersPage,
  })),
)
const AdminStadiumApplicationsPage = lazy(() =>
  import('../features/admin/pages/AdminStadiumApplicationsPage').then((m) => ({
    default: m.AdminStadiumApplicationsPage,
  })),
)
const AdminStadiumApplicationDetailPage = lazy(() =>
  import(
    '../features/admin/pages/AdminStadiumApplicationDetailPage'
  ).then((m) => ({ default: m.AdminStadiumApplicationDetailPage })),
)
const AdminStadiumsPage = lazy(() =>
  import('../features/admin/pages/AdminStadiumsPage').then((m) => ({
    default: m.AdminStadiumsPage,
  })),
)
const AdminBookingsPage = lazy(() =>
  import('../features/admin/pages/AdminBookingsPage').then((m) => ({
    default: m.AdminBookingsPage,
  })),
)
const AdminContentReportsPage = lazy(() =>
  import('../features/admin/pages/AdminContentReportsPage').then((m) => ({
    default: m.AdminContentReportsPage,
  })),
)

// Owner pages
const OwnerDashboardPage = lazy(() =>
  import('../features/owner/pages/OwnerDashboardPage').then((m) => ({
    default: m.OwnerDashboardPage,
  })),
)
const OwnerStadiumListPage = lazy(() =>
  import('../features/owner/pages/OwnerStadiumListPage').then((m) => ({
    default: m.OwnerStadiumListPage,
  })),
)
const OwnerStadiumDetailPage = lazy(() =>
  import('../features/owner/pages/OwnerStadiumDetailPage').then((m) => ({
    default: m.OwnerStadiumDetailPage,
  })),
)
const OwnerStadiumFormPage = lazy(() =>
  import('../features/owner/pages/OwnerStadiumFormPage').then((m) => ({
    default: m.OwnerStadiumFormPage,
  })),
)
const OwnerBookingListPage = lazy(() =>
  import('../features/owner/pages/OwnerBookingListPage').then((m) => ({
    default: m.OwnerBookingListPage,
  })),
)
const OwnerBookingDetailPage = lazy(() =>
  import('../features/owner/pages/OwnerBookingDetailPage').then((m) => ({
    default: m.OwnerBookingDetailPage,
  })),
)
const OwnerSchedulesPage = lazy(() =>
  import('../features/owner/pages/OwnerSchedulesPage').then((m) => ({
    default: m.OwnerSchedulesPage,
  })),
)

function RouteLoadingFallback() {
  return (
    <div
      style={{
        display: 'flex',
        justifyContent: 'center',
        alignItems: 'center',
        minHeight: '40vh',
      }}
    >
      <LoadingSpinner label="Đang tải trang..." size="large" />
    </div>
  )
}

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
    <Suspense fallback={<RouteLoadingFallback />}>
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
              <Route
                path="/stadium-application"
                element={<StadiumApplicationPage />}
              />
            </Route>

            <Route element={<RoleRoute allowedRoles={['ADMIN']} />}>
              <Route path="/admin" element={<AdminDashboardPage />} />
              <Route path="/admin/users" element={<AdminUsersPage />} />
              <Route
                path="/admin/stadium-applications"
                element={<AdminStadiumApplicationsPage />}
              />
              <Route
                path="/admin/stadium-applications/:id"
                element={<AdminStadiumApplicationDetailPage />}
              />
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
    </Suspense>
  )
}
