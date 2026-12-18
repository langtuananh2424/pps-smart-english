import { useEffect, useRef, useState, type KeyboardEvent } from 'react'
import { Link } from 'react-router'
import { useAuth } from '../../auth/AuthContext'
import { LockGlyph, SwapGlyph, type SwapTarget } from '../../layout/ShellFrame'

const ITEM = 'flex min-h-12 items-center gap-3 rounded-md px-3 text-[15px] font-semibold text-ink transition-colors hover:bg-brand-soft hover:text-brand-strong md:min-h-11'

function Avatar({ name }: { name: string }) {
  const initial = Array.from(name.trim())[0]?.toUpperCase() ?? '?'
  return (
    <span aria-hidden="true" className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-brand text-[15px] font-black text-white">
      {initial}
    </span>
  )
}

// Mục của menu tài khoản: Bảo mật, và đổi sang giao diện Học viên khi có quyền (D-186).
function AccountLinks({ swap, security, onNavigate, role }: { swap: SwapTarget | null; security: string; onNavigate?: () => void; role?: 'menuitem' }) {
  return (
    <>
      <Link to={security} role={role} onClick={onNavigate} className={ITEM}>
        <LockGlyph size={20} />
        Bảo mật
      </Link>
      {swap && (
        <Link to={swap.to} role={role} onClick={onNavigate} className={ITEM}>
          <SwapGlyph size={20} />
          {swap.title}
        </Link>
      )}
    </>
  )
}

/**
 * Thẻ người dùng ở chân sidebar: avatar chữ cái đầu, tên, vai trò. Bấm mở menu nhỏ (Bảo mật, Học viên).
 * `inline` (menu trượt điện thoại) hiện thẳng các mục thay vì popover.
 * Hiện tên vai trò (roleName); thiếu thì dùng mã role.
 */
export function StaffUserCard({
  swap,
  security,
  collapsed = false,
  inline = false,
  popLeft = false,
  onNavigate,
}: {
  swap: SwapTarget | null
  security: string
  collapsed?: boolean
  inline?: boolean
  popLeft?: boolean
  onNavigate?: () => void
}) {
  const { user } = useAuth()
  const name = user?.displayName ?? ''
  const roleLabel = user?.roleName ?? user?.role
  const [open, setOpen] = useState(false)
  const wrap = useRef<HTMLDivElement>(null)
  const card = useRef<HTMLButtonElement>(null)
  const menu = useRef<HTMLDivElement>(null)

  const close = (refocus: boolean) => {
    setOpen(false)
    if (refocus) card.current?.focus()
  }

  useEffect(() => {
    if (!open) return
    menu.current?.querySelector<HTMLElement>('[role="menuitem"]')?.focus()
    const onDown = (e: MouseEvent) => !wrap.current?.contains(e.target as Node) && setOpen(false)
    document.addEventListener('mousedown', onDown)
    return () => document.removeEventListener('mousedown', onDown)
  }, [open])

  if (inline) {
    return (
      <div className="flex flex-col gap-1">
        <div className="flex items-center gap-3 px-3 py-1">
          <Avatar name={name} />
          <span className="min-w-0">
            <span className="block truncate text-[15px] font-extrabold text-ink">{name}</span>
            {roleLabel && <span className="block truncate text-[13px] font-semibold text-ink-secondary">{roleLabel}</span>}
          </span>
        </div>
        <AccountLinks swap={swap} security={security} onNavigate={onNavigate} />
      </div>
    )
  }

  const onKeyDown = (e: KeyboardEvent) => {
    if (e.key === 'Escape' && open) {
      e.stopPropagation()
      return close(true)
    }
    if (e.key !== 'ArrowDown' && e.key !== 'ArrowUp') return
    const items = Array.from(menu.current?.querySelectorAll<HTMLElement>('[role="menuitem"]') ?? [])
    if (!items.length) return
    e.preventDefault()
    const i = items.indexOf(document.activeElement as HTMLElement)
    items[(i + (e.key === 'ArrowDown' ? 1 : -1) + items.length) % items.length].focus()
  }

  return (
    <div
      ref={wrap}
      className="relative"
      onKeyDown={onKeyDown}
      onBlur={(e) => {
        // Focus rời thẻ và menu (Tab) thì đóng, không để popover mở lơ lửng.
        if (open && !e.currentTarget.contains(e.relatedTarget as Node | null)) setOpen(false)
      }}
    >
      <button
        ref={card}
        type="button"
        aria-haspopup="menu"
        aria-expanded={open}
        aria-label={collapsed ? `Tài khoản ${name}` : undefined}
        title={collapsed ? name : undefined}
        onClick={() => setOpen((v) => !v)}
        className={`flex w-full items-center rounded-md text-left transition-colors hover:bg-subtle ${
          collapsed ? 'justify-center py-1' : 'min-h-12 gap-3 px-2 py-1'
        }`}
      >
        <Avatar name={name} />
        {!collapsed && (
          <span className="min-w-0 flex-1">
            <span className="block truncate text-[15px] font-extrabold text-ink">{name}</span>
            {roleLabel && <span className="block truncate text-[13px] font-semibold text-ink-secondary">{roleLabel}</span>}
          </span>
        )}
      </button>
      {open && (
        <div
          ref={menu}
          role="menu"
          aria-label="Tài khoản"
          className={`shadow-edge-card absolute bottom-full z-40 mb-2 w-64 rounded-lg border-[1.5px] border-line bg-surface p-1.5 ${
            collapsed ? (popLeft ? 'right-0' : 'left-0') : 'left-0 right-0 w-auto'
          }`}
        >
          <AccountLinks swap={swap} security={security} role="menuitem" onNavigate={() => close(false)} />
        </div>
      )}
    </div>
  )
}
