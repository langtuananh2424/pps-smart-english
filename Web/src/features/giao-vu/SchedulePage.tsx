import { useEffect } from 'react'
import { Link, useSearchParams } from 'react-router'
import { Loading, PageHead, RetryError, Section, inputCls, labelCls } from '../admin/ui'
import { MODE_LABEL, fmtTime } from '../teaching/format'
import { btnOutline, Pill } from '../teaching/ui'
import { useCourses, useOpenClasses, useSchedule, type ScheduleItem } from './api'
import { classPath, Empty, linkBtn } from './ui'

const ymd = (d: Date) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
const mondayOf = (d: Date) => new Date(d.getFullYear(), d.getMonth(), d.getDate() - ((d.getDay() + 6) % 7))
const validWeek = (v: string | null) => (v && /^\d{4}-\d{2}-\d{2}$/.test(v) && !Number.isNaN(new Date(`${v}T00:00`).getTime()) ? v : null)
const validId = (v: string | null) => (v && /^[1-9]\d{0,17}$/.test(v) ? v : '')
const hm = (iso: string) => new Date(iso).toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit' })
const dayLabel = (key: string) => new Date(`${key}T00:00`).toLocaleDateString('vi-VN', { weekday: 'long', day: '2-digit', month: '2-digit' })

// Lịch mọi lớp mở theo tuần (GET /admin/classes/schedule), lọc theo khóa và lớp; tuần và lọc nằm trên URL.
export function SchedulePage() {
  const [sp, setSp] = useSearchParams()
  const rawWeek = sp.get('tuan')
  const week = validWeek(rawWeek) ?? ymd(mondayOf(new Date()))
  const courseId = validId(sp.get('courseId'))
  const classId = validId(sp.get('classId'))
  // Tham số sai định dạng thì bỏ khỏi URL, không gửi lên máy chủ.
  useEffect(() => {
    const bad = (k: string, ok: boolean) => sp.has(k) && !ok
    if (bad('tuan', !!validWeek(rawWeek)) || bad('courseId', !!courseId) || bad('classId', !!classId)) {
      setSp((p) => {
        const n = new URLSearchParams(p)
        if (!validWeek(rawWeek)) n.delete('tuan')
        if (!courseId) n.delete('courseId')
        if (!classId) n.delete('classId')
        return n
      }, { replace: true })
    }
  }, [sp, setSp, rawWeek, courseId, classId])
  const start = new Date(`${week}T00:00`)
  const end = new Date(start.getFullYear(), start.getMonth(), start.getDate() + 6)
  const set = (k: string, v: string) =>
    setSp((p) => {
      const n = new URLSearchParams(p)
      if (v) n.set(k, v)
      else n.delete(k)
      if (k === 'courseId') n.delete('classId')
      return n
    })
  const shift = (days: number) => set('tuan', ymd(new Date(start.getFullYear(), start.getMonth(), start.getDate() + days)))
  const courses = useCourses()
  const classes = useOpenClasses(courseId)
  const q = useSchedule({ from: ymd(start), to: ymd(end), courseId, classId })
  const days = new Map<string, ScheduleItem[]>()
  for (const s of q.data ?? []) {
    const k = ymd(new Date(s.startsAt))
    days.set(k, [...(days.get(k) ?? []), s])
  }
  return (
    <>
      <PageHead kicker="Giáo vụ" title="Lịch các lớp" sub={`Tuần ${start.toLocaleDateString('vi-VN')} - ${end.toLocaleDateString('vi-VN')}`} />
      <div className="flex flex-wrap gap-2">
        <button type="button" className={btnOutline} onClick={() => shift(-7)}>
          Tuần trước
        </button>
        <button type="button" className={btnOutline} onClick={() => set('tuan', '')}>
          Tuần này
        </button>
        <button type="button" className={btnOutline} onClick={() => shift(7)}>
          Tuần sau
        </button>
      </div>
      <div className="grid gap-4 md:grid-cols-2">
        <div className="flex flex-col gap-2">
          <label htmlFor="f-course" className={labelCls}>
            Khóa học
          </label>
          <select id="f-course" className={inputCls} value={courseId} onChange={(e) => set('courseId', e.target.value)}>
            <option value="">Tất cả khóa</option>
            {courses.data?.map((c) => (
              <option key={c.id} value={c.id}>
                {c.title}
              </option>
            ))}
          </select>
        </div>
        <div className="flex flex-col gap-2">
          <label htmlFor="f-class" className={labelCls}>
            Lớp
          </label>
          <select id="f-class" className={inputCls} value={classId} onChange={(e) => set('classId', e.target.value)}>
            <option value="">Tất cả lớp</option>
            {classes.data?.pages.flatMap((p) => p.data).map((c) => (
              <option key={c.id} value={c.id}>
                {c.name}
              </option>
            ))}
          </select>
        </div>
      </div>
      {q.isPending && <Loading />}
      {q.isError && <RetryError error={q.error} onRetry={() => q.refetch()} />}
      {q.data && days.size === 0 && <Empty text="Tuần này chưa có buổi học nào." />}
      {[...days].map(([key, items]) => (
        <Section key={key} title={dayLabel(key)}>
          <ul className="flex flex-col divide-y divide-line-brand">
            {items.map((s) => (
              <li key={s.id} className="flex flex-col gap-1 py-3">
                <p className="font-black">
                  {hm(s.startsAt)} - {hm(s.endsAt)} · {s.className}
                </p>
                <p className="font-semibold text-ink-secondary">
                  {s.courseTitle} · {s.kind === 'TUTORING' ? 'Kèm 1-1' : 'Cả lớp'} · {MODE_LABEL[s.mode]}
                  {s.taughtByName ? ` · ${s.taughtByName}` : ''}
                </p>
                <div className="flex flex-wrap items-center gap-2">
                  {s.status === 'CANCELLED' && <Pill danger>Đã hủy</Pill>}
                  {s.changed && <Pill>Đã đổi{s.previousStartsAt ? ` (giờ cũ ${fmtTime(s.previousStartsAt)})` : ''}</Pill>}
                  {s.marked && <Pill>Đã điểm danh</Pill>}
                  <Link to={classPath(s.classId)} className={linkBtn}>
                    Vào lớp {s.className}
                  </Link>
                </div>
                {s.note && <p className="font-semibold text-ink-secondary">Ghi chú: {s.note}</p>}
              </li>
            ))}
          </ul>
        </Section>
      ))}
    </>
  )
}
