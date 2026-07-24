import type { UserRole } from './types'

export function getDefaultAuthenticatedPath(role: UserRole): string {
  if (role === 'ADMIN') {
    return '/admin'
  }

  if (role === 'OWNER') {
    return '/owner'
  }

  return '/account'
}
