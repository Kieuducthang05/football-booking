import { NavLink } from 'react-router-dom'

import type { NavigationItem } from '../../config/navigation'

interface NavigationLinksProps {
  items: NavigationItem[]
  className?: string
  onNavigate?: () => void
}

export function NavigationLinks({ items, className, onNavigate }: NavigationLinksProps) {
  return (
    <nav className={className} aria-label="Điều hướng chính">
      {items.map((item) => (
        <NavLink
          key={item.to}
          to={item.to}
          end={item.end}
          onClick={onNavigate}
          className={({ isActive }) => (isActive ? 'nav-link nav-link--active' : 'nav-link')}
        >
          {item.label}
        </NavLink>
      ))}
    </nav>
  )
}
