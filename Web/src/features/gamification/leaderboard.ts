import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../lib/api'

export interface LeaderboardEntry {
  rank: number
  name: string
  title: string | null // null khi người đó ẩn tên
  weekXp: number
  me: boolean
}
export interface Leaderboard {
  scope: 'ALL' | 'CLASS'
  classId: number | null
  weekStart: string
  weekEnd: string
  entries: LeaderboardEntry[]
  me: { rank: number | null; weekXp: number; hidden: boolean }
  classes: { id: number; name: string }[]
}

const query = (classId: number | null) => (classId == null ? '' : `?scope=CLASS&classId=${classId}`)

// HV-GAME-08: XP tuần, toàn hệ thống hoặc trong một lớp đang học.
export const useLeaderboard = (classId: number | null) =>
  useQuery({ queryKey: ['me', 'leaderboard', classId], queryFn: () => api<Leaderboard>(`/me/leaderboard${query(classId)}`) })

export function useLeaderboardVisibility() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: (hidden: boolean) => api<void>('/me/leaderboard/visibility', { method: 'PUT', body: JSON.stringify({ hidden }) }),
    onSuccess: () => qc.invalidateQueries({ queryKey: ['me', 'leaderboard'] }),
  })
}
