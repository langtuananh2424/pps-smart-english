import { Outlet } from 'react-router'
import { useUiSettings } from '../settings/settingsStore'
import { ShellMain, shellDirection } from '../../layout/ShellFrame'
import { StaffNav } from '../admin/StaffNav'
import { StaffSubNav } from '../admin/StaffSubNav'

export function GiaoVuShell() {
  const ui = useUiSettings()
  const dir = shellDirection(false, ui.navbarPosition === 'top' ? 'left' : ui.navbarPosition, false)
  return (
    <div className={`min-h-dvh bg-page md:flex md:gap-3 md:p-4 ${dir}`}>
      <StaffNav ariaLabel="Điều hướng giáo vụ" />
      <ShellMain innerGap>
        <StaffSubNav />
        <Outlet />
      </ShellMain>
    </div>
  )
}
