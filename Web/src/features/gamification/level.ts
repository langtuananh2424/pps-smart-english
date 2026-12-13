import type { MeStats } from '../home/types'

export interface TitleProgress {
  title: string
  nextTitle: string | null
  pct: number // 0..100, phần đã đi từ mốc danh hiệu hiện tại tới mốc kế
  remaining: number // XP còn thiếu tới danh hiệu kế; 0 khi đã cao nhất
}

// HV-GAME-02: thanh tiến độ tính từ mốc danh hiệu hiện tại (titleXp), không từ 0, để lên hạng xong thanh bắt đầu lại.
export function titleProgress(s: Pick<MeStats, 'xp' | 'title' | 'nextTitle' | 'nextTitleXp' | 'titleXp'>): TitleProgress {
  if (s.nextTitle == null || s.nextTitleXp == null) return { title: s.title, nextTitle: null, pct: 100, remaining: 0 }
  const floor = Math.min(s.titleXp ?? 0, s.nextTitleXp)
  const span = Math.max(1, s.nextTitleXp - floor)
  const pct = Math.round(Math.min(1, Math.max(0, (s.xp - floor) / span)) * 100)
  return { title: s.title, nextTitle: s.nextTitle, pct, remaining: Math.max(0, s.nextTitleXp - s.xp) }
}
