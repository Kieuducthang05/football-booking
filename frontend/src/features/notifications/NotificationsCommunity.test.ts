import { describe, expect, it } from 'vitest'

import { getDirectDestination } from './pages/NotificationsPage'
import type { Notification } from './types/notification'

describe('community notification routing', () => {
  it('opens the referenced community post for every authenticated role', () => {
    const notification: Notification = {
      id: 1,
      type: 'POST_COMMENTED',
      title: 'Bình luận mới',
      message: 'Bài viết của bạn có bình luận mới.',
      referenceType: 'COMMUNITY_POST',
      referenceId: 72,
      readAt: null,
      createdAt: '2026-07-28T10:00:00Z',
    }

    expect(getDirectDestination(notification, 'CUSTOMER')).toBe('/community/posts/72')
    expect(getDirectDestination(notification, 'OWNER')).toBe('/community/posts/72')
    expect(getDirectDestination(notification, 'ADMIN')).toBe('/community/posts/72')
  })
})
