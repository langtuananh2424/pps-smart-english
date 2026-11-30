import { NavLink, Outlet, useLocation } from 'react-router'
import logo from '../../assets/logo-pps.png'
import classes from '../../assets/icons/nav-courses.svg'
import report from '../../assets/icons/nav-exercises.svg'
import settings from '../../assets/icons/bell.svg'
import schedule from '../../assets/icons/play.svg'
import teachers from '../../assets/icons/nav-profile.svg'
import waiting from '../../assets/icons/user.svg'
import { Icon } from '../../components/Icon'
import { GV } from './ui'

// Figma gv-*: nav Chờ xếp lớp, Lớp học, Lịch, Giáo viên, Báo cáo. Báo cáo là trang của Kế toán trong khu quản trị.
const items = [
  { to: GV, label: 'Chờ xếp lớp', icon: waiting, match: (p: string) => p === GV },
  { to: `${GV}/lop`, label: 'Lớp học', icon: classes, match: (p: string) => p.startsWith(`${GV}/lop`) && !p.endsWith('/phan-cong') && !p.endsWith('/kem') },
  { to: `${GV}/lich`, label: 'Lịch', icon: schedule, match: (p: string) => p.startsWith(`${GV}/lich`) || p.endsWith('/kem') },
  { to: `${GV}/giao-vien`, label: 'Giáo viên', icon: teachers, match: (p: string) => p.startsWith(`${GV}/giao-vien`) || p.endsWith('/phan-cong') },
  { to: '/quan-tri/buoi-day', label: 'Báo cáo', icon: report, match: (p: string) => p.startsWith(`${GV}/nguong`) },
  { to: `${GV}/cai-dat`, label: 'Cài đặt', icon: settings, match: (p: string) => p.startsWith(`${GV}/cai-dat`) },
]

export function GiaoVuShell() {
  const { pathname } = useLocation()
  return (
    <div className="min-h-dvh bg-page md:flex md:p-4">
      <nav
        aria-label="Điều hướng giáo vụ"
        className="fixed inset-x-0 bottom-0 z-10 flex justify-around border-t-2 border-line bg-surface px-2 py-1 md:static md:w-28 md:shrink-0 md:flex-col md:justify-start md:gap-7 md:border-0 md:bg-transparent md:px-3 md:py-5"
      >
        <img src={logo} alt="PPS Smart English" className="hidden h-11 w-auto self-center md:block" />
        <ul className="flex flex-1 justify-around md:flex-col md:justify-start md:gap-2">
          {items.map((i) => (
            <li key={i.label} className="flex-1 md:flex-none">
              <NavLink
                to={i.to}
                className={`flex min-h-12 flex-col items-center justify-center gap-1 rounded-[28px] px-1 py-2 text-xs font-extrabold leading-4 md:py-3 ${i.match(pathname) ? 'bg-brand-soft text-brand-strong' : 'text-ink-secondary hover:bg-subtle'}`}
              >
                <Icon src={i.icon} size={22} />
                <span>{i.label}</span>
              </NavLink>
            </li>
          ))}
        </ul>
      </nav>
      <main className="flex min-h-dvh flex-1 flex-col gap-5 bg-surface px-4 pb-24 pt-5 md:min-h-[calc(100dvh-2rem)] md:rounded-xl md:px-9 md:py-8">
        <Outlet />
      </main>
    </div>
  )
}
