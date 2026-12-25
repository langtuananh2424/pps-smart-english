import { Outlet } from 'react-router'
import { useAuth } from '../auth/AuthContext'
import { FullScreenLoading } from '../auth/guards'
import { AppShell } from './AppShell'
import { GuestHeader } from './GuestHeader'

// Màn công khai (US-201): học viên thấy trong AppShell, khách thấy khung gọn.
export function AdaptiveShell() {
  const { user, loading } = useAuth()
  if (loading) return <FullScreenLoading />
  if (user) return <AppShell />
  return (
    <div className="min-h-dvh bg-page">
      <GuestHeader />
      <main className="mx-auto max-w-6xl bg-surface px-4 pb-16 pt-6 md:rounded-xl md:px-9 md:py-8">
        <Outlet />
      </main>
    </div>
  )
}
