import { Navigate, Outlet, Route, Routes } from 'react-router-dom'

import { AppLayout } from '../components/layout'
import { HomePage } from '../pages/HomePage'

function PublicLayout() {
  return (
    <AppLayout role="public">
      <Outlet />
    </AppLayout>
  )
}

export function AppRoutes() {
  return (
    <Routes>
      <Route element={<PublicLayout />}>
        <Route path="/" element={<HomePage />} />
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  )
}
