import { useQuery } from '@tanstack/react-query'
import { api } from '../../lib/api'
import type { MeStats } from '../home/types'

export type XpSource = 'EXERCISE' | 'EXERCISE_HIGH'
export interface AttemptXp {
  items: { source: XpSource | string; xp: number }[]
  total: number
  highScorePercent: number
}

export const STATS_KEY = ['me', 'stats'] as const

// XP lượt vừa nộp (HV-GAME-01). Lỗi thì màn kết quả bỏ qua khối XP, không chặn điểm.
export const useAttemptXp = (attemptId: number, enabled: boolean, pollKey?: unknown) =>
  useQuery({
    queryKey: ['me', 'xp', 'attempt', attemptId, pollKey],
    queryFn: () => api<AttemptXp>(`/me/xp/attempts/${attemptId}`),
    enabled,
    retry: false,
    staleTime: Infinity,
  })

// XP bài giảng vừa xem xong (HV-GAME-01). Máy chủ cộng XP ngay sau khi ghi nhận xem xong, nhưng lần báo tiến độ cuối
// có thể về sau lần hỏi đầu, nên hỏi lại vài lần cách 2 giây rồi thôi.
export const LESSON_XP_TRIES = 5
export const useLessonXp = (lessonId: number, enabled: boolean) =>
  useQuery({
    queryKey: ['me', 'xp', 'lesson', lessonId],
    queryFn: () => api<{ xp: number }>(`/me/xp/lessons/${lessonId}`),
    enabled,
    retry: false,
    staleTime: Infinity,
    refetchInterval: (q) => (q.state.data?.xp || q.state.dataUpdateCount >= LESSON_XP_TRIES ? false : 2000),
  })

// Ảnh chụp chỉ số ngay trước khi nộp, để màn kết quả biết lượt này vừa giữ hay mở chuỗi ngày (HV-GAME-05).
const before = new Map<number, MeStats>()
export const rememberStatsBefore = (attemptId: number, stats: MeStats | undefined) => {
  if (stats) before.set(attemptId, stats)
}
export const statsBefore = (attemptId: number) => before.get(attemptId)
