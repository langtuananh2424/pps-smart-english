import { useEffect, useRef, useState } from 'react'
import { useLocation } from 'react-router'
import { useUiSettings } from '../settings/settingsStore'
import { useMyAccess } from './api'
import { staffGroups } from './menu'
import { StaffDrawer, StaffMobileBar } from './StaffDrawer'
import { StaffSidebar } from './StaffSidebar'
import { subActive } from './StaffTree'
import { useOpenGroups, useSidebarCollapsed } from './useStaffNavState'

// Điều hướng khu nhân sự (Quản trị, Giáo vụ, Giảng dạy): sidebar cha - con trên máy tính, menu trượt trên điện thoại (D-211).
export function StaffNav({ ariaLabel = 'Điều hướng quản trị' }: { ariaLabel?: string }) {
  const accessQ = useMyAccess()
  const { pathname } = useLocation()
  const ui = useUiSettings()

  const groups = accessQ.data ? staffGroups(accessQ.data.permissions) : []
  const swap = accessQ.data?.canAccessStudentPortal ? { to: '/', label: 'Học viên', title: 'Đổi sang giao diện Học viên' } : null

  // Trang bảo mật nằm trong khu đang mở để giữ nguyên khung điều hướng.
  const area = ['/giao-vu', '/giang-day'].find((a) => pathname === a || pathname.startsWith(`${a}/`)) ?? '/quan-tri'
  const security = `${area}/bao-mat`
  const homeDest = groups[0]?.items[0]?.to ?? '/quan-tri'

  const activeGroup = groups.find((g) => g.match(pathname))
  const pageLabel = activeGroup?.items.find((i) => subActive(i, pathname))?.label ?? activeGroup?.label ?? ''

  const { open, toggle } = useOpenGroups(pathname, activeGroup?.id)
  const { collapsed, toggle: toggleCollapsed } = useSidebarCollapsed(ui.navbarMode === 'compact')
  const [drawerOpen, setDrawerOpen] = useState(false)
  const menuBtn = useRef<HTMLButtonElement>(null)

  useEffect(() => setDrawerOpen(false), [pathname])

  return (
    <>
      <StaffMobileBar homeDest={homeDest} pageLabel={pageLabel} menuRef={menuBtn} onOpen={() => setDrawerOpen(true)} />
      <StaffSidebar
        ariaLabel={ariaLabel}
        groups={groups}
        pathname={pathname}
        open={open}
        onToggleGroup={toggle}
        collapsed={collapsed}
        onToggleCollapsed={toggleCollapsed}
        floating={ui.navbarMode === 'floating'}
        popLeft={ui.navbarPosition === 'right'}
        swap={swap}
        security={security}
        homeDest={homeDest}
      />
      {drawerOpen && (
        <StaffDrawer
          ariaLabel={ariaLabel}
          groups={groups}
          pathname={pathname}
          activeId={activeGroup?.id}
          swap={swap}
          security={security}
          onClose={() => setDrawerOpen(false)}
          returnFocus={menuBtn}
        />
      )}
    </>
  )
}
