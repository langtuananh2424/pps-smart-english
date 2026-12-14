import { useQueryClient } from '@tanstack/react-query'
import { useEffect } from 'react'
import { STATS_KEY, useLessonXp } from './api'

// HV-GAME-01: thẻ "Xem xong bài" báo +XP khi bài vừa được cộng trong lần xem này. Bài đã xem xong từ trước thì không
// báo lại; chưa có XP hoặc lỗi thì im lặng để không che nút học tiếp.
export function LessonXp({ lessonId, justFinished }: { lessonId: number; justFinished: boolean }) {
  const qc = useQueryClient()
  const q = useLessonXp(lessonId, justFinished)
  const xp = q.data?.xp ?? 0
  useEffect(() => {
    if (xp > 0) void qc.invalidateQueries({ queryKey: STATS_KEY })
  }, [qc, xp])
  if (!justFinished || xp <= 0) return null
  return (
    <p role="status" className="inline-flex w-fit items-center gap-1 rounded-full bg-reward-bg px-3 py-1 text-sm font-black tabular-nums text-reward-fg motion-safe:animate-xp-rise">
      +{xp} XP · Hoàn thành bài giảng
    </p>
  )
}
