import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Navigate, useNavigate, useParams } from 'react-router'
import { ApiError } from '../../lib/api'
import { fetchAttempt, fetchBank } from '../practice/api'
import { Player } from '../practice/Player'
import { ResultView } from '../practice/ResultView'
import { ErrorCard } from '../practice/StatusCard'
import type { Answers, AttemptResult } from '../practice/types'
import { fetchAssignmentForcedParts, useMyAssignment } from './api'
import { useForcedHints } from '../practice/listening/useForcedHints'
import { currentPart, useForcedQueue } from '../practice/listening/useForcedQueue'
import type { Assignment } from './types'
import { useStart } from './useStart'
import { CancelledCard } from './CancelledCard'
import { detailPath, formatDue, isCancelled } from './view'

const Loading = () => <p role="status" className="p-10 text-center font-bold text-ink-secondary">Đang tải…</p>

// Luyện ép (D-143): xem kết quả lượt vừa nộp; "Làm lại" mở luôn lượt mới.
type Queue = ReturnType<typeof useForcedQueue>
function ForcedResult({ bank, forced, fq, busy, error }: { bank: Parameters<typeof ResultView>[0]['bank']; forced: { result: AttemptResult; answers?: Answers }; fq: Queue; busy: boolean; error: string | null }) {
  // Nộp từng phần (D-224): hàng đợi ở trang cha vì đổi lượt là đổi bộ tải và màn này dựng lại.
  const retry = (ids?: number[]) => void (fq.retry(ids))
  return <ResultView bank={bank} initial={forced.result} answers={forced.answers} onRetry={retry} busy={busy} error={error} queue={fq.queue} />
}

// /lop/:classId/bai-giao/:assignmentId/lam-bai/:attemptId — làm bài bộ câu hỏi được giao, dùng lại Player và ResultView (FR-ASG-02).
export function AssignmentRunPage() {
  const p = useParams()
  const classId = Number(p.classId)
  const id = Number(p.assignmentId)
  const attemptId = Number(p.attemptId)
  const navigate = useNavigate()
  const qc = useQueryClient()
  const [forced, setForced] = useState<{ attemptId: number; result: AttemptResult; answers?: Answers } | null>(null)
  const list = useMyAssignment(classId, id)
  const a = list.data?.classId === classId ? list.data : undefined // URL sai lớp thì như không tìm thấy
  const bankId = a?.bankId ?? null
  // Tải bộ sau khi lượt đã mở: thứ tự hộp từ theo id lượt (D-146).
  const bank = useQuery({ queryKey: ['assignment-bank', attemptId], queryFn: () => fetchBank(bankId!), enabled: bankId != null, retry: false, staleTime: Infinity })
  const { start, busy, error: startError } = useStart(a)
  const fq = useForcedQueue({ enabled: bank.data?.playbackMode === 'LOCKED', queryKey: [classId, id], fetchStatus: () => fetchAssignmentForcedParts(classId, id), start })
  const hints = useForcedHints(attemptId, bank.data?.playbackMode === 'LOCKED')
  const attempt = useQuery({ queryKey: ['attempt', attemptId, 'result'], queryFn: () => fetchAttempt(attemptId), retry: false, staleTime: 0, gcTime: 0 })

  // Bài không thuộc mình hoặc 404 (lượt của người khác) xét trước lỗi tải chung.
  const err = list.error ?? bank.error ?? attempt.error
  if ((list.data && !bankId) || (err instanceof ApiError && err.status === 404)) return <Navigate to="/bai-giao" replace />
  if (err) return <ErrorCard error={err} onRetry={() => void (list.isError ? list.refetch() : bank.isError ? bank.refetch() : attempt.refetch())} />
  if (!a || !bank.data || !attempt.data) return <Loading />
  const back = () => navigate(detailPath(a), { replace: true })
  // Luyện ép làm lại nhiều lần nên xem kết quả ngay tại đây (chỉ của lượt này); còn lại sang màn kết quả bài giao.
  if (forced?.attemptId === attemptId) return <ForcedResult bank={bank.data} forced={forced} fq={fq} busy={busy} error={startError} />
  if (attempt.data.submittedAt) return <Navigate to={detailPath(a)} replace />
  if (isCancelled(a)) return <CancelledCard a={a} /> // D-153: lượt dở của bài đã hủy không làm tiếp được
  return (
    <>
      <p className="bg-subtle px-4 py-2 text-center text-sm font-extrabold text-brand-strong">Bài giáo viên giao · Hạn {formatDue(a.dueAt)}</p>
      <Player key={attemptId} bank={bank.data} attemptId={attemptId} part={currentPart(bank.data, fq.status)} forcedHints={hints} onDone={async (result, answers) => {
        await qc.invalidateQueries({ queryKey: ['me', 'assignments'] }) // làm mới trạng thái trước khi về màn bài giao
        if (result.forced) setForced({ attemptId, result, answers })
        else back()
      }} />
    </>
  )
}
