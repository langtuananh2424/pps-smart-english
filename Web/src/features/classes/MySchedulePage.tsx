import { Link, useSearchParams } from 'react-router'
import { btnOutline } from '../admin/ui'
import { WeekSchedule } from '../teaching/ScheduleView'
import { Head } from './Head'

// #59, D-180: lịch buổi học của học viên (nhóm và kèm 1-1 của chính mình). Figma st-sched.
export function MySchedulePage() {
  const [params] = useSearchParams()
  return (
    <>
      <Head title="Lịch buổi học" sub="Lịch của lớp đã được phân công." />
      <div className="flex flex-col gap-4">
        <WeekSchedule student classId={Number(params.get('lop')) || undefined} />
        <Link to="/lop-cua-toi" className={`${btnOutline} self-start`}>Về lớp của tôi</Link>
      </div>
    </>
  )
}
