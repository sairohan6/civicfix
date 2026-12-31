import { api } from './client'

export type NotificationType = 'REPORT_UPDATE' | 'TASK_ASSIGNED' | 'TASK_REMOVED' | 'ISSUE_ALERT'

export interface Notification {
  id: number
  issueId: number | null
  type: NotificationType
  message: string
  read: boolean
  createdAt: string
}

export interface NotificationPage {
  items: Notification[]
  page: number
  totalItems: number
  totalPages: number
}

export async function getNotifications(page: number, signal?: AbortSignal): Promise<NotificationPage> {
  return (await api.get<NotificationPage>('/notifications', { params: { page }, signal })).data
}

export async function getUnreadCount(signal?: AbortSignal): Promise<number> {
  return (await api.get<{ unread: number }>('/notifications/unread-count', { signal })).data.unread
}

export async function markRead(id: number) {
  await api.post(`/notifications/${id}/read`)
}

export async function markAllRead() {
  await api.post('/notifications/read-all')
}
