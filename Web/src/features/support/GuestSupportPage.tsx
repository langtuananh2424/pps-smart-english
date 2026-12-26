import { Link, Navigate } from 'react-router'
import { useAuth } from '../../auth/AuthContext'
import { useSupportContact } from './api'
import { CenterCard, ContactLinks, pillPrimary } from './ui'

// Khách chưa đăng nhập (D-128): mời đăng nhập; Zalo/hotline lấy từ cài đặt admin qua endpoint công khai.
export function GuestSupportPage() {
  const { user } = useAuth()
  const contact = useSupportContact()
  if (user) return <Navigate to="/tro-ly-cam" replace />
  const c = contact.data
  const hasContact = !!(c?.zaloUrl || c?.hotline)
  return (
    <CenterCard badge="Chưa đăng nhập" title="Đăng nhập để gặp nhân viên">
      <p className="font-semibold text-ink-secondary">Chat với nhân viên và ticket hỗ trợ dành cho học viên đã đăng nhập.</p>
      <Link to="/dang-nhap?next=%2Ftro-ly-cam" className={`${pillPrimary} !h-11 !text-base`}>Đăng nhập</Link>
      <div aria-live="polite" className="flex flex-col items-center gap-2">
        {contact.isPending && <span className="h-11 w-56 animate-pulse rounded-full bg-line" aria-label="Đang tải cách liên hệ" />}
        {hasContact && (
          <>
            <p className="font-semibold text-ink-secondary">Chưa có tài khoản? Liên hệ nhanh qua Zalo hoặc hotline.</p>
            <ContactLinks info={c} />
            {c.etaMessage && <p className="text-sm font-semibold text-ink-secondary">{c.etaMessage}</p>}
          </>
        )}
        {contact.isSuccess && !hasContact && (
          <p className="font-semibold text-ink-secondary">Chưa có tài khoản?{' '}
            <Link to="/dang-ky" className="font-extrabold text-brand-strong underline">Đăng ký miễn phí</Link> rồi gửi yêu cầu hỗ trợ.</p>
        )}
        {contact.isError && (
          <p className="font-semibold text-ink-secondary">
            Chưa tải được cách liên hệ.{' '}
            <button type="button" onClick={() => contact.refetch()} className="min-h-11 font-extrabold text-brand-strong underline">Thử lại</button>
          </p>
        )}
      </div>
    </CenterCard>
  )
}
