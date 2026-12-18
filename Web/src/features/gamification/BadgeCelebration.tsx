import { useCallback, useEffect, useRef, useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { useMeStats } from '../home/api'
import { BadgeMedal } from './Badges'
import { BADGES_KEY, useBadges, useMarkBadgesSeen } from './badgeData'
import { CelebrationDialog, LevelUpCelebration } from './LevelUpCelebration'

const MAX_SHOWN = 3

// HV-GAME-07: báo huy hiệu mới đạt một lần. Máy chủ giữ cờ "đã xem" nên đổi máy cũng không báo lại.
export function BadgeCelebration() {
  const qc = useQueryClient()
  const stats = useMeStats()
  const badges = useBadges()
  const seen = useMarkBadgesSeen()
  const xp = stats.data?.xp
  const lastXp = useRef(xp)
  // XP đổi nghĩa là vừa học xong một phần: đọc lại huy hiệu để bắt huy hiệu mới.
  useEffect(() => {
    if (xp == null) return
    if (lastXp.current != null && lastXp.current !== xp) void qc.invalidateQueries({ queryKey: BADGES_KEY })
    lastXp.current = xp
  }, [xp, qc])
  // Đóng là ẩn ngay trên máy; lưu "đã xem" lỗi mạng thì lần tải sau báo lại, không kẹt hộp.
  const [dismissed, setDismissed] = useState<string[]>([])
  const fresh = badges.data?.badges.filter((b) => b.earned && !b.seen && !dismissed.includes(b.code)) ?? []
  const codes = fresh.map((b) => b.code).join(',')
  const { mutate } = seen
  const close = useCallback(() => {
    setDismissed((d) => [...d, ...codes.split(',')])
    mutate()
  }, [codes, mutate])
  if (fresh.length === 0) return null
  const more = fresh.length - MAX_SHOWN
  return (
    <CelebrationDialog heading={fresh.length === 1 ? 'Huy hiệu mới!' : `${fresh.length} huy hiệu mới!`} button="Tuyệt quá" onClose={close}>
      <ul className="flex flex-col gap-2 self-stretch text-left">
        {fresh.slice(0, MAX_SHOWN).map((b) => (
          <li key={b.code} className="flex items-center gap-3 rounded-md bg-reward-bg p-2">
            <BadgeMedal badge={b} />
            <span className="flex flex-col">
              <span className="text-base font-black text-ink">{b.name}</span>
              <span className="text-sm font-semibold text-ink-secondary">{b.description}</span>
            </span>
          </li>
        ))}
      </ul>
      {more > 0 && <p className="text-sm font-bold text-ink-secondary">Và {more} huy hiệu khác trong Hồ sơ.</p>}
    </CelebrationDialog>
  )
}

// Gắn một chỗ trong khung trang: danh hiệu trước, huy hiệu sau.
export function Celebrations() {
  return <LevelUpCelebration onIdle={<BadgeCelebration />} />
}
