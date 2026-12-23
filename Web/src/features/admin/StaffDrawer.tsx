import { useEffect, useLayoutEffect, useRef, useState, type RefObject } from 'react'
import { Link } from 'react-router'
import logo from '../../assets/logo-pps.png'
import type { SwapTarget } from '../../layout/ShellFrame'
import type { StaffGroup } from './menu'
import { StaffAccountActions } from './StaffAccount'
import { StaffTree } from './StaffTree'
import { revealActive } from './useNavScroll'

// Thanh trên của điện thoại (<768px): nút ☰ (vùng chạm 48px, SRS 3.1), logo, tên trang hiện tại.
export function StaffMobileBar({
  homeDest,
  pageLabel,
  menuRef,
  onOpen,
}: {
  homeDest: string
  pageLabel: string
  menuRef: RefObject<HTMLButtonElement | null>
  onOpen: () => void
}) {
  return (
    <header className="sticky top-0 z-30 flex items-center gap-2 border-b-2 border-line bg-surface px-2 py-1 md:hidden">
      <button
        ref={menuRef}
        type="button"
        aria-label="Mở menu"
        onClick={onOpen}
        className="flex h-12 w-12 shrink-0 items-center justify-center rounded-md text-ink hover:bg-subtle"
      >
        <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" aria-hidden="true">
          <path d="M4 6h16M4 12h16M4 18h16" />
        </svg>
      </button>
      <Link to={homeDest} className="shrink-0">
        <img src={logo} alt="PPS Smart English" className="h-8 w-auto" />
      </Link>
      <span className="min-w-0 flex-1 truncate text-sm font-extrabold text-ink">{pageLabel}</span>
    </header>
  )
}

const FOCUSABLE = 'a[href],button:not([disabled]),[tabindex]:not([tabindex="-1"])'

// Menu trượt từ trái: cùng cây cha - con, nhóm của trang hiện tại mở sẵn. Chỉ gắn vào DOM khi đang mở.
export function StaffDrawer({
  ariaLabel,
  groups,
  pathname,
  activeId,
  swap,
  security,
  onClose,
  returnFocus,
}: {
  ariaLabel: string
  groups: StaffGroup[]
  pathname: string
  activeId?: string
  swap: SwapTarget | null
  security: string
  onClose: () => void
  returnFocus: RefObject<HTMLButtonElement | null>
}) {
  const [open, setOpen] = useState<Set<string>>(() => new Set(activeId ? [activeId] : []))
  const panel = useRef<HTMLDivElement>(null)
  const closeBtn = useRef<HTMLButtonElement>(null)

  useEffect(() => {
    const trigger = returnFocus.current
    closeBtn.current?.focus()
    const prevOverflow = document.body.style.overflow
    document.body.style.overflow = 'hidden'
    return () => {
      document.body.style.overflow = prevOverflow
      trigger?.focus()
    }
  }, [returnFocus])

  // Khung nhìn rộng ≥768px thì drawer bị ẩn (md:hidden): đóng để trả lại overflow của body.
  useEffect(() => {
    const mq = window.matchMedia?.('(min-width: 768px)')
    if (!mq) return
    const onChange = (e: MediaQueryListEvent) => e.matches && onClose()
    mq.addEventListener('change', onChange)
    return () => mq.removeEventListener('change', onChange)
  }, [onClose])

  const onKeyDown = (e: React.KeyboardEvent) => {
    if (e.key === 'Escape') return onClose()
    if (e.key !== 'Tab') return
    // Giữ Tab trong hộp thoại.
    const els = Array.from(panel.current?.querySelectorAll<HTMLElement>(FOCUSABLE) ?? []).filter((el) => !el.closest('[hidden]'))
    const first = els[0]
    const last = els[els.length - 1]
    if (e.shiftKey && document.activeElement === first) {
      e.preventDefault()
      last?.focus()
    } else if (!e.shiftKey && document.activeElement === last) {
      e.preventDefault()
      first?.focus()
    }
  }

  const nav = useRef<HTMLElement>(null)
  useLayoutEffect(() => revealActive(nav.current), []) // mở hộp thì mục đang chọn phải thấy được

  const toggle = (id: string) =>
    setOpen((cur) => {
      const next = new Set(cur)
      if (!next.delete(id)) next.add(id)
      return next
    })

  return (
    <div className="fixed inset-0 z-50 md:hidden" onKeyDown={onKeyDown}>
      <div data-testid="staff-drawer-backdrop" aria-hidden="true" onClick={onClose} className="absolute inset-0 bg-ink/40" />
      <div
        ref={panel}
        role="dialog"
        aria-modal="true"
        aria-label="Menu điều hướng"
        className="absolute inset-y-0 left-0 flex w-[min(20rem,85vw)] animate-drawer-in flex-col bg-surface px-3 py-3 shadow-2xl"
      >
        <div className="mb-3 flex items-center justify-between">
          <img src={logo} alt="" className="h-8 w-auto" />
          <button
            ref={closeBtn}
            type="button"
            aria-label="Đóng menu"
            onClick={onClose}
            className="flex h-12 w-12 items-center justify-center rounded-md text-xl text-ink-secondary hover:bg-subtle"
          >
            <span aria-hidden="true">✕</span>
          </button>
        </div>
        <nav ref={nav} aria-label={`${ariaLabel} trên điện thoại`} className="staff-scroll min-h-0 flex-1 overflow-y-auto">
          <StaffTree groups={groups} pathname={pathname} open={open} onToggle={toggle} idPrefix="staff-drawer" onNavigate={onClose} />
        </nav>
        <div className="mt-3 flex flex-col gap-1 border-t border-line pt-3">
          <StaffAccountActions swap={swap} security={security} inline onNavigate={onClose} />
        </div>
      </div>
    </div>
  )
}
