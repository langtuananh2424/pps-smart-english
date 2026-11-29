import { useState } from 'react'
import { useSearchParams } from 'react-router'
import { PageHead, Section, WriteError, btnPrimary } from '../admin/ui'
import { AttendanceHistory } from './AttendanceHistory'
import { AttendanceList, type Mark } from './AttendanceList'
import { base, KICKER } from './format'
import { useAttendance, useClassSessions, useMarkAttendance, type AttendanceRow, type Session } from './scheduleApi'
import { fmtDay, fmtRange, isCancelled } from './scheduleFormat'
import { btnOutline, Gate, NavLinkBtn, useNum } from './ui'

function AttendanceForm({ rows, session }: { rows: AttendanceRow[]; session: Session }) {
  const [marks, setMarks] = useState<Record<number, Mark>>(() => Object.fromEntries(rows.map((r) => [r.userId, { status: r.status, note: r.note ?? '' }])))
  const [history, setHistory] = useState(false)
  const [saved, setSaved] = useState(false)
  const save = useMarkAttendance(session.classId, session.id)
  const early = new Date(session.startsAt).getTime() > Date.now()
  const blocked = early || isCancelled(session)
  const chosen = rows.filter((r) => marks[r.userId]?.status).length
  const run = () => {
    setSaved(false)
    const body = rows.flatMap((r) => {
      const m = marks[r.userId]
      return m?.status ? [{ userId: r.userId, status: m.status, note: m.note.trim() || (r.note ? '' : undefined) }] : []
    })
    save.mutate(body, { onSuccess: () => setSaved(true) })
  }
  const change = (id: number, m: Mark) => (setSaved(false), setMarks((s) => ({ ...s, [id]: m })))
  return (
    <>
      {early && !isCancelled(session) && (
        <p role="status" className="rounded-md bg-reward-bg p-3 font-bold text-reward-fg">Chưa đến giờ: buổi bắt đầu lúc {fmtRange(session.startsAt, session.endsAt)}, chưa điểm danh được.</p>
      )}
      {isCancelled(session) && <p role="status" className="rounded-md bg-danger-bg p-3 font-bold text-danger-fg">Buổi học đã hủy, không điểm danh được.</p>}
      <div>
        <button type="button" disabled={blocked} onClick={() => setMarks((s) => ({ ...s, ...Object.fromEntries(rows.map((r) => [r.userId, { status: 'PRESENT' as const, note: s[r.userId]?.note ?? '' }])) }))} className={btnPrimary}>
          Đánh dấu tất cả có mặt
        </button>
      </div>
      <Section title="Học viên trong buổi">
        <p className="text-sm font-semibold text-ink-secondary">{chosen}/{rows.length} học viên đã chọn trạng thái</p>
        {rows.length === 0 ? <p className="font-semibold text-ink-secondary">Buổi này chưa có học viên.</p> : <AttendanceList rows={rows} marks={marks} disabled={blocked} onChange={change} />}
      </Section>
      {save.isError && <WriteError error={save.error} onRetry={run} />}
      {saved && <p role="status" className="font-bold text-success-fg">Đã lưu điểm danh.</p>}
      <div className="flex flex-wrap gap-2">
        <button type="button" disabled={blocked || chosen === 0 || save.isPending} onClick={run} className={btnPrimary}>Lưu điểm danh</button>
        <button type="button" aria-pressed={history} onClick={() => setHistory((h) => !h)} className={btnOutline}>Lịch sử sửa</button>
        <NavLinkBtn to={`${base}/lich?lop=${session.classId}`}>Quay lại lịch</NavLinkBtn>
      </div>
      {history && <AttendanceHistory classId={session.classId} id={session.id} names={new Map(rows.map((r) => [r.userId, r.displayName]))} />}
    </>
  )
}

// #60, FR-SES-03/04: điểm danh một buổi (đã điểm danh vẫn sửa được, mọi lần sửa ghi lịch sử). Figma tc-att, tc-early, tc-hist.
export function AttendancePage() {
  const classId = useNum('classId')
  const id = useNum('sessionId')
  const sessions = useClassSessions(classId, true, useSearchParams()[0].get('ngay'))
  const rows = useAttendance(classId, id)
  return (
    <>
      <PageHead kicker={KICKER} title="Điểm danh buổi học" sub="Chọn trạng thái cho từng học viên trong lớp." />
      <Gate q={sessions}>
        {(list) => {
          const s = list.find((x) => x.id === id)
          if (!s) return <p role="alert" className="font-bold text-ink-secondary">Không tìm thấy buổi học.</p>
          return (
            <>
              <p className="font-extrabold text-ink">{fmtDay(s.startsAt)} · {fmtRange(s.startsAt, s.endsAt)}</p>
              <Gate q={rows}>{(r) => <AttendanceForm rows={r} session={s} />}</Gate>
            </>
          )
        }}
      </Gate>
    </>
  )
}
