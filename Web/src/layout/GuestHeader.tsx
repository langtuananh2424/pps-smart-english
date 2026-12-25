import { Link, useLocation } from 'react-router'
import logo from '../assets/logo-pps.png'

// Thanh đầu trang của khách ở các màn công khai; đăng nhập xong quay lại đúng màn đang xem.
export function GuestHeader({ account = true }: { account?: boolean }) {
  const loc = useLocation()
  const next = encodeURIComponent(loc.pathname + loc.search)
  return (
    <header className="mx-auto flex max-w-6xl items-center justify-between px-4 py-3 md:px-9">
      <Link to="/khoa-hoc">
        <img src={logo} alt="PPS Smart English" className="h-10 w-auto" />
      </Link>
      {account && (
        <nav aria-label="Tài khoản" className="flex items-center gap-2">
          <Link to={`/dang-nhap?next=${next}`} className="flex min-h-11 items-center rounded-md border-2 border-line-input bg-surface px-4 font-extrabold text-ink shadow-edge-neutral">
            Đăng nhập
          </Link>
          <Link to={`/dang-ky?next=${next}`} className="flex min-h-11 items-center rounded-md bg-brand px-4 font-extrabold text-white shadow-edge-primary">
            Đăng ký
          </Link>
        </nav>
      )}
    </header>
  )
}
