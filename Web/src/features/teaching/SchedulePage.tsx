import { useSearchParams } from 'react-router'
import { PageHead, inputCls, labelCls } from '../admin/ui'
import { useTeachingClasses } from './api'
import { base, KICKER } from './format'
import { WeekSchedule } from './ScheduleView'
import { SessionActions } from './SessionActions'
import { NavLinkBtn } from './ui'

// #60, FR-SES-01: lịch dạy gộp của mọi lớp tôi phụ trách; ?lop= lọc theo lớp, ?ngay= mở đúng tuần. Figma tc-cal.
export function SchedulePage() {
  const [params, setParams] = useSearchParams()
  const classId = Number(params.get('lop')) || undefined
  const classes = useTeachingClasses()
  return (
    <>
      <PageHead kicker={KICKER} title="Lịch buổi học" sub="Lịch của các lớp bạn được phân công." />
      <div className="flex flex-col gap-2">
        <label htmlFor="f-class" className={labelCls}>Lớp</label>
        <select
          id="f-class"
          value={classId ?? ''}
          onChange={(e) => setParams((p) => (e.target.value ? p.set('lop', e.target.value) : p.delete('lop'), p), { replace: true })}
          className={inputCls}
        >
          <option value="">Tất cả lớp</option>
          {classes.data?.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
        </select>
      </div>
      <WeekSchedule classId={classId} initialDay={params.get('ngay') ?? undefined} actions={(i) => <SessionActions i={i} />} />
      <div className="flex flex-wrap gap-2">
        <NavLinkBtn primary to={`${base}/lich/tao${classId ? `?lop=${classId}` : ''}`}>Tạo buổi</NavLinkBtn>
      </div>
    </>
  )
}
