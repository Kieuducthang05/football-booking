import { navigationByRole, type UserRole } from '../../config/navigation'
import { Brand } from './Brand'
import { NavigationLinks } from './NavigationLinks'

interface SidebarProps {
  role: Extract<UserRole, 'owner' | 'admin'>
  title: string
  isOpen?: boolean
  onNavigate?: () => void
}

export function Sidebar({ role, title, isOpen = false, onNavigate }: SidebarProps) {
  return (
    <aside className={`sidebar ${isOpen ? 'sidebar--open' : ''}`} aria-label={`Menu ${title}`}>
      <div className="sidebar__brand"><Brand /></div>
      <p className="sidebar__role">{title}</p>
      <NavigationLinks className="sidebar-nav" items={navigationByRole[role]} onNavigate={onNavigate} />
    </aside>
  )
}
