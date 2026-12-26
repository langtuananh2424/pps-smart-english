import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api, postJson } from '../../lib/api'
import { STATS_KEY } from '../gamification/api'

// FR-AI-05, D-238: lưu "đã luyện" và điểm cao nhất của từng mục giải nghĩa; mỗi lượt cộng XP cố định.
export interface WordProgress {
  glossaryId: number
  practiced: boolean
  bestScore: number | null
  attempts: number
}

export interface AttemptSaved {
  glossaryId: number
  bestScore: number
  attempts: number
  /** XP lượt này nhận được. */
  xp: number
}

export const wordProgressKey = (glossaryId: number) => ['me', 'pronunciation', 'word', glossaryId] as const

export const useWordProgress = (glossaryId: number) =>
  useQuery({
    queryKey: wordProgressKey(glossaryId),
    queryFn: () => api<WordProgress>(`/me/pronunciation/words/${glossaryId}`),
    retry: false, // chỉ để hiện điểm cao nhất; lỗi thì bỏ qua
  })

export function useSaveAttempt(glossaryId: number) {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: (score: number) => postJson<AttemptSaved>('/me/pronunciation/attempts', { glossaryId, score }),
    onSuccess: (r) => {
      qc.setQueryData<WordProgress>(wordProgressKey(glossaryId), { glossaryId, practiced: true, bestScore: r.bestScore, attempts: r.attempts })
      // Thanh XP/chuỗi ngày đọc ['me', 'stats'].
      if (r.xp > 0) void qc.invalidateQueries({ queryKey: STATS_KEY })
    },
  })
}
