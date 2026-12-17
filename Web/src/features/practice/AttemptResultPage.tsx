import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Navigate, useLocation, useNavigate, useParams } from 'react-router'
import { ApiError } from '../../lib/api'
import { startAssignment } from '../assignments/api'
import { runPath } from '../assignments/useStart'
import { fetchAttempt, fetchBank, startAttempt } from './api'
import { ResultView } from './ResultView'
import { ErrorCard } from './StatusCard'

const Loading = () => <p role="status" className="p-10 text-center font-bold text-ink-secondary">Đang tải…</p>

// /bai-tap/:bankId/ket-qua/:attemptId — mở kết quả một lượt theo mã (đích của thông báo EXERCISE_GRADED, D-149).
// Lượt của người khác hoặc không tồn tại: máy chủ trả 404 attempt_not_found.
export function AttemptResultPage() {
  const p = useParams()
  const bankId = Number(p.bankId)
  const attemptId = Number(p.attemptId)
  const navigate = useNavigate()
  const { state } = useLocation()
  const qc = useQueryClient()
  const [busy, setBusy] = useState(false)
  const [startError, setStartError] = useState<string | null>(null)
  const attempt = useQuery({ queryKey: ['attempt', attemptId, 'result'], queryFn: () => fetchAttempt(attemptId), retry: false })
  const bank = useQuery({ queryKey: ['bank', bankId], queryFn: () => fetchBank(bankId), retry: false, staleTime: Infinity })

  // D-152: lượt Luyện thêm gắn bộ neo không mở được như bộ thường (thông báo EXERCISE_GRADED): chuyển sang màn riêng.
  if (attempt.data && bank.error instanceof ApiError && bank.error.code === 'bank_not_found') return <Navigate to={`/bai-tap/luyen-them/${attemptId}`} replace />
  const err = attempt.error ?? bank.error
  if (err) return <ErrorCard error={err} onRetry={() => void (attempt.isError ? attempt.refetch() : bank.refetch())} />
  if (!attempt.data || !bank.data) return <Loading />
  // Mã bộ trong đường dẫn lệch lượt: coi như không có lượt này.
  if (attempt.data.bankId !== bankId) return <ErrorCard error={new ApiError(404, 'attempt_not_found', 'Không tìm thấy lượt làm bài')} />
  // Lượt chưa nộp chưa có kết quả: về màn làm bài để làm tiếp.
  const { assignment: asg, forced } = attempt.data
  if (!attempt.data.submittedAt) return <Navigate to={asg ? runPath(asg, attemptId) : `/bai-tap/${bankId}`} state={state} replace />
  // D-210: làm lại theo part bắt đầu lượt ở đây rồi bỏ bộ và lượt mở đã lưu (bộ có thể đã lọc theo lượt) trước khi sang màn làm bài.
  // Lượt Luyện ép của bài giao thì làm lại trong bài giao; bài giao thường đã nộp thì làm lại là tự học (D-143).
  const assignment = forced ? asg : undefined
  const retry = async (partIds?: number[]) => {
    // D-224: mỗi lượt một phần, hàng đợi mang sang màn làm bài.
    const [ids, forcedQueue] = forced?.byPart && partIds ? [partIds.slice(0, 1), partIds] : [partIds, []]
    const go = (id?: number) => {
      qc.removeQueries({ queryKey: ['bank', bankId] })
      navigate(assignment && id ? runPath(assignment, id) : `/bai-tap/${bankId}`, { state: { ...state, forcedQueue } })
    }
    if (!partIds && !assignment) return go()
    setBusy(true)
    setStartError(null)
    try {
      go((await (assignment ? startAssignment(assignment.classId, assignment.id, ids) : startAttempt(bankId, ids))).id)
    } catch (e) {
      if (e instanceof ApiError && e.code === 'attempt_in_progress') go((e.details as { attemptId?: number } | undefined)?.attemptId) // đang có lượt dở: làm tiếp
      else setStartError(e instanceof Error ? e.message : 'Không bắt đầu được, thử lại sau.')
    } finally {
      setBusy(false)
    }
  }
  return <ResultView bank={bank.data} initial={attempt.data} past onRetry={(ids) => void retry(ids)} busy={busy} error={startError} />
}
