import { useEffect, useRef, useState } from 'react'
import { Link, useLocation } from 'react-router'
import settingsIcon from '../../assets/icons/nav-settings.svg'
import logo from '../../assets/logo-pps.png'
import { Icon } from '../../components/Icon'
import { useUiSettings } from '../settings/settingsStore'
import { LockGlyph, SidebarFooterActions, SwapGlyph, useCleanLogout } from '../../layout/ShellFrame'
import { inPath } from '../../layout/navItems'
import { useMyAccess } from './api'
import { staffGroups, type StaffGroup, type StaffSubItem } from './menu'

function subActive(item: StaffSubItem, pathname: string) {
  return item.match ? item.match(pathname) : inPath(pathname, item.to)
}

function DesktopGroup({
  group,
  pathname,
  open,
  popLeft,
  compact,
  onOpen,
  onScheduleClose,
  onCloseNow,
}: {
  group: StaffGroup
  pathname: string
  open: boolean
  popLeft: boolean
  compact: boolean
  onOpen: () => void
  onScheduleClose: () => void
  onCloseNow: () => void
}) {
  const active = group.match(pathname)
  const first = group.items[0]
  return (
    <li className="relative" onMouseEnter={onOpen} onMouseLeave={onScheduleClose}>
      <Link
        to={first.to}
        title={group.label}
        onClick={onCloseNow}
        aria-haspopup="true"
        aria-expanded={open}
        className={`flex min-h-12 flex-col items-center justify-center gap-1 rounded-[28px] px-1 py-3 text-center text-xs font-extrabold leading-4 transition-colors ${
          active ? 'bg-brand-soft text-brand-strong' : 'text-ink-secondary hover:bg-subtle hover:text-ink'
        }`}
      >
        <Icon src={group.icon} size={22} />
        {!compact && <span>{group.label}</span>}
      </Link>

      {open && (
        <div
          role="menu"
          aria-label={group.label}
          onMouseEnter={onOpen}
          onMouseLeave={onScheduleClose}
          className={`shadow-edge-card absolute top-0 z-40 w-64 rounded-lg border-[1.5px] border-line bg-surface p-2 ${
            popLeft ? 'right-full mr-2.5' : 'left-full ml-2.5'
          }`}
        >
          {/* Cầu nối vô hình để rê chuột từ sidebar sang menu nổi không bị tắt giữa chừng */}
          <span aria-hidden="true" className={`absolute inset-y-0 w-3 ${popLeft ? '-right-3' : '-left-3'}`} />
          <p className="px-2.5 py-1.5 text-[11px] font-black uppercase tracking-wider text-brand-strong">{group.label}</p>
          <ul className="flex flex-col gap-0.5">
            {group.items.map((sub) => {
              const isSub = subActive(sub, pathname)
              return (
                <li key={sub.to}>
                  <Link
                    to={sub.to}
                    role="menuitem"
                    onClick={onCloseNow}
                    className={`block rounded-md px-2.5 py-2 transition-colors ${
                      isSub ? 'bg-brand-soft text-brand-strong' : 'text-ink hover:bg-subtle'
                    }`}
                  >
                    <span className="block text-sm font-extrabold leading-5">{sub.label}</span>
                    <span className="block text-[11px] font-semibold leading-4 text-ink-secondary">{sub.desc}</span>
                  </Link>
                </li>
              )
            })}
          </ul>
        </div>
      )}
    </li>
  )
}

