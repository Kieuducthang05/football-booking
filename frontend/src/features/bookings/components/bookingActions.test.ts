import { describe, expect, it } from 'vitest'

import { canCancelBooking } from './bookingActions'

describe('canCancelBooking', () => {
  it.each([
    'PENDING_PAYMENT',
    'PENDING_CONFIRMATION',
    'CONFIRMED',
  ] as const)('allows the backend cancellable status %s', (status) => {
    expect(canCancelBooking(status)).toBe(true)
  })

  it.each([
    'COMPLETED',
    'CANCELLED',
    'REJECTED',
    'EXPIRED',
  ] as const)('hides cancel for the backend terminal status %s', (status) => {
    expect(canCancelBooking(status)).toBe(false)
  })
})
