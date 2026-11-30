import { useState } from 'react'
import { Link } from 'react-router'
import logo from '../../assets/logo-pps.png'
import { pillNeutral } from './questions/ui'
import { isSfxMuted, setSfxMuted } from './sfx'
import type { DraftStatus } from './useDraft'
import { formatClock } from './useCountdown'

const draftText: Record<DraftStatus, string> = { idle: '', saving: 'Đang lưu…', saved: 'Đã lưu', failed: 'Lưu thất bại', offline: 'Đang lưu trên máy' }

interface Props {
  title: string
  secondsLeft: number | null
  draft: DraftStatus
  canPause: boolean
  paused: boolean
  onPause: () => void
  // Mặc định về danh sách bài tập; màn khác (kiểm tra đầu vào) đặt đích riêng.
  back?: { to: string; label: string; onClick?: () => void }
  showSfx?: boolean
}

// Thanh đầu bài (Figma 10.39): quay lại, logo, tên bộ; bên phải đồng hồ và nút tạm dừng.
export function PlayHeader({ title, secondsLeft, draft, canPause, paused, onPause, back = { to: '/bai-tap', label: 'Về danh sách bài tập' }, showSfx = false }: Props) {
  const [muted, setMuted] = useState(() => isSfxMuted())
  const toggleMute = () => {
    const next = !muted
    setMuted(next)
    setSfxMuted(next)
  }
  const backCls = 'grid size-11 shrink-0 place-items-center rounded-[10px] border border-line bg-input text-2xl font-extrabold leading-none text-brand-strong'
  return (
    <header className="sticky top-0 z-20 flex h-[68px] items-center justify-between gap-3 border-b border-line bg-surface px-4 md:h-[72px] md:px-7">
      <div className="flex min-w-0 items-center gap-2 md:gap-3.5">
        {back.onClick ? (
          <button type="button" onClick={back.onClick} aria-label={back.label} className={backCls}>
            ‹
          </button>
        ) : (
          <Link to={back.to} aria-label={back.label} className={backCls}>
            ‹
          </Link>
        )}
        <img src={logo} alt="PPS Smart English" className="h-[22px] w-auto md:h-[29px]" />
        <h1 className="hidden truncate text-lg font-black leading-6 text-ink md:block">{title}</h1>
      </div>
      <div className="flex shrink-0 items-center gap-3">
        <span role="status" className={`text-xs font-extrabold ${draft === 'failed' ? 'text-danger' : 'text-ink-muted'}`}>
          {draftText[draft]}
        </span>
        {showSfx && (
          <button
            type="button"
            onClick={toggleMute}
            aria-pressed={!muted}
            aria-label={muted ? 'Bật âm thanh hiệu ứng' : 'Tắt âm thanh hiệu ứng'}
            title={muted ? 'Bật âm thanh' : 'Tắt âm thanh'}
            className="grid size-10 shrink-0 place-items-center rounded-[10px] border border-line bg-input text-ink-secondary hover:border-line-brand hover:text-ink"
          >
            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
              <path d="M11 5L6 9H2v6h4l5 4V5z" />
              {muted ? (
                <path d="M22 9l-6 6M16 9l6 6" />
              ) : (
                <>
                  <path d="M15.54 8.46a5 5 0 0 1 0 7.07" />
                  <path d="M19.07 4.93a10 10 0 0 1 0 14.14" />
                </>
              )}
            </svg>
          </button>
        )}
        {secondsLeft != null && (
          <span aria-label="Thời gian còn lại" className="rounded-full bg-subtle px-3.5 py-2 text-sm font-black tabular-nums text-brand-ink">
            {formatClock(secondsLeft)}
          </span>
        )}
        {canPause && !paused && (
          <button type="button" onClick={onPause} className={`${pillNeutral} !h-11 !text-sm`}>
            Tạm dừng
          </button>
        )}
      </div>
    </header>
  )
}
