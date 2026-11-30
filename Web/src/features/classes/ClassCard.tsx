import { Link } from 'react-router'
import { Section, btnOutline, btnPrimary } from '../admin/ui'
import { CLASS_STATUS, MODE_LABEL } from '../teaching/format'
import { useClassDetail, type StaffMember } from '../teaching/api'
import { useMyAttendance, type MyClass, type ScheduleItem } from '../teaching/scheduleApi'
import { fmtDay, fmtRange, KIND_LABEL } from '../teaching/scheduleFormat'
import { Pill } from '../teaching/ui'

const names = (s: StaffMember[], role: string) => s.filter((x) => x.role === role && x.active !== false).map((x) => x.displayName).join(', ') || '—'
const Row = ({ k, v }: { k: string; v: string }) => (
  <div className="grid gap-1 border-b border-line-brand py-2.5 last:border-b-0 md:grid-cols-2">
    <dt className="font-extrabold text-ink">{k}</dt>
    <dd className="font-semibold text-ink-secondary">{v}</dd>
  </div>
)

function Attendance({ classId }: { classId: number }) {
  const a = useMyAttendance(classId).data
  const n = (v?: number) => (a ? `${v} buổi` : '— buổi')
  return (
    <Section title="Chuyên cần của tôi">
      <p className="text-sm font-semibold text-ink-secondary">Các buổi đã điểm danh</p>
      <dl>
        <Row k="Tỷ lệ có mặt" v={a?.ratePercent == null ? '—' : `${a.ratePercent}%`} />
        <Row k="Có mặt" v={n(a?.present)} />
        <Row k="Vắng" v={n(a?.absent)} />
        <Row k="Đi muộn" v={n(a?.late)} />
        <Row k="Vắng có phép" v={n(a?.excused)} />
      </dl>
    </Section>
  )
}

// Một lớp của học viên. Figma st-class: thông tin lớp, buổi kế tiếp, bài được giao, chuyên cần.
export function ClassCard({ c, next }: { c: MyClass; next?: ScheduleItem }) {
  const staff = useClassDetail(c.id).data?.staff ?? []
  return (
    <div className="grid gap-4 lg:grid-cols-[2fr_1fr]">
      <div className="flex flex-col gap-4">
        <Section title="Thông tin lớp">
          <div className="flex flex-wrap gap-2">
            <Pill>{CLASS_STATUS[c.status] ?? c.status}</Pill>
            <Pill>{MODE_LABEL[c.mode]}</Pill>
          </div>
          <dl>
            <Row k="Lớp hiện tại" v={c.name} />
            <Row k="Khóa học" v={c.courseTitle} />
            <Row k="Giáo viên chính" v={c.teacher?.displayName ?? names(staff, 'TEACHER')} />
            <Row k="Trợ giảng" v={names(staff, 'ASSISTANT')} />
            <Row k="Thời gian lớp" v={`${new Date(c.startsOn).toLocaleDateString('vi-VN')} – ${new Date(c.endsOn).toLocaleDateString('vi-VN')}`} />
          </dl>
        </Section>
        <div className="grid gap-4 md:grid-cols-2">
          <Section title="Buổi kế tiếp">
            <p className="font-semibold text-ink-secondary">
              {next ? `${KIND_LABEL[next.kind]} · ${MODE_LABEL[next.mode]} · ${fmtDay(next.startsAt)} ${fmtRange(next.startsAt, next.endsAt)}` : 'Chưa có buổi sắp tới.'}
            </p>
            <Link to={`/lop-cua-toi/lich?lop=${c.id}`} className={`${btnPrimary} self-start`}>Xem lịch</Link>
          </Section>
          <Section title="Bài được giao">
            <p className="font-semibold text-ink-secondary">Bài giáo viên giao cho lớp, kèm hạn nộp.</p>
            <Link to="/bai-giao" className={`${btnOutline} self-start`}>Xem bài được giao</Link>
          </Section>
        </div>
      </div>
      <Attendance classId={c.id} />
    </div>
  )
}
