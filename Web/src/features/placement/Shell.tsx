import type { ReactNode } from 'react'
import { Link } from 'react-router'
import logo from '../../assets/logo-pps.png'
import { useAuth } from '../../auth/AuthContext'
import { GuestHeader } from '../../layout/GuestHeader'

// Khung chung cho các màn ngoài lúc làm bài (giới thiệu, chờ đăng nhập, kết quả); khách không vào được trang chủ.
// account=false khi màn đã có sẵn nút Đăng ký, Đăng nhập.
export function Shell({ children, account = true }: { children: ReactNode; account?: boolean }) {
  const { user } = useAuth()
  return (
    <div className="min-h-dvh bg-page pb-10">
      {user ? (
        <header className="mx-auto flex h-[68px] max-w-[900px] items-center justify-center">
          <Link to="/" aria-label="PPS Smart English">
            <img src={logo} alt="PPS Smart English" className="h-[26px] w-auto md:h-[29px]" />
          </Link>
        </header>
      ) : <GuestHeader account={account} />}
      <main className="mx-auto max-w-[932px] px-4 pt-2">{children}</main>
    </div>
  )
}

export const panelCard = 'mx-auto flex max-w-lg flex-col items-center gap-4 rounded-lg border border-line-subtle bg-surface p-6 text-center shadow-edge-card sm:p-8'
