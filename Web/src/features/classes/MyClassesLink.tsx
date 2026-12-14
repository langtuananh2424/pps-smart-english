import { Link } from 'react-router'
import { useMyClasses, useWaitingCourses } from '../teaching/scheduleApi'

// Lối vào "Lớp của tôi" cho người có lớp hoặc đang chờ xếp lớp; khách không gọi API.
export function MyClassesLink({ loggedIn }: { loggedIn: boolean }) {
  const classes = useMyClasses(loggedIn)
  const waiting = useWaitingCourses(loggedIn)
  const has = !!classes.data?.length
  if (!has && !waiting.data?.length) return null
  return (
    <Link to="/lop-cua-toi" className="flex items-center justify-between gap-3 rounded-lg border border-line-brand bg-subtle p-4 shadow-edge-card">
      <span>
        <span className="block font-black text-ink">Lớp của tôi</span>
        <span className="block text-sm font-semibold text-ink-secondary">{has ? 'Xem lịch học, chuyên cần và bài được giao.' : 'Bạn đang chờ xếp lớp.'}</span>
      </span>
      <span className="font-extrabold text-brand-strong">Xem</span>
    </Link>
  )
}
