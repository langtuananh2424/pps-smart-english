import { Outlet } from 'react-router'
import { useUiSettings } from '../settings/settingsStore'
import { ShellMain, shellDirection } from '../../layout/ShellFrame'
import { StaffNav } from '../admin/StaffNav'
import { StaffSubNav } from '../admin/StaffSubNav'

// Cùng khung layout với AppShell và AdminShell: đồng bộ theme, lề vở, mật độ và nút Swap/Đăng xuất.
export function TeachingShell() {
  const ui = useUiSettings()
  const dir = shellDirection(false, ui.navbarPosition === 'top' ? 'left' : ui.navbarPosition, false)
  return (
    <div className={`min-h-dvh bg-page md:flex md:gap-3 md:p-4 ${dir}`}>
      <StaffNav ariaLabel="Điều hướng giảng dạy" />
      <ShellMain innerGap>
        <StaffSubNav />
        <Outlet />
      </ShellMain>
    </div>
  )
}
