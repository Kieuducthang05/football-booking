import {
  keepPreviousData,
  useQuery,
  useQueryClient,
} from '@tanstack/react-query'
import { useSessionMutation as useMutation } from '../../../api/useSessionMutation'

import {
  getNotifications,
  getUnreadNotificationCount,
  markAllNotificationsRead,
  markNotificationRead,
} from '../api/notificationApi'
import type {
  NotificationFilters,
  NotificationPage,
} from '../types/notification'

export const notificationQueryKeys = {
  all: ['notifications'] as const,
  lists: () => [...notificationQueryKeys.all, 'list'] as const,
  list: (filters: NotificationFilters) => [
    ...notificationQueryKeys.lists(),
    filters,
  ] as const,
  unreadCount: () => [...notificationQueryKeys.all, 'unread-count'] as const,
}

export function useNotifications(filters: NotificationFilters) {
  return useQuery({
    queryKey: notificationQueryKeys.list(filters),
    queryFn: () => getNotifications(filters),
    placeholderData: keepPreviousData,
  })
}

export function useUnreadNotificationCount() {
  return useQuery({
    queryKey: notificationQueryKeys.unreadCount(),
    queryFn: getUnreadNotificationCount,
    refetchInterval: 30_000,
  })
}

export function useMarkNotificationRead() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: markNotificationRead,
    onSuccess: (updatedNotification) => {
      queryClient.setQueriesData<NotificationPage>(
        { queryKey: notificationQueryKeys.lists() },
        (page) => {
          if (!page) return page

          const content = page.content.map((notification) => (
            notification.id === updatedNotification.id
              ? updatedNotification
              : notification
          ))
          return { ...page, content }
        },
      )
      void queryClient.invalidateQueries({ queryKey: notificationQueryKeys.all })
    },
  })
}

export function useMarkAllNotificationsRead() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: markAllNotificationsRead,
    onSuccess: () => {
      queryClient.setQueryData(notificationQueryKeys.unreadCount(), 0)
      void queryClient.invalidateQueries({ queryKey: notificationQueryKeys.lists() })
    },
  })
}
