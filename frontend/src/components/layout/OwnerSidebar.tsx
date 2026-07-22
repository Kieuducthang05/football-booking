import { Sidebar } from './Sidebar'

interface OwnerSidebarProps {
  isOpen?: boolean
  onNavigate?: () => void
}

export function OwnerSidebar(props: OwnerSidebarProps) {
  return <Sidebar role="owner" title="Chủ sân" {...props} />
}
