import { Sidebar } from './Sidebar'

interface AdminSidebarProps {
  isOpen?: boolean
  onNavigate?: () => void
}

export function AdminSidebar(props: AdminSidebarProps) {
  return <Sidebar role="admin" title="Quản trị viên" {...props} />
}
