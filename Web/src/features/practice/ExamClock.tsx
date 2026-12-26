import { useEffect, useRef, useState } from 'react'
import { formatClock } from './useCountdown'

const WARNINGS = [60, 300] // giây; nhỏ trước để lần vượt ngưỡng 1 phút không bị báo nhầm thành 5 phút

const warningText = (sec: number) => `Còn ${Math.round(sec / 60)} phút`

// Đồng hồ làm bài có nhắc giờ: dưới 5 phút đổi màu vàng, dưới 1 phút đổi màu đỏ, và báo một lần khi vừa qua mỗi mốc
// (hiện chữ vài giây cho người nhìn, đọc qua aria-live cho trình đọc màn hình). Mở bài khi đã dưới mốc thì không báo.
export function ExamClock({ secondsLeft, className = '' }: { secondsLeft: number; className?: string }) {
  const prev = useRef(secondsLeft)
  const [notice, setNotice] = useState<string | null>(null)

  useEffect(() => {
    const before = prev.current
    prev.current = secondsLeft
    const crossed = WARNINGS.find((t) => before > t && secondsLeft <= t)
    if (crossed != null) setNotice(warningText(crossed))
  }, [secondsLeft])

  // Hẹn giờ ẩn riêng theo lời nhắc: đồng hồ đổi mỗi giây không được hủy hẹn này.
  useEffect(() => {
    if (!notice) return
    const id = setTimeout(() => setNotice(null), 5000)
    return () => clearTimeout(id)
  }, [notice])

  const tone = secondsLeft <= 60 ? 'bg-danger-bg text-danger-fg' : secondsLeft <= 300 ? 'bg-reward-bg text-reward-fg' : 'bg-subtle text-brand-ink'
  return (
    <span className="relative inline-flex items-center">
      <span role="timer" aria-label="Thời gian còn lại" className={`rounded-full px-3.5 py-2 text-sm font-black tabular-nums transition-colors ${tone} ${className}`}>
        {formatClock(secondsLeft)}
      </span>
      <span aria-live="assertive" className="sr-only">{notice ?? ''}</span>
      {notice && (
        <span aria-hidden="true" className="absolute right-0 top-full z-20 mt-1.5 whitespace-nowrap rounded-md bg-ink px-2.5 py-1 text-xs font-extrabold text-white shadow-edge-card motion-safe:animate-xp-rise">
          {notice}
        </span>
      )}
    </span>
  )
}
