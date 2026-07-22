import type { FieldType } from '../types/stadium'

export const fieldTypeLabels: Record<FieldType, string> = {
  FIVE_A_SIDE: 'Sân 5 người',
  SEVEN_A_SIDE: 'Sân 7 người',
  ELEVEN_A_SIDE: 'Sân 11 người',
}

const currencyFormatter = new Intl.NumberFormat('vi-VN', {
  style: 'currency',
  currency: 'VND',
  maximumFractionDigits: 0,
})

export function formatPrice(price?: number | null) {
  return price == null ? 'Liên hệ' : currencyFormatter.format(price)
}

export function formatPriceRange(minPrice?: number | null, maxPrice?: number | null) {
  if (minPrice == null && maxPrice == null) return 'Liên hệ'
  if (minPrice == null) return `Tối đa ${formatPrice(maxPrice)}/giờ`
  if (maxPrice == null || minPrice === maxPrice) return `${formatPrice(minPrice)}/giờ`
  return `${formatPrice(minPrice)} – ${formatPrice(maxPrice)}/giờ`
}

export function formatAddress(parts: Array<string | null | undefined>) {
  return parts.filter((part): part is string => Boolean(part?.trim())).join(', ')
}

export function formatTime(value?: string | null) {
  return value?.slice(0, 5) || '--:--'
}
