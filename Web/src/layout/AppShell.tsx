import { useEffect, useRef, useState } from 'react'
import { Link, matchPath, Navigate, NavLink, Outlet, useLocation, useMatch } from 'react-router'
import moreIcon from '../assets/icons/nav-more.svg'
import logo from '../assets/logo-pps.png'
import { VerifyEmailBanner } from '../auth/VerifyEmailBanner'
import { Icon } from '../components/Icon'
import { GradedBubble } from '../features/notifications/GradedBubble'
import { useMyAccess } from '../features/admin/api'
import { Forbidden } from '../features/admin/guards'
import { hasStaffAccess, staffHomePath, staffSwapLabel } from '../features/admin/menu'
import { isSfxMuted, setSfxMuted, useSfxAvailable } from '../features/practice/sfx'
import { settingsStore, useUiSettings } from '../features/settings/settingsStore'
import { runThemeRippleTransition } from '../features/settings/themeTransition'
import type { DensityMode, FontChoice, ThemePresetId } from '../features/settings/types'
import { inPath, navItems, type NavItem } from './navItems'
import { QUIZ_KEYS } from '../features/practice/useQuizKeys'
import { isFocusRoute, QuickSettingsContext } from './quickSettings'
import { Celebrations } from '../features/gamification/BadgeCelebration'
import { StatsStrip } from '../features/gamification/StatsStrip'
import { LogoutGlyph, ShellMain, SidebarFooterActions, SwapGlyph, shellDirection, useCleanLogout, type SwapTarget } from './ShellFrame'

const BUBBLE_SIZE = 56
const EDGE_MARGIN = 18


// Màn làm bài: nút Cài đặt mở bảng cài đặt gọn thay vì rời bài.
const STUDY_ROUTES = ['/bai-tap/:bankId', '/bai-tap/luyen-them/:attemptId', '/bai-tap/:bankId/ket-qua/:attemptId', '/ielts/:bankId', '/viet/:questionId', '/noi/:questionId']
const STATS_PAGES = ['/', '/chuoi-hoc', '/ho-so']

function getViewport() {
  if (typeof window === 'undefined') return { w: 1280, h: 800 }
  return {
    w: document.documentElement.clientWidth || window.innerWidth,
    h: document.documentElement.clientHeight || window.innerHeight,
  }
}

function clampBubble(x: number, y: number) {
  const { w, h } = getViewport()
  return {
    x: Math.min(Math.max(EDGE_MARGIN, x), Math.max(EDGE_MARGIN, w - BUBBLE_SIZE - EDGE_MARGIN)),
    y: Math.min(Math.max(EDGE_MARGIN, y), Math.max(EDGE_MARGIN, h - BUBBLE_SIZE - EDGE_MARGIN)),
  }
}

function resolveInitialPos(saved: { x: number; y: number }) {
  const { w, h } = getViewport()
  if (saved.x < 0 || saved.y < 0) {
    return { x: Math.max(EDGE_MARGIN, w - BUBBLE_SIZE - EDGE_MARGIN), y: Math.max(EDGE_MARGIN, Math.round(h * 0.45)) }
  }
  return clampBubble(saved.x, saved.y)
}

