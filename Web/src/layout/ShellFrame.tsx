import type { ReactNode } from 'react'
import { Link } from 'react-router'
import { useAuth } from '../auth/AuthContext'
import { useUiSettings } from '../features/settings/settingsStore'

export interface SwapTarget {
  to: string
  label: string
  title: string
}

export function SwapGlyph({ size = 18 }: { size?: number }) {
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.1" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d="M16 3l4 4-4 4" />
      <path d="M20 7H4" />
      <path d="M8 21l-4-4 4-4" />
      <path d="M4 17h16" />
    </svg>
  )
}

export function LockGlyph({ size = 18 }: { size?: number }) {
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.1" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <rect x="4" y="11" width="16" height="10" rx="2" />
      <path d="M8 11V7a4 4 0 0 1 8 0v4" />
    </svg>
  )
}

export function LogoutGlyph({ size = 18 }: { size?: number }) {
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.1" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4" />
      <polyline points="16 17 21 12 16 7" />
      <line x1="21" y1="12" x2="9" y2="12" />
    </svg>
  )
}

export function useCleanLogout() {
  const { logout } = useAuth()
  return () => logout()
}

export function shellDirection(isTop: boolean, position: 'left' | 'right' | 'top', isBookmark = false) {
  if (isBookmark) return 'md:flex-col'
  if (isTop) return 'md:flex-col'
  return position === 'right' ? 'md:flex-row-reverse' : 'md:flex-row'
}

// Khung nội dung dùng chung cho cả khu Học viên và khu Quản trị/Giáo vụ/Giảng dạy để đồng nhất theme, độ rộng và lề vở.
export function ShellMain({
  children,
  bottomFlush = false,
  isBookmark = false,
  innerGap = false,
  topBanner,
  stage = false,
  staff = false,
}: {
  children: ReactNode
  stage?: boolean // màn làm bài (desktop): thẻ trắng viền mỏng bọc "sân" nền trang bo góc, thanh đầu/thanh dưới nằm lọt trong sân
  bottomFlush?: boolean
  isBookmark?: boolean
  innerGap?: boolean
  topBanner?: ReactNode
  staff?: boolean // khu nhân sự: không vẽ đường kẻ lề đỏ của kiểu Sổ tay, vẫn giữ nền chấm/kẻ dòng
}) {
  const ui = useUiSettings()
  const densityPad =
    ui.density === 'compact'
      ? 'px-3 pt-4 md:px-6 md:py-6'
      : ui.density === 'comfortable'
        ? 'px-5 pt-6 md:px-11 md:py-10'
        : 'px-4 pt-5 md:px-9 md:py-8'
  // Lề md: của densityPad viết lại cho điện thoại ngang (land, rộng ≥ md): sân không áp ở đó để thanh dưới không lấn chỗ của Cam nổi
  const landPad =
    ui.density === 'compact' ? 'land:px-6 land:py-6' : ui.density === 'comfortable' ? 'land:px-11 land:py-10' : 'land:px-9 land:py-8'
  // Sân làm bài: mobile giữ lề như cũ (chỉ phần không có md:), desktop lề mỏng md:p-3
  const pad = stage ? `${densityPad.split(' ').filter((c) => !c.startsWith('md:')).join(' ')} md:p-3 ${landPad}` : densityPad

  return (
    <main
      data-shell={staff ? 'staff' : undefined}
      className={`relative flex min-h-dvh min-w-0 flex-1 flex-col bg-surface ${pad} ${bottomFlush ? 'pb-6' : 'pb-24'} ${
        isBookmark
          ? 'w-full rounded-b-xl rounded-tl-xl border border-line shadow-edge-card md:min-h-[calc(100dvh-5rem)]'
          : 'md:min-h-[calc(100dvh-2rem)] md:rounded-xl'
      }`}
    >
      {ui.presetId === 'notebook' && !staff && (
        <span
          aria-hidden="true"
          className="pointer-events-none absolute inset-y-0 left-5 hidden w-[1.5px] bg-[#e5a9a2]/60 md:block"
        />
      )}
      <div
        className={`mx-auto flex w-full flex-1 flex-col ${innerGap ? 'gap-5' : ''} ${stage ? 'md:rounded-lg md:bg-page md:p-3 land:rounded-none land:bg-transparent land:p-0' : ''}`}
        style={{ maxWidth: 'var(--pps-max-width, 1200px)' }}
      >
        {topBanner}
        {children}
      </div>
    </main>
  )
}

export function SidebarFooterActions({
  swap,
  compact = false,
  inline = false,
  security,
}: {
  swap: SwapTarget | null
  compact?: boolean
  inline?: boolean
  /** Đường tới trang Bảo mật tài khoản của khu nhân sự; học viên đi qua Hồ sơ nên không truyền. */
  security?: string
}) {
  const doLogout = useCleanLogout()

  if (inline) {
    return (
      <div className="hidden md:flex md:items-center md:gap-1.5">
        {swap && (
          <Link
            to={swap.to}
            title={swap.title}
            aria-label={swap.title}
            className="flex min-h-10 items-center gap-1.5 rounded-[24px] border border-line bg-surface px-3 py-1.5 text-xs font-extrabold text-ink-secondary transition-colors hover:bg-subtle hover:text-ink"
          >
            <SwapGlyph size={16} />
            <span>{swap.label}</span>
          </Link>
        )}
        <button
          type="button"
          title="Đăng xuất"
          aria-label="Đăng xuất"
          onClick={() => void doLogout()}
          className="flex min-h-10 items-center gap-1.5 rounded-[24px] px-3 py-1.5 text-xs font-extrabold text-danger-fg transition-colors hover:bg-danger-bg/60"
        >
          <LogoutGlyph size={16} />
          <span>Đăng xuất</span>
        </button>
      </div>
    )
  }

  return (
    <div className="hidden md:mt-6 md:flex md:flex-col md:gap-1.5 md:border-t md:border-line md:pt-4">
      {swap && (
        <Link
          to={swap.to}
          title={swap.title}
          aria-label={swap.title}
          className="flex flex-col items-center justify-center gap-1 rounded-[28px] px-1 py-2.5 text-center text-xs font-extrabold leading-4 text-ink-secondary transition-colors hover:bg-subtle hover:text-ink"
        >
          <SwapGlyph size={20} />
          {!compact && <span>{swap.label}</span>}
        </Link>
      )}
      {security && (
        <Link
          to={security}
          title="Bảo mật tài khoản"
          aria-label="Bảo mật tài khoản"
          className="flex flex-col items-center justify-center gap-1 rounded-[28px] px-1 py-2.5 text-center text-xs font-extrabold leading-4 text-ink-secondary transition-colors hover:bg-subtle hover:text-ink"
        >
          <LockGlyph size={20} />
          {!compact && <span>Bảo mật</span>}
        </Link>
      )}
      <button
        type="button"
        title="Đăng xuất"
        aria-label="Đăng xuất"
        onClick={() => void doLogout()}
        className="flex flex-col items-center justify-center gap-1 rounded-[28px] px-1 py-2.5 text-center text-xs font-extrabold leading-4 text-danger-fg transition-colors hover:bg-danger-bg/60"
      >
        <LogoutGlyph size={20} />
        {!compact && <span>Đăng xuất</span>}
      </button>
    </div>
  )
}
