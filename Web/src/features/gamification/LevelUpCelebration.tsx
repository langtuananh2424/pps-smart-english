import { useCallback, useEffect, useRef, useState } from 'react'
import { useAuth } from '../../auth/AuthContext'
import { useMeStats } from '../home/api'
import { allowsMotion } from '../practice/QuestionFeedback'
import { pillPrimary } from '../practice/questions/ui'
import { CamMascot } from './cam/CamMascot'
import { TitleBadge } from './TitleProgress'

const KEY = 'pps.title.seen.v1'
type Seen = Record<string, { title: string; xp: number }>

function readSeen(): Seen {
  try {
    return JSON.parse(localStorage.getItem(KEY) ?? '{}') as Seen
  } catch {
    return {}
  }
}
function writeSeen(seen: Seen) {
  try {
    localStorage.setItem(KEY, JSON.stringify(seen))
  } catch {
    // Trình duyệt chặn storage: chấp nhận có thể ăn mừng lại, không làm hỏng trang.
  }
}

// HV-GAME-03: ăn mừng một lần khi danh hiệu đổi lên. Lần đầu gặp tài khoản trên máy này chỉ ghi nhớ, không bật hộp;
// ghi ngay lúc bật nên tải lại trang không hiện lại. Chỉ gắn ngoài màn làm bài và màn thi (D-190, HV-GAME-14).
export function LevelUpCelebration({ onIdle }: { onIdle?: React.ReactNode } = {}) {
  const { user } = useAuth()
  const stats = useMeStats()
  const [shown, setShown] = useState<string | null>(null)
  const s = stats.data
  useEffect(() => {
    if (!user || !s) return
    const seen = readSeen()
    const id = String(user.id)
    const prev = seen[id]
    seen[id] = { title: s.title, xp: s.xp }
    if (!prev || prev.title !== s.title || prev.xp !== s.xp) writeSeen(seen)
    if (prev && prev.title !== s.title && s.xp > prev.xp) setShown(s.title)
  }, [user, s])
  // onClose ổn định: hộp không chạy lại hiệu ứng (lấy tiêu điểm, confetti) mỗi lần chỉ số tải lại.
  const close = useCallback(() => setShown(null), [])
  // Hộp danh hiệu đi trước; xong mới tới phần ăn mừng khác (huy hiệu) để không chồng hai hộp.
  if (!shown) return <>{onIdle ?? null}</>
  return <LevelUpDialog title={shown} xp={s?.xp ?? 0} onClose={close} />
}

export function LevelUpDialog({ title, xp, onClose }: { title: string; xp: number; onClose: () => void }) {
  return (
    <CelebrationDialog heading="Lên danh hiệu mới!" button="Học tiếp thôi" onClose={onClose}>
      <TitleBadge title={title} className="text-base" />
      <p className="text-base font-semibold text-ink-secondary">
        Bạn đã tích lũy {xp.toLocaleString('vi-VN')} XP. Cam tự hào về bạn lắm!
      </p>
    </CelebrationDialog>
  )
}

// Khung chung cho hộp ăn mừng (danh hiệu, huy hiệu): Cam vui, một nút đóng, confetti nếu cho phép chuyển động.
export function CelebrationDialog({ heading, button: label, onClose, children }: {
  heading: string
  button: string
  onClose: () => void
  children: React.ReactNode
}) {
  const button = useRef<HTMLButtonElement>(null)
  useEffect(() => {
    const opener = document.activeElement as HTMLElement | null
    button.current?.focus({ preventScroll: true })
    // Hộp chỉ có một nút: Tab giữ tiêu điểm trong hộp, Esc đóng (HV-GAME-03, a11y hộp thoại).
    const esc = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose()
      else if (e.key === 'Tab') { e.preventDefault(); button.current?.focus() }
    }
    window.addEventListener('keydown', esc)
    if (allowsMotion()) {
      void import('canvas-confetti').then(({ default: confetti }) => {
        void confetti({ particleCount: 70, spread: 75, origin: { y: 0.45 }, disableForReducedMotion: true })
      }).catch(() => {})
    }
    return () => {
      window.removeEventListener('keydown', esc)
      opener?.focus?.({ preventScroll: true })
    }
  }, [onClose])
  return (
    // Mobile: hộp nằm sát đáy để nút đóng trong tầm ngón cái; desktop: hộp nhỏ giữa màn, không phủ cả màn rộng (HV-GAME-16, 17).
    <div className="fixed inset-0 z-40 flex items-end justify-center bg-black/40 p-3 pb-[max(0.75rem,env(safe-area-inset-bottom))] sm:items-center sm:p-6" onClick={onClose}>
      <div
        role="dialog"
        aria-modal="true"
        aria-labelledby="celebration-title"
        onClick={(e) => e.stopPropagation()}
        className="flex w-full max-w-[400px] flex-col items-center gap-3 rounded-lg border border-line bg-surface p-6 text-center shadow-2xl"
      >
        <div className="size-[120px]"><CamMascot mood="celebrate" labelled /></div>
        <h2 id="celebration-title" className="text-2xl font-black text-ink">{heading}</h2>
        {children}
        <button ref={button} type="button" onClick={onClose} className={`${pillPrimary} mt-1 w-full`}>
          {label}
        </button>
      </div>
    </div>
  )
}
