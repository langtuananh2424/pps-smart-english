import { useState } from 'react'
import { Link } from 'react-router'
import { Button, ButtonLink, Card, DataTable, PageHeader, Status, type Column, type StatusTone } from '../../components/staff'
import { ApiError } from '../../lib/api'
import { WriteError } from '../admin/ui'
import { useAssignmentProgress, useCancelAssignment, useClassAssignments, useSetMode, type AsgMode, type AsgProgressRow, type TeachAssignment } from './api'
import { asgState, asgTitle, ASG_MODE_LABEL, base, classPath, fmtTime, PROGRESS_LABEL, score } from './format'
import { Confirm, Gate, useNum } from './ui'

const camScore = (r: AsgProgressRow) => {
  if (r.aiScore != null) return score(r.aiScore, r.maxScore)
  return !r.forced && (r.status === 'SUBMITTED' || r.status === 'LATE') ? 'Cam đang chấm' : '—'
}

function ModeBox({ a, locked }: { a: TeachAssignment; locked: boolean }) {
  const set = useSetMode(a.classId, a.id)
  const e = set.error
  return (
    <fieldset disabled={locked || set.isPending} className="flex flex-col gap-1">
      <legend className="text-xs font-bold text-ink-secondary">Chế độ làm bài</legend>
      <div className="flex flex-wrap gap-4">
        {(['PRACTICE', 'EXAM'] as const).map((m: AsgMode) => (
          <label key={m} className="flex min-h-11 items-center gap-2 font-bold text-ink">
            <input type="radio" name="asg-mode" checked={a.mode === m} onChange={() => set.mutate(m)} className="size-5 accent-brand-strong" />
            {ASG_MODE_LABEL[m]}
          </label>
        ))}
      </div>
      {locked && <p className="text-sm font-semibold text-ink-secondary">Đã có học viên bắt đầu làm nên không đổi chế độ được.</p>}
      {e && (e instanceof ApiError && e.code === 'assignment_mode_locked'
        ? <p role="alert" className="font-bold text-danger-fg">Đã có học viên bắt đầu làm, không đổi chế độ được.</p>
        : <WriteError error={e} />)}
    </fieldset>
  )
}

const TONE: Record<AsgProgressRow['status'], StatusTone> = {
  SUBMITTED: 'success',
  LATE: 'warning',
  OVERDUE: 'danger',
  NOT_SUBMITTED: 'neutral',
  NOT_PASSED: 'danger',
  LATE_NOT_PASSED: 'danger',
}

const columns = (classId: number, id: number): Column<AsgProgressRow>[] => [
  {
    key: 'student',
    header: 'Học viên',
    render: (r) =>
      r.attemptId != null ? (
        <Link to={classPath(classId, `/bai-giao/${id}/bai-nop/${r.attemptId}`)} aria-label={`Mở bài nộp của ${r.displayName}`} className="font-bold text-ink hover:text-brand-strong">
          {r.displayName}
        </Link>
      ) : (
        r.displayName
      ),
  },
  { key: 'status', header: 'Trạng thái', render: (r) => <Status tone={TONE[r.status]}>{PROGRESS_LABEL[r.status]}</Status> },
  { key: 'cam', header: 'Điểm Cam chấm', numeric: true, render: camScore },
  { key: 'final', header: 'Điểm cuối', numeric: true, render: (r) => score(r.finalScore, r.maxScore) },
]

// #61, FR-ASG-04: tiến độ nộp bài; chấm đi từ đây.
export function SubmissionsPage() {
  const classId = useNum('classId')
  const id = useNum('assignmentId')
  const list = useClassAssignments(classId)
  const rows = useAssignmentProgress(classId, id)
  const cancel = useCancelAssignment(classId, id)
  const [asking, setAsking] = useState(false)
  const a = list.data?.find((x) => x.id === id)
  const cancelled = a?.status === 'CANCELLED'
  const st = a && asgState(a)
  return (
    <>
      <PageHeader
        title={a ? asgTitle(a) : 'Tiến độ nộp bài'}
        status={st && <Status tone={st.danger ? 'neutral' : 'success'}>{st.label}</Status>}
        subtitle={a ? `Hạn nộp ${fmtTime(a.dueAt)}` : undefined}
        breadcrumb={[{ label: 'Lớp của tôi', to: base }, { label: 'Bài đã giao', to: classPath(classId, '/bai-giao') }, { label: a ? asgTitle(a) : 'Tiến độ nộp bài' }]}
        actions={a && !cancelled && <Button variant="danger" onClick={() => setAsking(true)}>Hủy bài giao</Button>}
      />
      {a && a.questionId == null && !cancelled && (
        <Card>
          <ModeBox a={a} locked={!!rows.data?.some((r) => r.attemptId != null)} />
        </Card>
      )}
      {a && a.questionId == null && cancelled && a.mode && <p className="font-semibold text-ink">Chế độ: {ASG_MODE_LABEL[a.mode]}</p>}
      <Gate q={rows}>
        {(rs) => <DataTable caption="Tiến độ nộp bài" columns={columns(classId, id)} rows={rs} rowKey={(r) => r.userId} />}
      </Gate>
      <div>
        <ButtonLink to={classPath(classId, '/bai-giao')}>Về bài đã giao</ButtonLink>
      </div>
      {asking && (
        <Confirm title="Hủy bài giao?" yes="Hủy bài giao" busy={cancel.isPending} onNo={() => { setAsking(false); cancel.reset() }}
          onYes={() => cancel.mutate(undefined, { onSuccess: () => setAsking(false) })}
          body="Học viên sẽ không nộp thêm được; bài đã nộp vẫn được giữ."
          error={cancel.isError && <WriteError error={cancel.error} />} />
      )}
    </>
  )
}
