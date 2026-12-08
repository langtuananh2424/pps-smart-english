import { useSearchParams } from 'react-router'
import { ButtonLink, PageHeader, Select, FilterBar, staffIcon } from '../../components/staff'
import { useTeachingClasses } from './api'
import { base } from './format'
import { StaffWeek } from './StaffWeek'

// #60, FR-SES-01: lịch dạy gộp của mọi lớp tôi phụ trách; ?lop= lọc theo lớp, ?ngay= mở đúng tuần. Mẫu SCHEDULE.
export function SchedulePage() {
  const [params, setParams] = useSearchParams()
  const classId = Number(params.get('lop')) || undefined
  const classes = useTeachingClasses()
  return (
    <>
      <PageHeader
        title="Lịch buổi học"
        subtitle="Lịch của các lớp bạn được phân công"
        actions={<ButtonLink to={`${base}/lich/tao${classId ? `?lop=${classId}` : ''}`} variant="primary" icon={staffIcon.plus}>Tạo buổi</ButtonLink>}
      />
      <FilterBar>
        <Select
          aria-label="Lớp"
          value={classId ?? ''}
          onChange={(e) => setParams((p) => (e.target.value ? p.set('lop', e.target.value) : p.delete('lop'), p), { replace: true })}
          className="w-full sm:w-[260px]"
        >
          <option value="">Lớp</option>
          {classes.data?.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
        </Select>
      </FilterBar>
      <StaffWeek classId={classId} initialDay={params.get('ngay') ?? undefined} />
    </>
  )
}
