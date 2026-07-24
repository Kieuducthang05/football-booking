import type { StatusTone } from '../../../components/ui'

export function formatAdminDateTime(value: string) {
  return new Intl.DateTimeFormat('vi-VN', {
    dateStyle: 'short',
    timeStyle: 'short',
  }).format(new Date(value))
}

export function formatAdminDate(value: string) {
  return new Intl.DateTimeFormat('vi-VN', {
    dateStyle: 'medium',
  }).format(new Date(`${value}T00:00:00`))
}

export function formatAdminTime(value: string) {
  return value.slice(0, 5)
}

export function formatAdminCurrency(value: number) {
  return new Intl.NumberFormat('vi-VN', {
    style: 'currency',
    currency: 'VND',
    maximumFractionDigits: 0,
  }).format(value)
}

export function getAdminStatusTone(status: string): StatusTone {
  if (['ACTIVE', 'APPROVED', 'COMPLETED'].includes(status)) return 'success'
  if (['PENDING', 'PENDING_APPROVAL', 'PENDING_PAYMENT', 'PENDING_CONFIRMATION'].includes(status)) {
    return 'warning'
  }
  if (['CONFIRMED'].includes(status)) return 'info'
  if (['BLOCKED', 'DELETED', 'REJECTED', 'CANCELLED', 'EXPIRED', 'INACTIVE'].includes(status)) {
    return 'error'
  }
  return 'neutral'
}
