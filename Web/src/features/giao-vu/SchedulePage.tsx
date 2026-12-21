import { useEffect } from 'react'
import { Link, useSearchParams } from 'react-router'
import { Loading, RetryError } from '../admin/ui'
import { Button, IconButton, PageHeader, Select, Status, staffIcon } from '../../components/staff'
import { MODE_LABEL, fmtTime } from '../teaching/format'
import { useCandidates, useCourses, useOpenClasses, useSchedule, type ScheduleItem } from './api'
import { teacherConflicts, teachersOf } from './scheduleConflicts'
import { classPath, Empty } from './ui'

const ymd = (d: Date) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
const mondayOf = (d: Date) => new Date(d.getFullYear(), d.getMonth(), d.getDate() - ((d.getDay() + 6) % 7))
const validWeek = (v: string | null) => (v && /^\d{4}-\d{2}-\d{2}$/.test(v) && !Number.isNaN(new Date(`${v}T00:00`).getTime()) ? v : null)
const validId = (v: string | null) => (v && /^[1-9]\d{0,17}$/.test(v) ? v : '')
const hm = (iso: string) => new Date(iso).toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit' })
const DOW = ['T2', 'T3', 'T4', 'T5', 'T6', 'T7', 'CN']
const dd = (d: Date) => d.toLocaleDateString('vi-VN', { day: '2-digit', month: '2-digit', year: 'numeric' })

