import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../lib/api'

// payload.url là đường dẫn web do backend tính (D-92); thông báo cũ có thể thiếu.
export interface NotificationItem {
  id: number
  type: 'STREAK_REMINDER' | 'WRITING_GRADED' | 'EXERCISE_GRADED'
  payload: { title?: string; body?: string; url?: string }
  createdAt: string
  readAt: string | null
}

// Thông báo EXERCISE_GRADED chưa đọc mới nhất (D-149), lấy từ trang đầu của danh sách (mới nhất trước).
export const useGradedNotice = () => {
  const { data } = useNotifications()
  return data?.pages[0]?.data.find((n) => n.type === 'EXERCISE_GRADED' && n.readAt === null) ?? null
}

// Một khóa chung cho chuông ở trang chủ và màn Thông báo.
const unreadKey = ['me', 'unread'] as const
const listKey = ['me', 'notifications'] as const

export const useUnreadCount = () =>
  useQuery({ queryKey: unreadKey, queryFn: () => api<{ count: number }>('/me/notifications/unread-count') })

export const useNotifications = () =>
  useInfiniteQuery({
    queryKey: listKey,
    queryFn: ({ pageParam }) =>
      api<{ data: NotificationItem[]; nextCursor: string | null }>(
        `/me/notifications?limit=20${pageParam ? `&cursor=${pageParam}` : ''}`,
      ),
    initialPageParam: '',
    getNextPageParam: (last) => last.nextCursor ?? undefined,
  })

function useReadMutation<V>(fn: (v: V) => Promise<unknown>) {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: fn,
    onSuccess: () => Promise.all([qc.invalidateQueries({ queryKey: listKey }), qc.invalidateQueries({ queryKey: unreadKey })]),
  })
}

export const useMarkRead = () => useReadMutation((id: number) => api(`/me/notifications/${id}/read`, { method: 'POST' }))
export const useMarkAllRead = () => useReadMutation(() => api('/me/notifications/read-all', { method: 'POST' }))

interface NotificationSetting {
  group: 'REMINDERS' | 'GRADING' | 'CLASS' | 'SUPPORT'
  label: string
  enabled: boolean
}

const settingsPath = '/me/notification-settings'

export function useNotificationSettings(userId: number | undefined) {
  const qc = useQueryClient()
  const queryKey = ['me', 'notification-settings', userId] as const
  const settings = useQuery({
    queryKey,
    enabled: userId !== undefined,
    queryFn: ({ signal }) => api<NotificationSetting[]>(settingsPath, { signal }),
  })
  const save = useMutation({
    mutationKey: queryKey,
    mutationFn: (setting: Pick<NotificationSetting, 'group' | 'enabled'>) =>
      api<NotificationSetting[]>(settingsPath, { method: 'PUT', body: JSON.stringify(setting) }),
    onSuccess: async (data) => {
      await qc.cancelQueries({ queryKey })
      qc.setQueryData<NotificationSetting[]>(queryKey, (previous) => previous ? data : undefined)
    },
  })
  return { settings, save }
}