function QuickStudySettings({
  onBack,
  onClose,
}: {
  onBack: () => void
  onClose: () => void
}) {
  const ui = useUiSettings()
  const sfxAvailable = useSfxAvailable()
  const { pathname } = useLocation()
  const [sfxOn, setSfxOn] = useState(() => !isSfxMuted())
  const themes: { id: Exclude<ThemePresetId, 'custom'>; label: string }[] = [
    { id: 'pps-default', label: 'Mặc định' },
    { id: 'notebook', label: 'Notebook' },
    { id: 'dark-calm', label: 'Tối dịu' },
  ]
  const fonts: { id: FontChoice; label: string }[] = [
    { id: 'nunito', label: 'Nunito' },
    { id: 'lora', label: 'Lora' },
    { id: 'inter', label: 'Inter' },
  ]
  const densities: { id: DensityMode; label: string }[] = [
    { id: 'compact', label: 'Gọn' },
    { id: 'normal', label: 'Vừa' },
    { id: 'comfortable', label: 'Thoáng' },
  ]

  return (
    <div className="w-[268px] space-y-3 rounded-lg border border-line bg-surface p-3.5 shadow-edge-card">
      <div className="flex items-center justify-between">
        <button
          type="button"
          onClick={onBack}
          className="text-xs font-extrabold text-brand-strong hover:underline"
        >
          ← Menu
        </button>
        <span className="text-xs font-extrabold text-ink">Cài đặt nhanh</span>
        <NavLink
          to="/cai-dat"
          onClick={onClose}
          className="text-[11px] font-bold text-ink-secondary hover:text-brand-strong"
        >
          Đầy đủ ↗
        </NavLink>
      </div>

      <div className="space-y-1.5">
        <p className="text-[11px] font-bold text-ink-secondary">Giao diện</p>
        <div className="grid grid-cols-3 gap-1">
          {themes.map((t) => (
            <button
              key={t.id}
              type="button"
              onClick={(e) => runThemeRippleTransition(e, () => settingsStore.applyBuiltinPreset(t.id))}
              className={`rounded-sm border px-2 py-1.5 text-[11px] font-bold ${
                ui.presetId === t.id ? 'border-brand bg-brand-soft text-brand-strong' : 'border-line bg-page text-ink'
              }`}
            >
              {t.label}
            </button>
          ))}
        </div>
      </div>

      <div className="grid grid-cols-2 gap-2">
        <div className="space-y-1">
          <p className="text-[11px] font-bold text-ink-secondary">Phông chữ</p>
          <div className="flex flex-wrap gap-1">
            {fonts.map((f) => (
              <button
                key={f.id}
                type="button"
                onClick={() => settingsStore.update({ bodyFont: f.id, headingFont: f.id })}
                className={`rounded-sm border px-2 py-1 text-[11px] font-bold ${
                  ui.bodyFont === f.id ? 'border-brand bg-brand-soft text-brand-strong' : 'border-line bg-page text-ink'
                }`}
              >
                {f.label}
              </button>
            ))}
          </div>
        </div>
        <div className="space-y-1">
          <p className="text-[11px] font-bold text-ink-secondary">Cỡ chữ</p>
          <div className="flex gap-1">
            {([14, 16, 18] as const).map((sz) => (
              <button
                key={sz}
                type="button"
                onClick={() => settingsStore.update({ fontSize: sz })}
                className={`flex-1 rounded-sm border py-1 text-[11px] font-bold ${
                  ui.fontSize === sz ? 'border-brand bg-brand-soft text-brand-strong' : 'border-line bg-page text-ink'
                }`}
              >
                {sz}
              </button>
            ))}
          </div>
        </div>
      </div>

      <div className="space-y-1">
        <p className="text-[11px] font-bold text-ink-secondary">Khoảng cách (Spacing)</p>
        <div className="grid grid-cols-3 gap-1">
          {densities.map((d) => (
            <button
              key={d.id}
              type="button"
              onClick={() => settingsStore.update({ density: d.id })}
              className={`rounded-sm border py-1 text-[11px] font-bold ${
                ui.density === d.id ? 'border-brand bg-brand-soft text-brand-strong' : 'border-line bg-page text-ink'
              }`}
            >
              {d.label}
            </button>
          ))}
        </div>
      </div>

      <div className="space-y-1.5 rounded-sm border border-line bg-page px-2.5 py-2">
        <div className="flex items-center justify-between text-xs font-bold text-ink">
          <span>Âm lượng</span>
          <button
            type="button"
            onClick={() => settingsStore.update({ soundEnabled: !ui.soundEnabled })}
            className={ui.soundEnabled && ui.soundVolume > 0 ? 'text-brand-strong' : 'text-ink-muted'}
          >
            {ui.soundEnabled && ui.soundVolume > 0 ? `🔊 ${ui.soundVolume}%` : '🔇 Tắt'}
          </button>
        </div>
        <input
          type="range"
          min={0}
          max={100}
          step={5}
          aria-label="Âm lượng"
          value={ui.soundEnabled ? ui.soundVolume : 0}
          onChange={(e) => {
            const val = Number(e.target.value)
            settingsStore.update({ soundVolume: val, soundEnabled: val > 0 })
          }}
          className="h-1.5 w-full cursor-pointer accent-brand"
        />
      </div>

      {sfxAvailable && (
        <button
          type="button"
          role="switch"
          aria-checked={sfxOn}
          onClick={() => {
            setSfxMuted(sfxOn)
            setSfxOn(!sfxOn)
          }}
          className="flex w-full items-center justify-between gap-3 rounded-sm border border-line bg-page px-2.5 py-2 text-left text-xs font-bold text-ink"
        >
          <span>Âm thanh hiệu ứng</span>
          <span className={`relative inline-flex h-5 w-9 shrink-0 items-center rounded-full transition-colors ${sfxOn ? 'bg-brand' : 'bg-line'}`}>
            <span className={`inline-block size-3.5 rounded-full bg-white shadow transition-transform ${sfxOn ? 'translate-x-[18px]' : 'translate-x-0.5'}`} />
          </span>
        </button>
      )}

      {/* Màn làm bài (focus); phím tắt chỉ có ý nghĩa với bàn phím (desktop) */}
      {isFocusRoute(pathname) && (
        <div className="hidden space-y-1 md:block">
          <p className="text-[11px] font-bold text-ink-secondary">Phím tắt</p>
          <dl className="space-y-1 rounded-sm border border-line bg-page px-2.5 py-2 text-[11px]">
            {QUIZ_KEYS.map(([k, v]) => (
              <div key={k} className="flex items-center justify-between gap-2">
                <dt><kbd className="rounded border border-line-input bg-surface px-1.5 py-0.5 font-sans font-extrabold text-ink">{k}</kbd></dt>
                <dd className="text-right font-bold text-ink-secondary">{v}</dd>
              </div>
            ))}
          </dl>
        </div>
      )}
    </div>
  )
}

