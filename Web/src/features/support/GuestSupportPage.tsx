import { Link, Navigate } from 'react-router'
import { useAuth } from '../../auth/AuthContext'
import { CenterCard, pillNeutral, pillPrimary } from './ui'

// Khách chưa đăng nhập (D-128): chỉ mời đăng nhập, Zalo/hotline.
// /api/support/info yêu cầu đăng nhập nên khách chưa có số: hai nút tắt tới khi chủ dự án chốt nguồn số công khai.
export function GuestSupportPage() {
  const { user } = useAuth()
  if (user) return <Navigate to="/tro-ly-cam" replace />
  return (
    <CenterCard badge="Chưa đăng nhập" title="Đăng nhập để gặp nhân viên">
      <p className="font-semibold text-ink-secondary">Chat với nhân viên và ticket hỗ trợ dành cho học viên đã đăng nhập.</p>
      <p className="font-semibold text-ink-secondary">Chưa có tài khoản? Liên hệ nhanh qua Zalo hoặc hotline.</p>
      <div className="flex flex-wrap justify-center gap-2">
        <Link to="/dang-nhap?next=%2Ftro-ly-cam" className={pillPrimary}>Đăng nhập</Link>
        <button type="button" disabled title="Cần chốt: số Zalo công khai" className={pillNeutral}>Mở Zalo</button>
        <button type="button" disabled title="Cần chốt: số hotline công khai" className={pillNeutral}>Gọi hotline</button>
      </div>
    </CenterCard>
  )
}