// Lịch mọi lớp mở theo tuần (GET /admin/classes/schedule), lọc theo khóa, lớp và giáo viên; tuần và lọc nằm trên URL.
// Buổi cùng giáo viên chồng giờ được đánh dấu để giáo vụ xếp lại.
export function SchedulePage() {
  const [sp, setSp] = useSearchParams()
  const rawWeek = sp.get('tuan')
  const week = validWeek(rawWeek) ?? ymd(mondayOf(new Date()))
  const courseId = validId(sp.get('courseId'))
  const classId = validId(sp.get('classId'))
  const teacherId = validId(sp.get('gv'))
  // Tham số sai định dạng thì bỏ khỏi URL, không gửi lên máy chủ.
  useEffect(() => {
    const bad = (k: string, ok: boolean) => sp.has(k) && !ok
    if (bad('tuan', !!validWeek(rawWeek)) || bad('courseId', !!courseId) || bad('classId', !!classId) || bad('gv', !!teacherId)) {
      setSp((p) => {
        const n = new URLSearchParams(p)
        if (!validWeek(rawWeek)) n.delete('tuan')
        if (!courseId) n.delete('courseId')
        if (!classId) n.delete('classId')
        if (!teacherId) n.delete('gv')
        return n
      }, { replace: true })
    }
  }, [sp, setSp, rawWeek, courseId, classId, teacherId])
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
  // Trùng giờ tính trên cả tuần đã tải, trước khi lọc giáo viên, để lọc không làm mất dấu trùng.
  const conflicts = teacherConflicts(q.data ?? [])
  const teachers = teachersOf(q.data ?? [])
  // Mở từ danh sách Giáo viên khi người đó chưa có buổi trong tuần: lấy tên từ danh sách nhân sự để ô lọc không về trống.
  const missing = !!teacherId && !teachers.some((t) => String(t.id) === teacherId)
  const staffTeachers = useCandidates('TEACHER', missing)
  const staffAssistants = useCandidates('ASSISTANT', missing)
  const currentTeacher = missing ? [...(staffTeachers.data ?? []), ...(staffAssistants.data ?? [])].find((c) => String(c.userId) === teacherId)?.displayName : undefined
  const shown = (q.data ?? []).filter((s) => !teacherId || String(s.taughtBy) === teacherId)
  const days = new Map<string, ScheduleItem[]>()
  for (const s of shown) {
    const k = ymd(new Date(s.startsAt))
    days.set(k, [...(days.get(k) ?? []), s])
  }
  const week7 = Array.from({ length: 7 }, (_, i) => new Date(start.getFullYear(), start.getMonth(), start.getDate() + i))
  return (
    <>
      <PageHeader title="Lịch lớp" subtitle="Mọi lớp đang mở theo tuần" />
      <div className="flex flex-wrap items-center gap-2">
        <IconButton aria-label="Tuần trước" icon={staffIcon.chevronLeft} onClick={() => shift(-7)} />
        <IconButton aria-label="Tuần sau" icon={staffIcon.chevronRight} onClick={() => shift(7)} />
        <span className="text-[14px] font-bold">
          {dd(start)} - {dd(end)}
        </span>
        <Button variant="ghost" onClick={() => set('tuan', '')}>
          Hôm nay
        </Button>
        <div className="ml-auto flex w-full flex-wrap gap-2 sm:w-auto">
          <Select aria-label="Khóa học" className="w-full sm:w-52" value={courseId} onChange={(e) => set('courseId', e.target.value)}>
            <option value="">Khóa học</option>
            {courses.data?.map((c) => (
              <option key={c.id} value={c.id}>
                {c.title}
              </option>
            ))}
          </Select>
          <Select aria-label="Giáo viên" className="w-full sm:w-44" value={teacherId} onChange={(e) => set('gv', e.target.value)}>
            <option value="">Giáo viên</option>
            {currentTeacher && <option value={teacherId}>{currentTeacher}</option>}
            {teachers.map((t) => (
              <option key={t.id} value={t.id}>
                {t.name}
              </option>
            ))}
          </Select>
          <Select aria-label="Lớp" className="w-full sm:w-44" value={classId} onChange={(e) => set('classId', e.target.value)}>
            <option value="">Lớp</option>
            {classes.data?.pages.flatMap((p) => p.data).map((c) => (
              <option key={c.id} value={c.id}>
                {c.name}
              </option>
            ))}
          </Select>
        </div>
      </div>
      {q.isPending && <Loading />}
      {q.isError && <RetryError error={q.error} onRetry={() => q.refetch()} />}
      {q.data && conflicts.size > 0 && (
        <p role="note" className="rounded-[8px] border border-danger-bg bg-danger-bg/60 px-3 py-2 text-[13px] font-bold text-danger-fg">
          Có {conflicts.size} buổi trùng giờ cùng giáo viên trong tuần. Các buổi này được đánh dấu “Trùng giờ GV”.
        </p>
      )}
      {q.data && days.size === 0 && <Empty text={teacherId ? 'Giáo viên này chưa có buổi nào trong tuần.' : 'Tuần này chưa có buổi học nào.'} />}
      {q.data && days.size > 0 && (
        <div className="grid overflow-hidden rounded-[12px] border border-line bg-surface lg:grid-cols-7 lg:divide-x lg:divide-line">
          {week7.map((d, i) => {
            const items = days.get(ymd(d)) ?? []
            return (
              // Mobile chỉ hiện ngày có buổi; lg hiện đủ 7 cột.
              <section key={i} aria-label={`${DOW[i]} ${dd(d)}`} className={`min-w-0 border-t border-line first:border-t-0 lg:border-t-0 ${items.length === 0 ? 'hidden lg:block' : ''}`}>
                <h2 className="bg-muted px-3 py-2 text-xs font-bold text-ink-secondary">
                  {DOW[i]} · {dd(d).slice(0, 5)}
                </h2>
                <ul className="flex flex-col gap-2 p-2">
                  {items.map((s) => (
                    <li key={s.id} className={`flex flex-col gap-0.5 rounded-[8px] border-l-[3px] px-2.5 py-2 text-xs ${s.kind === 'TUTORING' ? 'border-ink-muted bg-muted' : 'border-brand bg-subtle'}`}>
                      <span className="font-bold">
                        {hm(s.startsAt)} - {hm(s.endsAt)}
                      </span>
                      <Link to={classPath(s.classId)} className="text-[13px] font-bold text-brand-strong hover:underline">
                        {s.className}
                      </Link>
                      <span className="text-ink-secondary">
                        {s.courseTitle} · {s.kind === 'TUTORING' ? 'Kèm 1-1' : 'Cả lớp'} · {MODE_LABEL[s.mode]}
                        {s.taughtByName ? ` · ${s.taughtByName}` : ''}
                      </span>
                      {s.status === 'CANCELLED' && <Status tone="danger">Đã hủy</Status>}
                      {conflicts.has(s.id) && <Status tone="danger">Trùng giờ GV</Status>}
                      {s.changed && <Status tone="warning">Đã đổi{s.previousStartsAt ? ` (giờ cũ ${fmtTime(s.previousStartsAt)})` : ''}</Status>}
                      {s.marked && <Status tone="success">Đã điểm danh</Status>}
                      {s.note && <span className="text-ink-secondary">Ghi chú: {s.note}</span>}
                    </li>
                  ))}
                </ul>
              </section>
            )
          })}
        </div>
      )}
    </>
  )
}
