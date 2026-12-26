import { useRef } from 'react'
import { Link } from 'react-router'
import logo from '../../assets/logo-pps.png'
import type { SwapTarget } from '../../layout/ShellFrame'
import type { StaffGroup } from './menu'
import { StaffAccountActions } from './StaffAccount'
import { StaffRail } from './StaffRail'
import { StaffTree } from './StaffTree'
import { useNavScrollMemory } from './useNavScroll'

// Sidebar máy tính (≥768px): mở rộng ~240px dạng cây cha - con, hoặc thu gọn 74px dạng thanh icon + menu nổi.
export function StaffSidebar({
  ariaLabel,
  groups,
  pathname,
  open,
  onToggleGroup,
  collapsed,
  onToggleCollapsed,
  floating,
  popLeft,
  swap,
  security,
  homeDest,
}: {
  ariaLabel: string
  groups: StaffGroup[]
  pathname: string
  open: Set<string>
  onToggleGroup: (id: string) => void
  collapsed: boolean
  onToggleCollapsed: () => void
  floating: boolean
  popLeft: boolean
  swap: SwapTarget | null
  security: string
  homeDest: string
}) {
  const nav = useRef<HTMLElement>(null)
  useNavScrollMemory(nav, pathname, groups.reduce((n, g) => n + g.items.length, 0), !collapsed) // đếm mục: mảng groups đổi tham chiếu mỗi lần vẽ
  const width = collapsed ? 'md:w-[74px] md:px-2' : 'md:w-64 md:px-3'
  const skin = floating
    ? 'md:my-1 md:rounded-[24px] md:border md:border-line md:bg-surface/95 md:shadow-lg md:backdrop-blur-md'
    : // Nền trắng tách khỏi nền trang để sidebar đọc như một bảng điều hướng bấm được.
      'md:rounded-[24px] md:border md:border-line md:bg-surface md:shadow-sm'
  return (
    <aside className={`hidden md:sticky md:top-4 md:flex md:h-[calc(100dvh-2rem)] md:shrink-0 md:flex-col md:py-5 ${width} ${skin}`}>
      <div className={`mb-4 flex items-center ${collapsed ? 'flex-col gap-2' : 'justify-between gap-2'}`}>
        <Link to={homeDest} className={collapsed ? '' : 'px-1'}>
          <img src={logo} alt="PPS Smart English" className={`w-auto ${collapsed ? 'h-8' : 'h-10'}`} />
        </Link>
        <button
          type="button"
          onClick={onToggleCollapsed}
          title={collapsed ? 'Mở rộng menu' : 'Thu gọn menu'}
          aria-label={collapsed ? 'Mở rộng menu' : 'Thu gọn menu'}
          className="flex h-9 w-9 shrink-0 items-center justify-center rounded-md text-ink-secondary transition-colors hover:bg-subtle hover:text-ink"
        >
          <span aria-hidden="true" className="text-lg font-black leading-none">
            {collapsed ? '»' : '«'}
          </span>
        </button>
      </div>

      {/* Nav chỉ chứa các nhóm được cấp quyền; thu gọn thì không cuộn để menu nổi không bị cắt. */}
      <nav ref={nav} aria-label={ariaLabel} className={collapsed ? 'flex-1' : 'staff-scroll min-h-0 flex-1 overflow-y-auto'}>
        {collapsed ? (
          <StaffRail groups={groups} pathname={pathname} popLeft={popLeft} />
        ) : (
          <StaffTree groups={groups} pathname={pathname} open={open} onToggle={onToggleGroup} idPrefix="staff-side" />
        )}
      </nav>

      <div className="mt-3 flex flex-col gap-2 border-t border-line pt-3">
        <StaffAccountActions swap={swap} security={security} collapsed={collapsed} popLeft={popLeft} />
      </div>
    </aside>
  )
}
