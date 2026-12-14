import { useQueryClient } from '@tanstack/react-query'
import { useEffect } from 'react'
import flame from '../../assets/icons/flame.svg'
import { Icon } from '../../components/Icon'
import { useMeStats } from '../home/api'
import type { MeStats } from '../home/types'
import { STATS_KEY, statsBefore, useAttemptXp, type AttemptXp } from './api'
import { titleProgress } from './level'

// Lý do cộng XP theo nguồn ở máy chủ (RetentionListener); nguồn lạ thì ghi chung.
export function xpReason(source: string, highScorePercent: number) {
  if (source === 'EXERCISE') return 'Hoàn thành bài tập'
  if (source === 'EXERCISE_HIGH') return `Điểm từ ${highScorePercent}%`
  return 'Thưởng học tập'
}

interface Props {
  attemptId: number
  ready: boolean // điểm đã hiện (D-147: còn câu AI chưa chốt thì chưa báo gì)
  score?: number | null // đổi khi AI chấm lại xong, để hỏi lại XP thưởng điểm cao
}

// HV-GAME-01, 05: màn kết quả báo "+N XP" kèm lý do, chuỗi ngày vừa giữ và quãng còn lại tới danh hiệu kế.
// Thanh đầu và các thẻ đọc cùng ['me', 'stats'] nên số XP tăng ở mọi nơi mà không cần tải lại.
export function XpEarned({ attemptId, ready, score }: Props) {
  const qc = useQueryClient()
  const xp = useAttemptXp(attemptId, ready, score)
  const total = xp.data?.total
  useEffect(() => {
    if (total != null) void qc.invalidateQueries({ queryKey: STATS_KEY })
  }, [qc, total])
  const stats = useMeStats()
  if (!ready || !xp.data) return null
  return <XpEarnedView xp={xp.data} before={statsBefore(attemptId)} after={stats.data} />
}

export function XpEarnedView({ xp, before, after }: { xp: AttemptXp; before?: MeStats; after?: MeStats }) {
  if (xp.total <= 0) {
    return <p className="text-sm font-semibold text-ink-secondary">Bài này đã nhận XP ở lượt trước. Làm bài mới để nhận thêm XP nhé.</p>
  }
  // Chỉ báo chuỗi khi chắc lượt này làm chuỗi tăng: trước khi nộp hôm nay chưa học, sau khi nộp đã học.
  const streakUp = before && after && !before.activeToday && after.activeToday && after.streakCurrent > 0
  const progress = after && titleProgress(after)
  const levelUp = before && after && before.title !== after.title
  return (
    <section aria-label="XP vừa nhận" className="flex w-full max-w-[360px] flex-col gap-2 rounded-md border-[1.5px] border-line-brand bg-reward-bg/60 p-3 text-left motion-safe:animate-xp-rise">
      <p role="status" className="text-2xl font-black text-reward-fg tabular-nums">+{xp.total} XP</p>
      <ul className="flex flex-col gap-1 text-sm font-bold text-ink">
        {xp.items.map((it) => (
          <li key={it.source} className="flex justify-between gap-3">
            <span>{xpReason(it.source, xp.highScorePercent)}</span>
            <span className="tabular-nums text-reward-fg">+{it.xp}</span>
          </li>
        ))}
      </ul>
      {streakUp && (
        <p className="flex items-center gap-1.5 text-sm font-black text-brand-strong">
          <Icon src={flame} size={16} className="text-brand" />
          {after.streakCurrent === 1 ? 'Bắt đầu chuỗi ngày học mới!' : `Chuỗi ${after.streakCurrent} ngày, giữ vững nhé!`}
        </p>
      )}
      {progress && (
        <p className="text-sm font-semibold text-ink-secondary">
          {levelUp
            ? `Bạn vừa lên danh hiệu ${progress.title}!`
            : progress.nextTitle
              ? `Còn ${progress.remaining.toLocaleString('vi-VN')} XP nữa lên ${progress.nextTitle}.`
              : `Danh hiệu ${progress.title}, cao nhất rồi!`}
        </p>
      )}
    </section>
  )
}
