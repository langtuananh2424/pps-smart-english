import { Link } from 'react-router'
import cam from '../../assets/cam-chao.png'
import { Section, btnPrimary } from '../admin/ui'
import { useSchedule, useMyClasses, useWaitingCourses } from '../teaching/scheduleApi'
import { addDays, fmtDate, isCancelled, ymd } from '../teaching/scheduleFormat'
import { Gate } from '../teaching/ui'
import { ClassCard } from './ClassCard'
import { Head } from './Head'

// Thẻ "đang chờ xếp lớp": khóa có lớp đã mua mà chưa vào lớp. Phần tự học vẫn học được (D-110).
function Waiting() {
  const q = useWaitingCourses()
  if (!q.data?.length) return null
  return (
    <>
      <section className="flex items-center gap-4 rounded-lg border border-reward-star bg-reward-bg p-5">
        <img src={cam} alt="" className="size-16 shrink-0 rounded-full object-contain" />
        <div>
          <h2 className="text-lg font-black text-reward-fg">Bạn đang chờ xếp lớp</h2>
          <p className="font-semibold text-ink-secondary">Trong lúc chờ, bạn có thể bắt đầu học phần tự học của khóa.</p>
        </div>
      </section>
      <Section title="Thông tin đăng ký">
        <ul className="flex flex-col gap-2">
          {q.data.map((w) => (
            <li key={w.courseId} className="grid gap-1 border-b border-line-brand py-2 last:border-b-0 md:grid-cols-2">
              <span className="font-extrabold text-ink">Khóa: {w.courseTitle}</span>
              <span className="font-semibold text-ink-secondary">Ngày mua: {fmtDate(w.purchasedAt)}</span>
            </li>
          ))}
        </ul>
      </Section>
      <div>
        <Link to="/bai-giang" className={btnPrimary}>Học phần tự học</Link>
      </div>
    </>
  )
}

// #59, D-180: Lớp của tôi. Figma st-wait, st-class.
export function MyClassesPage() {
  const classes = useMyClasses()
  const waiting = useWaitingCourses()
  const today = new Date()
  const sched = useSchedule(ymd(today), ymd(addDays(today, 13)))
  return (
    <>
      <Head title="Lớp của tôi" sub="Theo dõi lớp, lịch học và chuyên cần." />
      <Waiting />
      <Gate q={classes}>
        {(list) => {
          if (list.length === 0 && !waiting.isPending && !waiting.data?.length) {
            return (
              <Section title="Bạn chưa có lớp">
                <p className="font-semibold text-ink-secondary">Lớp xuất hiện sau khi bạn mua khóa có lớp và được giáo vụ xếp lớp.</p>
                <Link to="/khoa-hoc" className={`${btnPrimary} self-start`}>Xem khóa học</Link>
              </Section>
            )
          }
          const now = Date.now()
          return list.map((c) => (
            <ClassCard key={c.id} c={c} next={sched.data?.find((s) => s.classId === c.id && !isCancelled(s) && new Date(s.endsAt).getTime() > now)} />
          ))
        }}
      </Gate>
    </>
  )
}
