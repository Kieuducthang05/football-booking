import { apiClient } from '../../../api/apiClient'
import type {
  Notification,
  NotificationFilters,
  NotificationPage,
} from '../types/notification'

export async function getNotifications(filters: NotificationFilters) {
  const response = await apiClient.get<NotificationPage>('/api/notifications', {
    params: filters,
  })

  return response.data
}

export async function getUnreadNotificationCount() {
  const response = await apiClient.get<{ unreadCount: number }>(
    '/api/notifications/unread-count',
  )

  return response.data.unreadCount
}

export async function markNotificationRead(notificationId: number) {
  const response = await apiClient.patch<Notification>(
    `/api/notifications/${notificationId}/read`,
  )

  return response.data
}

export async function markAllNotificationsRead() {
  const response = await apiClient.patch<{ updatedCount: number }>(
    '/api/notifications/read-all',
  )

  return response.data.updatedCount
}