function DraggableNavBubble({
  items,
  pathname,
  compactSettings,
  swap,
}: {
  items: NavItem[]
  pathname: string
  compactSettings: boolean
  swap: SwapTarget | null
}) {
  const doLogout = useCleanLogout()
  const { bubblePos } = useUiSettings()
  const [pos, setPos] = useState(() => resolveInitialPos(bubblePos))
  const [dragging, setDragging] = useState(false)
  const [open, setOpen] = useState(false)
  const [tab, setTab] = useState<'menu' | 'settings'>('menu')
  const dragRef = useRef<{ startX: number; startY: number; origX: number; origY: number; moved: boolean } | null>(null)

  useEffect(() => {
    const onResize = () => setPos((p) => clampBubble(p.x, p.y))
    window.addEventListener('resize', onResize)
    return () => window.removeEventListener('resize', onResize)
  }, [])

  const onPointerDown = (e: React.PointerEvent<HTMLButtonElement>) => {
    e.currentTarget.setPointerCapture(e.pointerId)
    setDragging(true)
    dragRef.current = {
      startX: e.clientX,
      startY: e.clientY,
      origX: pos.x,
      origY: pos.y,
      moved: false,
    }
  }

  const onPointerMove = (e: React.PointerEvent<HTMLButtonElement>) => {
    const d = dragRef.current
    if (!d) return
    const dx = e.clientX - d.startX
    const dy = e.clientY - d.startY
    if (Math.abs(dx) > 4 || Math.abs(dy) > 4) d.moved = true
    setPos(clampBubble(d.origX + dx, d.origY + dy))
  }

  const onPointerUp = () => {
    const d = dragRef.current
    dragRef.current = null
    setDragging(false)
    if (!d) return
    if (!d.moved) {
      setOpen((v) => {
        if (v) setTab('menu')
        return !v
      })
      return
    }
    // Hút nam châm ra rìa trái hoặc phải gần nhất (như iOS AssistiveTouch).
    const { w } = getViewport()
    const snappedX = pos.x + BUBBLE_SIZE / 2 < w / 2 ? EDGE_MARGIN : Math.max(EDGE_MARGIN, w - BUBBLE_SIZE - EDGE_MARGIN)
    const finalPos = clampBubble(snappedX, pos.y)
    setPos(finalPos)
    settingsStore.update({ bubblePos: finalPos })
  }

  const { w, h } = getViewport()
  const isLeft = pos.x + BUBBLE_SIZE / 2 < w / 2
  const isTopHalf = pos.y + BUBBLE_SIZE / 2 < h / 2

  const popoverNode = open && (
    <div
      className={`absolute z-50 max-h-[calc(100dvh-96px)] overflow-y-auto rounded-lg ${
        isLeft ? 'left-0' : 'right-0'
      } ${isTopHalf ? 'top-16' : 'bottom-16'}`}
    >
      {tab === 'settings' && compactSettings ? (
        <QuickStudySettings onBack={() => setTab('menu')} onClose={() => { setOpen(false); setTab('menu') }} />
      ) : (
        <nav
          aria-label="Điều hướng nổi"
          className="w-52 rounded-lg border border-line bg-surface p-2 shadow-edge-card"
        >
          <ul className="flex flex-col gap-1">
            {items.map((item) => {
              const active = item.to === '/' ? pathname === '/' : inPath(pathname, item.to) || !!item.also?.some((b) => inPath(pathname, b))
              if (item.to === '/cai-dat' && compactSettings) {
                return (
                  <li key={item.to}>
                    <button
                      type="button"
                      onClick={() => setTab('settings')}
                      className="flex w-full items-center justify-between gap-3 rounded-md px-3 py-2.5 text-sm font-bold text-ink-secondary transition-colors hover:bg-subtle hover:text-ink"
                    >
                      <span className="flex items-center gap-3">
                        <Icon src={item.icon} size={18} />
                        <span>Cài đặt nhanh</span>
                      </span>
                      <span aria-hidden="true">›</span>
                    </button>
                  </li>
                )
              }
              return (
                <li key={item.to}>
                  <NavLink
                    to={item.to}
                    end={item.to === '/'}
                    onClick={() => setOpen(false)}
                    className={`flex items-center gap-3 rounded-md px-3 py-2.5 text-sm font-bold transition-colors ${
                      active ? 'bg-brand-soft text-brand-strong' : 'text-ink-secondary hover:bg-subtle hover:text-ink'
                    }`}
                  >
                    <Icon src={item.icon} size={18} />
                    <span>{item.label}</span>
                  </NavLink>
                </li>
              )
            })}
          </ul>
          <div className="mt-2 flex flex-col gap-1 border-t border-line pt-2">
            {swap && (
              <Link
                to={swap.to}
                onClick={() => setOpen(false)}
                className="flex items-center gap-3 rounded-md px-3 py-2 text-sm font-bold text-ink-secondary hover:bg-subtle hover:text-ink"
              >
                <SwapGlyph size={18} />
                <span>{swap.label}</span>
              </Link>
            )}
            <button
              type="button"
              onClick={() => void doLogout()}
              className="flex w-full items-center gap-3 rounded-md px-3 py-2 text-sm font-bold text-danger-fg hover:bg-danger-bg/60"
            >
              <LogoutGlyph size={18} />
              <span>Đăng xuất</span>
            </button>
          </div>
        </nav>
      )}
    </div>
  )

  return (
    <div
      className="fixed z-40 size-14"
      style={{
        left: `${pos.x}px`,
        top: `${pos.y}px`,
        transition: dragging ? 'none' : 'left 240ms cubic-bezier(0.22, 1, 0.36, 1), top 240ms cubic-bezier(0.22, 1, 0.36, 1)',
      }}
    >
      <button
        type="button"
        aria-label="Mở menu điều hướng"
        title="Kéo để di chuyển · Bấm để mở menu"
        onPointerDown={onPointerDown}
        onPointerMove={onPointerMove}
        onPointerUp={onPointerUp}
        className="shadow-edge-primary flex size-14 cursor-grab touch-none items-center justify-center rounded-full bg-brand text-white active:cursor-grabbing"
      >
        <span className="text-lg font-black leading-none">{open ? '✕' : '☰'}</span>
      </button>
      {popoverNode}
    </div>
  )
}

