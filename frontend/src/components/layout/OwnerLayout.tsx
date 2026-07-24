import { Outlet } from 'react-router-dom'

import { useAuth } from '../../features/auth'
import { AppLayout } from './AppLayout'

export function OwnerLayout() {
  const { logout, user } = useAuth()

  if (!user) {
    return null
  }

  return (
    <AppLayout
      role="owner"
      userName={user.fullName}
      onLogout={() => void logout()}
    >
      <Outlet />
    </AppLayout>
  )
}
