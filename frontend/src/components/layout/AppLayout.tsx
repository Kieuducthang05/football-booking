import { useState, type PropsWithChildren } from 'react'

import type { UserRole } from '../../config/navigation'
import { NotificationBell } from '../../features/notifications/components/NotificationBell'
import { ChatUnreadLink } from '../../features/chat/components/ChatUnreadLink'
import { AdminSidebar } from './AdminSidebar'
import { CustomerHeader } from './CustomerHeader'
import { Footer } from './Footer'
import { OwnerSidebar } from './OwnerSidebar'
import { PublicHeader } from './PublicHeader'

interface AppLayoutProps extends PropsWithChildren {
  role?: UserRole
  userName?: string
  onLogout?: () => void
}

export function AppLayout({ children, role = 'public', userName, onLogout }: AppLayoutProps) {
  const [isSidebarOpen, setIsSidebarOpen] = useState(false)
  const hasSidebar = role === 'owner' || role === 'admin'
  const closeSidebar = () => setIsSidebarOpen(false)

  if (!hasSidebar) {
    return (
      <div className="app-layout">
        {role === 'customer'
          ? <CustomerHeader userName={userName} onLogout={onLogout} />
          : <PublicHeader />}
        <main className="app-main" id="main-content">{children}</main>
        <Footer />
      </div>
    )
  }

  return (
    <div className="dashboard-layout">
      {role === 'owner'
        ? <OwnerSidebar isOpen={isSidebarOpen} onNavigate={closeSidebar} />
        : <AdminSidebar isOpen={isSidebarOpen} onNavigate={closeSidebar} />}
      {isSidebarOpen && (
        <button className="sidebar-backdrop" type="button" aria-label="Đóng menu" onClick={closeSidebar} />
      )}
      <div className="dashboard-layout__content">
        <header className="dashboard-header">
          <button
            className="menu-toggle"
            type="button"
            aria-label="Mở menu"
            aria-expanded={isSidebarOpen}
            onClick={() => setIsSidebarOpen((isOpen) => !isOpen)}
          >
            <span aria-hidden="true">☰</span>
          </button>
          <div className="dashboard-header__identity">
            <strong>{role === 'owner' ? 'Khu vực chủ sân' : 'Khu vực quản trị'}</strong>
            {userName && <span>{userName}</span>}
          </div>
          <ChatUnreadLink />
          <NotificationBell />
          <button className="button button--ghost" type="button" onClick={onLogout}>Đăng xuất</button>
        </header>
        <main className="app-main" id="main-content">{children}</main>
      </div>
    </div>
  )
}