// Desktop: hỗ trợ cố định, nổi, ghim gọn, bong bóng kéo thả và thẻ kẹp sổ (Notebook); mobile: tab dưới hoặc nổi.
export function AppShell() {
  const qa = !!useMatch('/goi-y-khoa')
  const { pathname } = useLocation()
  const accessQ = useMyAccess()
  const ui = useUiSettings()
  const doLogout = useCleanLogout()

  const isStudying =
    pathname.startsWith('/bai-giang/') ||
    pathname.startsWith('/luyen-tap/') ||
    pathname.includes('/lam-bai/') ||
    STUDY_ROUTES.some((r) => matchPath(r, pathname))
  const focus = isFocusRoute(pathname)
  const [quickOpen, setQuickOpen] = useState(false)
  const [mobileMore, setMobileMore] = useState(false)
  const asideRef = useRef<HTMLElement>(null)

  useEffect(() => {
    setMobileMore(false)
  }, [pathname])

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setMobileMore(false)
    }
    const onDown = (e: MouseEvent) => {
      if (!asideRef.current?.contains(e.target as Node)) setMobileMore(false)
    }
    document.addEventListener('keydown', onKey)
    document.addEventListener('mousedown', onDown)
    return () => {
      document.removeEventListener('keydown', onKey)
      document.removeEventListener('mousedown', onDown)
    }
  }, [])

  // Phương án A: tài khoản thuần nhân sự/giáo viên không giữ STUDENT/ADMIN được đưa về khu làm việc.
  if (accessQ.data && !accessQ.data.canAccessStudentPortal) {
    const home = staffHomePath(accessQ.data.permissions)
    // Không còn khu nào để về ('/'): Navigate sẽ lặp về chính nó, nên báo không có quyền và cho đăng xuất.
    if (home === '/') {
      return (
        <div className="mx-auto flex max-w-xl flex-col gap-4 p-6">
          <Forbidden />
          <button type="button" onClick={doLogout} className="self-start rounded-[24px] border border-line bg-surface px-4 py-2 text-sm font-extrabold hover:bg-subtle">
            Đăng xuất
          </button>
        </div>
      )
    }
    return <Navigate to={home} replace />
  }

  const perms = accessQ.data?.permissions
  const swapTarget: SwapTarget | null =
    perms && hasStaffAccess(perms)
      ? { to: staffHomePath(perms), label: staffSwapLabel(perms), title: `Đổi sang giao diện ${staffSwapLabel(perms)}` }
      : null

  const items = navItems
  const effectiveMode = ui.navbarMode
  const isBookmark = effectiveMode === 'bookmark'
  const isTop = effectiveMode !== 'bubble' && !isBookmark && ui.navbarPosition === 'top'
  const isFloating = effectiveMode === 'floating'
  const isCompact = effectiveMode === 'compact'
  const shellDir = shellDirection(isTop, ui.navbarPosition, isBookmark)

  const mobileWrap = isFloating
    ? 'fixed inset-x-3 bottom-3 z-30 rounded-[24px] border border-line bg-surface/95 px-2 py-1 shadow-lg backdrop-blur-md'
    : 'fixed inset-x-0 bottom-0 z-30 w-full border-t-2 border-line bg-surface px-2 py-1'

  const desktopWrap = isTop
    ? `md:static md:flex md:w-full md:flex-row md:items-center md:justify-between md:px-6 md:py-2.5 ${
        isFloating ? 'md:mb-3 md:rounded-[24px] md:border md:border-line md:bg-surface/95 md:shadow-lg md:backdrop-blur-md' : 'md:border-0 md:bg-transparent'
      }`
    : `${isCompact ? 'md:w-[74px] md:px-2' : 'md:w-28 md:px-3'} md:sticky md:top-4 md:flex md:h-[calc(100dvh-2rem)] md:shrink-0 md:flex-col md:justify-between md:py-5 ${
        isFloating
          ? 'md:my-1 md:inset-x-auto md:rounded-[24px] md:border md:border-line md:bg-surface/95 md:shadow-lg md:backdrop-blur-md'
          : 'md:border-0 md:bg-transparent'
      }`

  return (
    // --tab-h: chiều cao thanh tab mobile mà các thanh dính đáy phải né; màn tập trung không có thanh tab.
    <QuickSettingsContext.Provider value={effectiveMode === 'bubble' ? null : () => setQuickOpen((v) => !v)}>
    <div className={`min-h-dvh bg-page md:flex ${isBookmark ? 'md:gap-0' : 'md:gap-3'} md:p-4 ${shellDir} ${focus ? 'land:p-0 [--tab-h:0px]' : '[--tab-h:68px] md:[--tab-h:0px]'}`}>
      {effectiveMode === 'bubble' ? (
        <DraggableNavBubble items={items} pathname={pathname} compactSettings={isStudying} swap={swapTarget} />
      ) : isBookmark ? (
        <header className={`flex w-full flex-col gap-2 px-3 pt-3 md:flex-row md:items-end md:justify-between md:px-0 md:pt-0 ${qa ? 'hidden md:flex' : ''}`}>
          <img src={logo} alt="PPS Smart English" className="h-9 w-auto self-start md:mb-2" />
          <div className="flex items-end justify-between gap-3">
            <nav aria-label="Điều hướng chính" className="flex items-end gap-1.5 overflow-x-auto">
              {items.map((item) => {
                const active = pathname === item.to || (item.to !== '/' && inPath(pathname, item.to)) || !!item.also?.some((b) => inPath(pathname, b))
                if (item.to === '/cai-dat' && isStudying) {
                  return (
                    <button
                      key={item.to}
                      type="button"
                      onClick={() => setQuickOpen((v) => !v)}
                      className={`relative flex shrink-0 items-center gap-1.5 rounded-t-[12px] border border-b-0 px-3.5 py-2.5 text-xs font-extrabold transition-colors md:px-4 ${
                        quickOpen ? 'z-10 border-line bg-surface text-brand-strong' : 'border-line/70 bg-subtle text-ink-secondary hover:bg-surface/70 hover:text-ink'
                      }`}
                    >
                      <Icon src={item.icon} size={16} />
                      <span>Cài đặt</span>
                    </button>
                  )
                }
                return (
                  <NavLink
                    key={item.to}
                    to={item.to}
                    end={item.to === '/'}
                    className={`relative flex shrink-0 items-center gap-1.5 rounded-t-[12px] border border-b-0 px-3.5 py-2.5 text-xs font-extrabold transition-colors md:px-4 ${
                      active
                        ? 'z-10 border-line bg-surface text-brand-strong'
                        : 'border-line/70 bg-subtle text-ink-secondary hover:bg-surface/70 hover:text-ink'
                    }`}
                  >
                    <Icon src={item.icon} size={16} />
                    <span>{item.label}</span>
                    {active && (
                      <span aria-hidden="true" className="absolute bottom-1 left-1/2 h-[2px] w-5 -translate-x-1/2 rounded-full bg-brand" />
                    )}
                  </NavLink>
                )
              })}
            </nav>
            <div className="pb-1.5">
              <SidebarFooterActions swap={swapTarget} inline />
            </div>
          </div>
        </header>
      ) : (
        <aside ref={asideRef} className={`${mobileWrap} ${desktopWrap} ${qa ? 'hidden md:flex' : focus ? 'hidden md:flex land:hidden' : ''}`}>
          <div className={isTop ? 'flex flex-1 items-center gap-4' : 'md:flex md:flex-col md:gap-7'}>
            <Link to="/" className={`hidden self-center md:block`}>
              <img src={logo} alt="PPS Smart English" className={`w-auto ${isCompact ? 'h-8' : 'h-10'}`} />
            </Link>

            <nav aria-label="Điều hướng chính" className="flex-1">
              <ul
                className={`flex flex-1 justify-around ${
                  isTop ? 'md:flex-none md:flex-row md:gap-2' : 'md:flex-col md:justify-start md:gap-2'
                }`}
              >
                {items.map((item) => (
                  <li key={item.to} className={`min-w-0 flex-1 md:flex-none ${item.to === '/cai-dat' ? 'max-md:hidden' : ''}`}>
                    {item.to === '/cai-dat' && isStudying ? (
                      <button
                        type="button"
                        title="Cài đặt nhanh"
                        onClick={() => setQuickOpen((v) => !v)}
                        className={`flex min-h-12 w-full flex-col items-center justify-center gap-1 rounded-[28px] px-1 py-1.5 text-[11px] font-extrabold leading-tight transition-all duration-150 active:scale-95 md:px-2 md:py-2 md:text-xs md:leading-4 ${
                          isTop ? 'md:flex-row md:gap-2 md:px-4 md:py-2.5' : 'md:py-3'
                        } ${
                          quickOpen ? 'bg-brand-soft text-brand-strong' : 'text-ink-secondary hover:bg-subtle hover:text-ink'
                        }`}
                      >
                        <Icon src={item.icon} size={22} />
                        <span className="truncate md:hidden">{item.mobileLabel ?? item.label}</span>
                        {!isCompact && <span className="hidden md:inline">{item.label}</span>}
                      </button>
                    ) : (
                      <NavLink
                        to={item.to}
                        end={item.to === '/'}
                        title={item.label}
                        className={({ isActive }) =>
                          `flex min-h-12 flex-col items-center justify-center gap-1 rounded-[28px] px-1 py-1.5 text-[11px] font-extrabold leading-tight transition-all duration-150 active:scale-95 md:px-2 md:py-2 md:text-xs md:leading-4 ${
                            isTop ? 'md:flex-row md:gap-2 md:px-4 md:py-2.5' : 'md:py-3'
                          } ${
                            isActive || item.also?.some((b) => inPath(pathname, b))
                              ? 'bg-brand-soft text-brand-strong'
                              : 'text-ink-secondary hover:bg-subtle hover:text-ink'
                          }`
                        }
                      >
                        <Icon src={item.icon} size={22} />
                        <span className="truncate md:hidden">{item.mobileLabel ?? item.label}</span>
                        {!isCompact && <span className="hidden md:inline">{item.label}</span>}
                      </NavLink>
                    )}
                  </li>
                ))}
                {/* Mobile "Khác": Cài đặt, Swap sang Quản trị/Giảng dạy + Đăng xuất, để thanh tab chỉ còn 6 mục */}
                <li className="min-w-0 flex-1 md:hidden">
                  <button
                    type="button"
                    aria-expanded={mobileMore}
                    onClick={() => setMobileMore((cur) => !cur)}
                    className={`flex min-h-12 w-full flex-col items-center justify-center gap-1 rounded-[24px] px-1 py-1.5 text-[11px] font-extrabold leading-tight ${
                      mobileMore || inPath(pathname, '/cai-dat') ? 'bg-brand-soft text-brand-strong' : 'text-ink-secondary'
                    }`}
                  >
                    <Icon src={moreIcon} size={22} />
                    <span>Khác</span>
                  </button>
                </li>
              </ul>
            </nav>
          </div>

          <SidebarFooterActions swap={swapTarget} compact={isCompact} inline={isTop} />

          {mobileMore && (
            <div className="fixed inset-x-3 bottom-[74px] z-40 rounded-lg border-[1.5px] border-line bg-surface p-3 shadow-2xl md:hidden">
              <div className="flex flex-col gap-1.5">
                {isStudying ? (
                  <button type="button" onClick={() => { setMobileMore(false); setQuickOpen(true) }} className="min-h-12 rounded-md px-3 text-left text-sm font-extrabold text-ink hover:bg-subtle">Cài đặt nhanh</button>
                ) : (
                  <Link to="/cai-dat" onClick={() => setMobileMore(false)} className="flex min-h-12 items-center rounded-md px-3 text-sm font-extrabold text-ink hover:bg-subtle">Cài đặt</Link>
                )}
                {swapTarget && (
                  <Link
                    to={swapTarget.to}
                    onClick={() => setMobileMore(false)}
                    className="flex min-h-12 items-center gap-2 rounded-md px-3 text-sm font-extrabold text-ink hover:bg-subtle"
                  >
                    <SwapGlyph size={16} />
                    <span>Đổi sang giao diện {swapTarget.label}</span>
                  </Link>
                )}
                <button
                  type="button"
                  onClick={() => void doLogout()}
                  className="min-h-12 rounded-md px-3 text-left text-sm font-extrabold text-danger-fg hover:bg-danger-bg/60"
                >
                  Đăng xuất
                </button>
              </div>
            </div>
          )}
        </aside>
      )}
      {quickOpen && isStudying && effectiveMode !== 'bubble' && (
        <div className={`fixed right-4 z-50 md:bottom-6 md:right-6 md:top-auto ${focus ? 'top-20' : 'bottom-20'}`}>
          <QuickStudySettings onBack={() => setQuickOpen(false)} onClose={() => setQuickOpen(false)} />
        </div>
      )}
      <ShellMain
        stage={focus}
        bottomFlush={qa || focus || effectiveMode === 'bubble' || isBookmark}
        isBookmark={isBookmark}
        topBanner={
          focus ? null : (
            <>
              <VerifyEmailBanner />
              {/* Trang chủ, Chuỗi học và Hồ sơ đã hiện chuỗi ngày/XP to hơn */}
              {!STATS_PAGES.includes(pathname) && !qa && <StatsStrip />}
            </>
          )
        }
      >
        <Outlet />
      </ShellMain>
      {!focus && <GradedBubble />}
      {!focus && <Celebrations />}
    </div>
    </QuickSettingsContext.Provider>
  )
}
