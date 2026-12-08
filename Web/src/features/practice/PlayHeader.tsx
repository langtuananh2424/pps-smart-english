import { useContext } from 'react'
import { Link } from 'react-router'
import logo from '../../assets/logo-pps.png'
import { SMALL, useMedia } from '../ielts/useMedia'
import { QuickSettingsContext } from '../../layout/quickSettings'
import { pillNeutral } from './questions/ui'
import { useBackTo } from './useBackTo'
import type { DraftStatus } from './useDraft'
import { formatClock } from './useCountdown'

// Mobile chật: bỏ tiền tố trước dấu " · " đầu tiên ("Luyện tập · Tên bài" → "Tên bài").
export const shortTitle = (t: string) => (t.includes(' · ') ? t.slice(t.indexOf(' · ') + 3) : t)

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
  camSlot?: (el: HTMLDivElement | null) => void // mobile: Cam nằm ở đây thay vì nổi trên thanh dưới
}

// Thanh đầu bài (Figma 10.39): quay lại, logo (desktop), tên bộ; bên phải đồng hồ và nút tạm dừng.
export function PlayHeader({ title, secondsLeft, draft, canPause, paused, onPause, back: backProp, camSlot }: Props) {
  const backTo = useBackTo()
  const small = useMedia(SMALL)
  const back: NonNullable<Props['back']> = backProp ?? backTo
  const openQuick = useContext(QuickSettingsContext) // mobile: không còn thanh tab nên mở Cài đặt nhanh từ đây
  const backCls = 'grid size-11 shrink-0 place-items-center rounded-[10px] border border-line bg-input text-2xl font-extrabold leading-none text-brand-strong'
  return (
    <header className="sticky top-0 z-20 flex h-[68px] items-center justify-between gap-3 rounded-lg border border-line bg-surface px-4 md:h-[72px] md:px-7">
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
        <img src={logo} alt="PPS Smart English" className="hidden h-[29px] w-auto md:block" />
        <h1 title={title} className="min-w-0 text-[15px] font-black leading-5 text-ink line-clamp-2 md:line-clamp-none md:truncate md:text-lg md:leading-6">{small ? shortTitle(title) : title}</h1>
      </div>
      <div className="flex shrink-0 items-center gap-3">
        {/* Mobile chật: chỉ hiện khi lưu lỗi hoặc đang lưu trên máy, còn lại vẫn đọc được bằng trình đọc màn hình */}
        <span role="status" className={`text-xs font-extrabold ${draft === 'failed' ? 'text-danger' : 'text-ink-muted'} ${draft === 'failed' || draft === 'offline' ? '' : 'max-md:sr-only'}`}>
          {draftText[draft]}
        </span>
        {openQuick && (
          <button type="button" onClick={openQuick} aria-label="Cài đặt nhanh" title="Cài đặt nhanh" className="grid size-10 shrink-0 place-items-center rounded-[10px] border border-line bg-input text-ink-secondary hover:border-line-brand hover:text-ink md:hidden">
            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
              <circle cx="12" cy="12" r="3" />
              <path d="M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 1 1-2.83 2.83l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 1 1-4 0v-.09a1.65 1.65 0 0 0-1-1.51 1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 1 1-2.83-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82 1.65 1.65 0 0 0-1.51-1H3a2 2 0 1 1 0-4h.09a1.65 1.65 0 0 0 1.51-1 1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 1 1 2.83-2.83l.06.06a1.65 1.65 0 0 0 1.82.33h0a1.65 1.65 0 0 0 1-1.51V3a2 2 0 1 1 4 0v.09a1.65 1.65 0 0 0 1 1.51h0a1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 1 1 2.83 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82v0a1.65 1.65 0 0 0 1.51 1H21a2 2 0 1 1 0 4h-.09a1.65 1.65 0 0 0-1.51 1z" />
            </svg>
          </button>
        )}
        {secondsLeft != null && (
          <span aria-label="Thời gian còn lại" className="rounded-full bg-subtle px-3.5 py-2 text-sm font-black tabular-nums text-brand-ink">
            {formatClock(secondsLeft)}
          </span>
        )}
        {camSlot && <div ref={camSlot} className="empty:hidden md:hidden" />}
        {canPause && !paused && (
          <button type="button" onClick={onPause} className={`${pillNeutral} !h-11 !text-sm`}>
            Tạm dừng
          </button>
        )}
      </div>
    </header>
  )
}
