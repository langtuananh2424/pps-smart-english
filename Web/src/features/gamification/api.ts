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

// Ảnh chụp chỉ số ngay trước khi nộp, để màn kết quả biết lượt này vừa giữ hay mở chuỗi ngày (HV-GAME-05).
const before = new Map<number, MeStats>()
export const rememberStatsBefore = (attemptId: number, stats: MeStats | undefined) => {
  if (stats) before.set(attemptId, stats)
}
export const statsBefore = (attemptId: number) => before.get(attemptId)
