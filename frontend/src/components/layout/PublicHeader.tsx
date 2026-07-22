import { navigationByRole } from '../../config/navigation'
import { Brand } from './Brand'
import { NavigationLinks } from './NavigationLinks'

export function PublicHeader() {
  return (
    <header className="site-header">
      <div className="site-header__inner">
        <Brand />
        <NavigationLinks className="header-nav" items={navigationByRole.public} />
        <div className="header-actions">
          <a className="button button--ghost" href="/login">Đăng nhập</a>
          <a className="button" href="/register">Đăng ký</a>
        </div>
      </div>
    </header>
  )
}
