import { NavLink } from 'react-router-dom'

import type { NavigationItem } from '../../config/navigation'

interface NavigationLinksProps {
  items: NavigationItem[]
  className?: string
  id?: string
  onNavigate?: () => void
}

export function NavigationLinks({ items, className, id, onNavigate }: NavigationLinksProps) {
  return (
    <nav className={className} id={id} aria-label="Điều hướng chính">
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
