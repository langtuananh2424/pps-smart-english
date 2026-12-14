import { useState } from 'react'
import { useSearchParams } from 'react-router'
import { Button, ButtonLink, Card, PageHeader, staffIcon } from '../../components/staff'
import { WriteError } from '../admin/ui'
import { AttendanceHistory } from './AttendanceHistory'
import { AttendanceList, type Mark } from './AttendanceList'
import { base } from './format'
import { useAttendance, useClassSessions, useMarkAttendance, type AttendanceRow, type Session } from './scheduleApi'
import { fmtDay, fmtRange, isCancelled } from './scheduleFormat'
import { Gate, useNum } from './ui'

const crumbs = [{ label: 'Lịch buổi học', to: `${base}/lich` }, { label: 'Điểm danh' }]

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
  const markAll = () => setMarks((s) => ({ ...s, ...Object.fromEntries(rows.map((r) => [r.userId, { status: 'PRESENT' as const, note: s[r.userId]?.note ?? '' }])) }))
  return (
    <>
      <PageHeader
        title="Điểm danh buổi học"
        subtitle={<>{fmtDay(session.startsAt)} · {fmtRange(session.startsAt, session.endsAt)} · <span>{chosen}/{rows.length} học viên đã chọn trạng thái</span></>}
        breadcrumb={crumbs}
        actions={
          <>
            <ButtonLink to={`${base}/lich?lop=${session.classId}`} variant="ghost">Quay lại lịch</ButtonLink>
            <Button aria-pressed={history} onClick={() => setHistory((h) => !h)}>Lịch sử sửa</Button>
            <Button disabled={blocked} onClick={markAll} icon={staffIcon.check}>Đánh dấu tất cả có mặt</Button>
            <Button variant="primary" disabled={blocked || chosen === 0 || save.isPending} onClick={run}>Lưu điểm danh</Button>
          </>
        }
      />
      {early && !isCancelled(session) && (
        <p role="status" className="rounded-[8px] bg-reward-bg p-3 text-[13px] font-bold text-reward-fg">Chưa đến giờ: buổi bắt đầu lúc {fmtRange(session.startsAt, session.endsAt)}, chưa điểm danh được.</p>
      )}
      {isCancelled(session) && <p role="status" className="rounded-[8px] bg-danger-bg p-3 text-[13px] font-bold text-danger-fg">Buổi học đã hủy, không điểm danh được.</p>}
      {rows.length === 0 ? <Card><p className="font-semibold text-ink-secondary">Buổi này chưa có học viên.</p></Card> : <AttendanceList rows={rows} marks={marks} disabled={blocked} onChange={change} />}
      {save.isError && <WriteError error={save.error} onRetry={run} />}
      {saved && <p role="status" className="font-bold text-success-fg">Đã lưu điểm danh.</p>}
      {history && <AttendanceHistory classId={session.classId} id={session.id} names={new Map(rows.map((r) => [r.userId, r.displayName]))} />}
    </>
  )
}

// #60, FR-SES-03/04: điểm danh một buổi (đã điểm danh vẫn sửa được, mọi lần sửa ghi lịch sử).
export function AttendancePage() {
  const classId = useNum('classId')
  const id = useNum('sessionId')
  const sessions = useClassSessions(classId, true, useSearchParams()[0].get('ngay'))
  const rows = useAttendance(classId, id)
  return (
    <Gate q={sessions}>
      {(list) => {
        const s = list.find((x) => x.id === id)
        if (!s) {
          return (
            <>
              <PageHeader title="Điểm danh buổi học" breadcrumb={crumbs} />
              <p role="alert" className="font-bold text-ink-secondary">Không tìm thấy buổi học.</p>
            </>
          )
        }
        return <Gate q={rows}>{(r) => <AttendanceForm rows={r} session={s} />}</Gate>
      }}
    </Gate>
  )
}
