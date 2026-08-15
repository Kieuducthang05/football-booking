import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'

import { navigationByRole } from '../../config/navigation'
import { useAuth } from '../../features/auth'
import { ChatUnreadLink } from '../../features/chat/components/ChatUnreadLink'
import { NotificationBell } from '../../features/notifications/components/NotificationBell'
import { Brand } from './Brand'
import { NavigationLinks } from './NavigationLinks'

function getAccountLabel(fullName: string) {
  const nameParts = fullName.trim().split(/\s+/).filter(Boolean)
  const shortName = nameParts.at(-1) ?? fullName
  const initials = nameParts.length > 1
    ? `${nameParts[0][0]}${nameParts.at(-1)?.[0] ?? ''}`
    : shortName.slice(0, 2)

  return {
    initials: initials.toLocaleUpperCase('vi-VN'),
    shortName,
  }
}

export function PublicHeader() {
  const { logout, user } = useAuth()
  const [isAccountMenuOpen, setIsAccountMenuOpen] = useState(false)
  const [isMobileNavigationOpen, setIsMobileNavigationOpen] = useState(false)
  const accountMenuRef = useRef<HTMLDivElement>(null)
  const mobileNavigationRef = useRef<HTMLDivElement>(null)
  const navigationRole = user?.role === 'ADMIN'
    ? 'admin'
    : user?.role === 'OWNER' || user?.role === 'OWNER_STAFF'
      ? 'owner'
      : user ? 'customer' : 'public'
  const accountLabel = user ? getAccountLabel(user.fullName) : null
  const navigationItems = navigationByRole[navigationRole]
  const mobileNavigationItems = navigationItems.filter((item) => item.to !== '/messages')

  useEffect(() => {
    if (!isAccountMenuOpen) return undefined

    const closeOnOutsidePress = (event: PointerEvent) => {
      if (!accountMenuRef.current?.contains(event.target as Node)) {
        setIsAccountMenuOpen(false)
      }
    }
    const closeOnEscape = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setIsAccountMenuOpen(false)
      }
    }

    document.addEventListener('pointerdown', closeOnOutsidePress)
    document.addEventListener('keydown', closeOnEscape)

    return () => {
      document.removeEventListener('pointerdown', closeOnOutsidePress)
      document.removeEventListener('keydown', closeOnEscape)
    }
  }, [isAccountMenuOpen])

  useEffect(() => {
    if (!isMobileNavigationOpen) return undefined

    const closeOnOutsidePress = (event: PointerEvent) => {
      if (!mobileNavigationRef.current?.contains(event.target as Node)) {
        setIsMobileNavigationOpen(false)
      }
    }
    const closeOnEscape = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setIsMobileNavigationOpen(false)
      }
    }

    document.addEventListener('pointerdown', closeOnOutsidePress)
    document.addEventListener('keydown', closeOnEscape)

    return () => {
      document.removeEventListener('pointerdown', closeOnOutsidePress)
      document.removeEventListener('keydown', closeOnEscape)
    }
  }, [isMobileNavigationOpen])

  return (
    <header className="site-header">
      <div className="site-header__inner">
        <Brand />
        <NavigationLinks
          className="header-nav"
          items={navigationItems}
        />
        <div className="mobile-navigation" ref={mobileNavigationRef}>
          <button
            className={`mobile-navigation__trigger${isMobileNavigationOpen ? ' mobile-navigation__trigger--open' : ''}`}
            type="button"
            aria-label={isMobileNavigationOpen ? 'Đóng menu điều hướng' : 'Mở menu điều hướng'}
            aria-controls="mobile-navigation-panel"
            aria-expanded={isMobileNavigationOpen}
            onClick={() => setIsMobileNavigationOpen((current) => !current)}
          >
            <span aria-hidden="true" />
            <span aria-hidden="true" />
            <span aria-hidden="true" />
          </button>
          {isMobileNavigationOpen && (
            <NavigationLinks
              className="mobile-navigation__panel"
              id="mobile-navigation-panel"
              items={mobileNavigationItems}
              onNavigate={() => setIsMobileNavigationOpen(false)}
            />
          )}
        </div>
        {user ? (
          <div className="user-menu">
            <ChatUnreadLink />
            <NotificationBell />
            <span className="user-menu__name">{user.fullName}</span>
            <button
              className="button button--ghost user-menu__logout"
              type="button"
              onClick={() => void logout()}
            >
              Đăng xuất
            </button>
            <div className="account-menu" ref={accountMenuRef}>
              <button
                className="account-menu__trigger"
                type="button"
                aria-label={`Mở menu tài khoản của ${user.fullName}`}
                aria-haspopup="menu"
                aria-expanded={isAccountMenuOpen}
                onClick={() => setIsAccountMenuOpen((current) => !current)}
              >
                <span className="account-menu__avatar" aria-hidden="true">
                  {accountLabel?.initials}
                </span>
                <span className="account-menu__short-name">{accountLabel?.shortName}</span>
                <span aria-hidden="true">▾</span>
              </button>
              {isAccountMenuOpen && (
                <div className="account-menu__dropdown" role="menu">
                  <div className="account-menu__identity">
                    <strong>{user.fullName}</strong>
                    <span>{user.email}</span>
                  </div>
                  <button
                    className="account-menu__logout"
                    type="button"
                    role="menuitem"
                    onClick={() => {
                      setIsAccountMenuOpen(false)
                      void logout()
                    }}
                  >
                    <span aria-hidden="true">↪</span>
                    Đăng xuất
                  </button>
                </div>
              )}
            </div>
          </div>
        ) : (
          <div className="header-actions">
            <Link className="button button--ghost" to="/login">Đăng nhập</Link>
            <Link className="button" to="/register">Đăng ký</Link>
          </div>
        )}
      </div>
    </header>
  )
}
