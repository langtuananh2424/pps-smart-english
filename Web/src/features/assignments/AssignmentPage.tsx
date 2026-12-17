import { Link, useParams } from 'react-router'
import { ApiError } from '../../lib/api'
import { BlockError, Skeleton } from '../home/BlockState'
import { btnNeutral } from '../lectures/ui'
import { pillNeutral, pillPrimary } from '../practice/questions/ui'
import { fetchAssignmentForcedParts, useMyAssignment, useMyResult } from './api'
import { useForcedQueue } from '../practice/listening/useForcedQueue'
import { AssignmentResult } from './AssignmentResult'
import type { Assignment } from './types'
import { CancelledCard } from './CancelledCard'
import { useStart } from './useStart'
import { aiPath, CANCELLED_NOTE, formatDue, isCancelled, isTodo, titleOf, typeOf } from './view'

const NotFound = () => (
  <div className="flex flex-col items-start gap-3">
    <h1 className="text-2xl font-black text-ink">Không tìm thấy bài được giao</h1>
    <Link to="/bai-giao" className={btnNeutral}>Về bài được giao</Link>
  </div>
)

function StartCard({ a }: { a: Assignment }) {
  const { start, busy, error } = useStart(a)
  // D-222: bài Luyện ép nộp từng phần thì mở phần chưa làm đầu tiên.
  const fq = useForcedQueue({ enabled: a.bankId != null && !a.questionType, queryKey: [a.classId, a.id], fetchStatus: () => fetchAssignmentForcedParts(a.classId, a.id), start })
  const resuming = !!fq.status?.byPart && fq.status.parts.some((p) => p.done)
  return (
    <section className="mx-auto mt-6 flex max-w-lg flex-col items-center gap-3 rounded-lg border border-line-subtle bg-surface p-6 text-center shadow-edge-card">
      <span className="rounded-full bg-subtle px-3 py-1 text-xs font-extrabold text-brand-strong">{a.myStatus === 'OVERDUE' ? 'Bài đã quá hạn' : typeOf(a)}</span>
      <h1 className="text-2xl font-black text-ink">{titleOf(a)}</h1>
      <p className="font-semibold text-ink-secondary">Bài giáo viên giao · Hạn {formatDue(a.dueAt)}</p>
      {a.myStatus === 'OVERDUE' && <p className="font-semibold text-ink-secondary">Bạn vẫn có thể nộp. Bài sẽ được đánh dấu Nộp trễ.</p>}
      {a.questionType && (
        <div className="rounded-md bg-subtle p-3 text-sm font-semibold text-ink-secondary">
          <strong className="block font-extrabold text-brand-strong">Lượt chấm của bài được giao</strong>
          Bài này không trừ lượt chấm tuần của bạn.
        </div>
      )}
      {(error ?? fq.error) && <p role="alert" className="text-sm font-bold text-danger">{error ?? fq.error}</p>}
      <div className="flex flex-wrap justify-center gap-3">
        {a.questionType ? <Link to={aiPath(a)} className={pillPrimary}>Bắt đầu làm bài</Link>
          : <button type="button" disabled={busy || fq.loading} onClick={() => void fq.begin()} className={pillPrimary}>{busy ? 'Đang bắt đầu…' : resuming ? 'Làm tiếp' : 'Bắt đầu làm bài'}</button>}
        <Link to="/bai-giao" className={pillNeutral}>Về bài được giao</Link>
      </div>
    </section>
  )
}

// /lop/:classId/bai-giao/:assignmentId — đích của thông báo bài giao: chưa nộp thì bắt đầu, đã nộp thì xem kết quả.
export function AssignmentPage() {
  const p = useParams()
  const classId = Number(p.classId)
  const id = Number(p.assignmentId)
  const one = useMyAssignment(classId, id)
  const a = one.data?.classId === classId ? one.data : undefined // URL sai lớp thì như không tìm thấy
  const done = !!a && !isTodo(a.myStatus)
  const mine = useMyResult(classId, id, done)
  if (one.error instanceof ApiError && one.error.status === 404) return <NotFound />
  if (one.isError) return <BlockError onRetry={() => void one.refetch()} />
  if (one.isPending && one.fetchStatus !== 'idle') return <Skeleton className="h-64" /> // idle + pending: id không hợp lệ, không gọi API
  if (!a) return <NotFound />
  if (!done) return isCancelled(a) ? <CancelledCard a={a} /> : <StartCard a={a} />
  if (mine.isError) return <BlockError onRetry={() => void mine.refetch()} />
  return mine.data ? <AssignmentResult a={a} r={mine.data} /> : <Skeleton className="h-64" />
}
