import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import flame from '../../assets/icons/flame.svg'
import play from '../../assets/icons/play.svg'
import check from '../../assets/icons/check.svg'
import exercises from '../../assets/icons/nav-exercises.svg'
import star from '../../assets/icons/star.svg'
import { api } from '../../lib/api'

export type BadgeMetric = 'STREAK_BEST' | 'LESSONS' | 'TOPICS' | 'EXERCISES' | 'PERFECT_SCORES'
export interface Badge {
  code: string
  name: string
  description: string // cách đạt, hiện cả khi chưa đạt (HV-GAME-07)
  metric: BadgeMetric | string
  threshold: number
  progress: number
  earned: boolean
  earnedAt: string | null
  seen: boolean
}
export interface Badges {
  badges: Badge[]
  earnedCount: number
}

export const BADGES_KEY = ['me', 'badges'] as const

// Máy chủ xét và trao huy hiệu ngay trong lần đọc này, nên mở danh sách là thấy cả huy hiệu của tiến độ cũ.
export const useBadges = () => useQuery({ queryKey: BADGES_KEY, queryFn: () => api<Badges>('/me/badges') })

export function useMarkBadgesSeen() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: () => api<void>('/me/badges/seen', { method: 'POST' }),
    onSuccess: () => qc.setQueryData<Badges>(BADGES_KEY, (old) =>
      old && { ...old, badges: old.badges.map((b) => (b.earned ? { ...b, seen: true } : b)) }),
  })
}

const ICONS: Record<string, string> = { STREAK_BEST: flame, LESSONS: play, TOPICS: check, EXERCISES: exercises, PERFECT_SCORES: star }
export const badgeIcon = (metric: string) => ICONS[metric] ?? star

const UNITS: Record<string, string> = { STREAK_BEST: 'ngày', LESSONS: 'bài', TOPICS: 'Topic', EXERCISES: 'bộ', PERFECT_SCORES: 'bộ' }
export const progressLabel = (b: Badge) => `${b.progress.toLocaleString('vi-VN')}/${b.threshold.toLocaleString('vi-VN')} ${UNITS[b.metric] ?? ''}`.trim()
