import { Navigate, Outlet } from 'react-router'
import { useUiSettings } from '../settings/settingsStore'
import { ShellMain, shellDirection } from '../../layout/ShellFrame'
import { useMyPermissions } from './api'
import { Forbidden } from './guards'
import { visibleMenu } from './menu'
import { StaffNav } from './StaffNav'
import { Loading, RetryError } from './ui'
import { StaffSubNav } from './StaffSubNav'

// Khung quản trị dùng chung thanh điều hướng 5 nhóm nổi và cùng layout frame với AppShell để đổi chế độ mượt mà.
export function AdminShell() {
  const ui = useUiSettings()
  const dir = shellDirection(false, ui.navbarPosition === 'top' ? 'left' : ui.navbarPosition, false)
  return (
    <div className={`min-h-dvh bg-page md:flex md:gap-3 md:p-4 ${dir}`}>
      <StaffNav ariaLabel="Điều hướng quản trị" />
      <ShellMain innerGap>
        <StaffSubNav />
        <Outlet />
      </ShellMain>
    </div>
  )
}

// /quan-tri ưu tiên chuyển tới mục menu đầu tiên đã hoàn thiện mà người dùng có quyền.
export function AdminIndex() {
  const q = useMyPermissions()
  if (q.isPending) return <Loading />
  if (q.isError) return <RetryError error={q.error} onRetry={() => q.refetch()} />
  const menu = visibleMenu(q.data)
  const first = menu.find((m) => !m.soon) ?? menu[0]
  return first ? <Navigate to={first.to} replace /> : <Forbidden />
}