// Thanh điều hướng dùng chung cho Quản trị, Giáo vụ và Giảng dạy: đồng bộ layout với AppShell + nút Swap và Đăng xuất ở đáy.
export function StaffNav({ ariaLabel = 'Điều hướng quản trị' }: { ariaLabel?: string }) {
  const accessQ = useMyAccess()
  const doLogout = useCleanLogout()
  const { pathname } = useLocation()
  const ui = useUiSettings()

  const groups = accessQ.data ? staffGroups(accessQ.data.permissions) : []
  const canStudent = accessQ.data ? accessQ.data.canAccessStudentPortal : false
  const swapTarget = canStudent
    ? { to: '/', label: 'Học viên', title: 'Đổi sang giao diện Học viên' }
    : null

  // Trang bảo mật nằm trong khu đang mở để giữ nguyên khung điều hướng.
  const area = ['/giao-vu', '/giang-day'].find((a) => pathname === a || pathname.startsWith(`${a}/`)) ?? '/quan-tri'
  const securityPath = `${area}/bao-mat`

  const isCompact = ui.navbarMode === 'compact'
  const isFloating = ui.navbarMode === 'floating'
  const popLeft = ui.navbarPosition === 'right'

  const [openId, setOpenId] = useState<string | null>(null)
  const [mobileSheet, setMobileSheet] = useState<string | 'account' | null>(null)
  const hoverTimer = useRef<number | null>(null)
  const asideRef = useRef<HTMLElement>(null)

  const clearTimer = () => {
    if (hoverTimer.current !== null) {
      window.clearTimeout(hoverTimer.current)
      hoverTimer.current = null
    }
  }

  const openGroup = (id: string) => {
    clearTimer()
    // Trễ 70ms để lướt chuột ngang qua không tự bật nhầm menu nổi.
    hoverTimer.current = window.setTimeout(() => setOpenId(id), 70)
  }

  const scheduleClose = () => {
    clearTimer()
    hoverTimer.current = window.setTimeout(() => setOpenId(null), 160)
  }

  useEffect(() => {
    clearTimer()
    setOpenId(null)
    setMobileSheet(null)
  }, [pathname])

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        setOpenId(null)
        setMobileSheet(null)
      }
    }
    const onDown = (e: MouseEvent) => {
      if (!asideRef.current?.contains(e.target as Node)) {
        setOpenId(null)
        setMobileSheet(null)
      }
    }
    document.addEventListener('keydown', onKey)
    document.addEventListener('mousedown', onDown)
    return () => {
      document.removeEventListener('keydown', onKey)
      document.removeEventListener('mousedown', onDown)
      clearTimer()
    }
  }, [])

  const activeMobileGroup = groups.find((g) => g.id === mobileSheet)
  const homeDest = groups[0]?.items[0]?.to ?? '/quan-tri'

  const mobileWrap = isFloating
    ? 'fixed inset-x-3 bottom-3 z-30 rounded-[24px] border border-line bg-surface/95 px-2 py-1 shadow-lg backdrop-blur-md'
    : 'fixed inset-x-0 bottom-0 z-30 w-full border-t-2 border-line bg-surface px-2 py-1'

  const desktopWrap = `${isCompact ? 'md:w-[74px] md:px-2' : 'md:w-28 md:px-3'} md:sticky md:top-4 md:flex md:h-[calc(100dvh-2rem)] md:shrink-0 md:flex-col md:justify-between md:py-5 ${
    isFloating
      ? 'md:my-1 md:inset-x-auto md:rounded-[24px] md:border md:border-line md:bg-surface/95 md:shadow-lg md:backdrop-blur-md'
      : 'md:border-0 md:bg-transparent'
  }`

  return (
    <aside ref={asideRef} className={`${mobileWrap} ${desktopWrap}`}>
      <div className="md:flex md:flex-col md:gap-7">
        <Link to={homeDest} className="hidden self-center md:block">
          <img src={logo} alt="PPS Smart English" className={`w-auto ${isCompact ? 'h-8' : 'h-10'}`} />
        </Link>

        {/* Tách <nav> khỏi tiện ích để danh sách link chỉ chứa các nhóm được cấp quyền. */}
        <nav aria-label={ariaLabel}>
          <ul className="hidden md:flex md:flex-col md:gap-2">
            {groups.map((g) => (
              <DesktopGroup
                key={g.id}
                group={g}
                pathname={pathname}
                open={openId === g.id}
                popLeft={popLeft}
                compact={isCompact}
                onOpen={() => openGroup(g.id)}
                onScheduleClose={scheduleClose}
                onCloseNow={() => {
                  clearTimer()
                  setOpenId(null)
                }}
              />
            ))}
          </ul>

          {/* Mobile compact bottom bar */}
          <ul className="flex items-center justify-around gap-1 md:hidden">
            {groups.map((g) => {
              const active = g.match(pathname)
              const open = mobileSheet === g.id
              return (
                <li key={g.id} className="min-w-0 flex-1">
                  <button
                    type="button"
                    aria-expanded={open}
                    onClick={() => setMobileSheet((cur) => (cur === g.id ? null : g.id))}
                    className={`flex min-h-12 w-full flex-col items-center justify-center gap-1 rounded-[24px] px-1 py-1.5 text-[11px] font-extrabold leading-tight ${
                      active || open ? 'bg-brand-soft text-brand-strong' : 'text-ink-secondary'
                    }`}
                  >
                    <Icon src={g.icon} size={20} />
                    {/* Tối đa 7 cột trên 360px: cho xuống hai dòng thay vì cắt chữ (RES-02) */}
                    <span className="line-clamp-2 w-full break-words text-center">{g.label}</span>
                  </button>
                </li>
              )
            })}
            <li className="min-w-0 flex-1">
              <button
                type="button"
                aria-expanded={mobileSheet === 'account'}
                onClick={() => setMobileSheet((cur) => (cur === 'account' ? null : 'account'))}
                className={`flex min-h-12 w-full flex-col items-center justify-center gap-1 rounded-[24px] px-1 py-1.5 text-[11px] font-extrabold leading-tight ${
                  mobileSheet === 'account' ? 'bg-brand-soft text-brand-strong' : 'text-ink-secondary'
                }`}
              >
                <Icon src={settingsIcon} size={20} />
                <span>Khác</span>
              </button>
            </li>
          </ul>
        </nav>
      </div>

      {/* Desktop footer utilities: Swap (nếu được phép) ngay trên Đăng xuất */}
      <SidebarFooterActions swap={swapTarget} compact={isCompact} security={securityPath} />

      {/* Mobile bottom sheet */}
      {mobileSheet && (
        <div className="fixed inset-x-3 bottom-[74px] z-40 rounded-lg border-[1.5px] border-line bg-surface p-3 shadow-2xl md:hidden">
          {activeMobileGroup ? (
            <>
              <div className="mb-2 flex items-center justify-between px-1">
                <p className="text-xs font-black uppercase tracking-wider text-brand-strong">{activeMobileGroup.label}</p>
                <button type="button" onClick={() => setMobileSheet(null)} className="-mr-2 min-h-11 px-3 text-xs font-bold text-ink-secondary">
                  Đóng ✕
                </button>
              </div>
              <ul className="grid gap-1">
                {activeMobileGroup.items.map((sub) => (
                  <li key={sub.to}>
                    <Link
                      to={sub.to}
                      onClick={() => setMobileSheet(null)}
                      className={`block rounded-md px-3 py-2.5 ${
                        subActive(sub, pathname) ? 'bg-brand-soft text-brand-strong' : 'text-ink hover:bg-subtle'
                      }`}
                    >
                      <span className="block text-sm font-extrabold">{sub.label}</span>
                      <span className="block text-xs font-semibold text-ink-secondary">{sub.desc}</span>
                    </Link>
                  </li>
                ))}
              </ul>
            </>
          ) : (
            <div className="flex flex-col gap-1.5">
              {canStudent && (
                <Link
                  to="/"
                  onClick={() => setMobileSheet(null)}
                  className="flex items-center gap-2 rounded-md px-3 py-2.5 text-sm font-extrabold text-ink hover:bg-subtle"
                >
                  <SwapGlyph size={16} />
                  <span>Đổi sang giao diện Học viên</span>
                </Link>
              )}
              <Link
                to={securityPath}
                onClick={() => setMobileSheet(null)}
                className="flex items-center gap-2 rounded-md px-3 py-2.5 text-sm font-extrabold text-ink hover:bg-subtle"
              >
                <LockGlyph size={16} />
                <span>Bảo mật tài khoản</span>
              </Link>
              <button
                type="button"
                onClick={() => void doLogout()}
                className="rounded-md px-3 py-2.5 text-left text-sm font-extrabold text-danger-fg hover:bg-danger-bg/60"
              >
                Đăng xuất
              </button>
            </div>
          )}
        </div>
      )}
    </aside>
  )
}
