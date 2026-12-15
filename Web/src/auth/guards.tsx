import { Navigate, Outlet, useLocation, useSearchParams } from 'react-router'
import { useMyAccess } from '../features/admin/api'
import { canVisitNext, staffHomePath } from '../features/admin/menu'
import { useAuth } from './AuthContext'

// Chỉ nhận đường dẫn nội bộ, tránh open redirect.
// Trình duyệt coi "\\" như "/" và bỏ tab/xuống dòng, nên loại hẳn "\\" và ký tự điều khiển.
// eslint-disable-next-line no-control-regex
const UNSAFE = /[\\\x00-\x1f\x7f]/
export const safeNext = (next: string | null) =>
  next && next.startsWith('/') && !next.startsWith('//') && !UNSAFE.test(next) ? next : '/'

// Giữ `next` khi chuyển giữa đăng nhập và đăng ký.
export const withNext = (path: string, params: URLSearchParams) => {
  const next = params.get('next')
  return next ? `${path}?next=${encodeURIComponent(next)}` : path
}

export function FullScreenLoading() {
  return (
    <div role="status" className="grid min-h-dvh place-items-center bg-page text-ink-secondary font-bold">
      Đang tải...
    </div>
  )
}

// FR-AUTH-04: tài khoản giáo vụ cấp phải đổi mật khẩu và xác nhận ngày sinh trước khi vào bất kỳ khu nào.
export const SETUP_PATH = '/thiet-lap-tai-khoan'

export function RequireAuth() {
  const { user, loading, signedOut, signOutNotice } = useAuth()
  const loc = useLocation()
  if (loading) return <FullScreenLoading />
  if (!user)
    return (
      <Navigate to={signedOut ? '/dang-nhap' : `/dang-nhap?next=${encodeURIComponent(loc.pathname + loc.search)}`} replace
        state={signedOut && signOutNotice ? { notice: signOutNotice } : undefined} />
    )
  if (user.setupRequired) return <Navigate to={SETUP_PATH} replace />
  return <Outlet />
}

export function PublicOnly() {
  const { user, loading } = useAuth()
  const [params] = useSearchParams()
  const next = params.get('next')
  const accessQ = useMyAccess(!!user && !user.setupRequired)
  if (loading) return <FullScreenLoading />
  if (user?.setupRequired) return <Navigate to={SETUP_PATH} replace />
  if (user) {
    if (accessQ.isPending) return <FullScreenLoading />
    const perms = accessQ.data?.permissions
    const canStudent = accessQ.data?.canAccessStudentPortal ?? true
    if (next) {
      const target = safeNext(next)
      if (canVisitNext(target, perms, canStudent)) return <Navigate to={target} replace />
    }
    return <Navigate to={staffHomePath(perms)} replace />
  }
  return <Outlet />
}
