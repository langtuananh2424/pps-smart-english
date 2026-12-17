import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { Navigate, useLocation, useParams } from 'react-router'
import { ApiError } from '../../lib/api'
import { fetchAttempt, fetchBank, fetchForcedParts, fetchOpenAttempt } from '../practice/api'
import { ForcedHintCam } from '../practice/listening/ForcedHintCam'
import { ForcedSummary, hasProgress } from '../practice/listening/ForcedSummary'
import { useForcedHints } from '../practice/listening/useForcedHints'
import { currentPart, useForcedQueue } from '../practice/listening/useForcedQueue'
import { Intro } from '../practice/Intro'
import { ErrorCard } from '../practice/StatusCard'
import type { Bank } from '../practice/types'
import { UnitNextContext, useUnitNext } from '../lectures/unitNext'
import { startIeltsAttempt } from './api'
import { ExamSession } from './ExamSession'
import { IeltsResult } from './IeltsResult'
import { ResultView } from '../practice/ResultView'
import { aiStageOf, isIeltsBank } from './parts'

const Loading = () => <p role="status" className="p-10 text-center font-bold text-ink-secondary">Đang tải…</p>

// /ielts/:bankId — khung thi IELTS Reading/Listening (FR-EX-05): màn bắt đầu → làm bài → kết quả. Chế độ do bộ/bài giao quyết định (D-155). Trong AppShell, ẩn thanh tab mobile và banner email.
export function IeltsPage() {
  const bankId = Number(useParams().bankId)
  const { search } = useLocation()
  const next = useUnitNext(bankId)
  const bank = useQuery({ queryKey: ['bank', bankId], queryFn: () => fetchBank(bankId), retry: false, staleTime: Infinity })
  const open = useQuery({ queryKey: ['bank', bankId, 'open-attempt'], queryFn: () => fetchOpenAttempt(bankId), enabled: bank.isSuccess, retry: false, staleTime: 0, gcTime: 0 })
  if (bank.isError) return <ErrorCard error={bank.error} onRetry={() => bank.refetch()} />
  if (open.isError) return <ErrorCard error={open.error} onRetry={() => open.refetch()} />
  if (!bank.data || open.data === undefined) return <Loading />
  if (!isIeltsBank(bank.data)) return <Navigate to={`/bai-tap/${bankId}${search}`} replace />
  return (
    <UnitNextContext.Provider value={next}>
      <Runner bank={bank.data} reloadBank={() => bank.refetch()} openAttemptId={open.data?.id ?? null} />
    </UnitNextContext.Provider>
  )
}

// Luyện ép (D-142) có kết quả riêng, không có band; còn lại là kết quả IELTS.
function Done({ bank, attemptId, onRetry, busy, error, queue }: { bank: Bank; attemptId: number; onRetry: (partIds?: number[]) => void; busy: boolean; error: string | null; queue: number[] }) {
  const q = useQuery({ queryKey: ['attempt', attemptId, 'result'], queryFn: () => fetchAttempt(attemptId), retry: false })
  if (q.isError) return <ErrorCard error={q.error} onRetry={() => q.refetch()} />
  if (!q.data) return <Loading />
  if (q.data.forced) return <ResultView bank={bank} initial={q.data} onRetry={onRetry} busy={busy} error={error} queue={queue} />
  return <IeltsResult bank={bank} attemptId={attemptId} onRetry={() => onRetry()} />
}

function Runner({ bank, reloadBank, openAttemptId }: { bank: Bank; reloadBank: () => Promise<unknown>; openAttemptId: number | null }) {
  const [attemptId, setAttemptId] = useState<number | null>(openAttemptId)
  const [doneId, setDoneId] = useState<number | null>(null)
  const [startError, setStartError] = useState<ApiError | Error | null>(null)
  const [starting, setStarting] = useState(false)

  // D-146: thứ tự hộp từ theo id lượt nên tải lại đề sau khi lượt đã mở.
  const open = async (id: number) => {
    await reloadBank()
    setAttemptId(id)
  }
  const start = async (partIds?: number[]) => {
    setStarting(true)
    setStartError(null)
    try {
      await open((await startIeltsAttempt(bank.id, partIds)).id)
      return true
    } catch (e) {
      // Đang có lượt dở (D-147: mỗi bộ một lượt mở, hai chế độ chung): làm tiếp lượt đó.
      const resume = e instanceof ApiError && e.code === 'attempt_in_progress' ? (e.details as { attemptId?: number } | undefined)?.attemptId : null
      if (resume) {
        await open(resume)
        return true
      }
      setStartError(e as Error)
      return false
    } finally {
      setStarting(false)
    }
  }
  // D-224: nộp từng phần thì hàng đợi do hook dùng chung điều khiển.
  const fq = useForcedQueue({ enabled: bank.playbackMode === 'LOCKED', queryKey: [bank.id], fetchStatus: () => fetchForcedParts(bank.id), start })
  const hints = useForcedHints(attemptId ?? 0, attemptId != null && bank.playbackMode === 'LOCKED')
  // D-210: Luyện ép làm lại theo part mở luôn lượt mới; làm lại cả bài về màn bắt đầu với bộ tải lại đủ câu (bản đang lưu có thể đã lọc).
  const retry = async (partIds?: number[]) => {
    if (partIds) {
      if (await fq.retry(partIds)) setDoneId(null)
      return
    }
    await reloadBank()
    setDoneId(null)
    setAttemptId(null)
  }

  // Đang ở màn kết quả (làm lại Luyện ép) thì lỗi hiện ngay đó, trừ khi bị chặn (403).
  const inResult = doneId != null && !(startError instanceof ApiError && startError.status === 403)
  if (startError && !inResult) return <ErrorCard error={startError} onRetry={startError instanceof ApiError && startError.status === 403 ? undefined : () => setStartError(null)} />
  // Viết/Nói: màn kết quả chung có nhận xét từng câu và khóa điểm khi còn đang chấm (D-147).
  if (doneId != null && aiStageOf(bank)) return <ResultView bank={bank} initial={{ id: doneId, bankId: bank.id }} onRetry={(ids) => void retry(ids)} busy={starting} error={startError?.message ?? null} />
  if (doneId != null) return <Done bank={bank} attemptId={doneId} onRetry={(ids) => void retry(ids)} busy={starting} error={startError?.message ?? null} queue={fq.queue} />
  if (attemptId != null) return (
    <>
      <ExamSession key={attemptId} bank={bank} attemptId={attemptId} onDone={setDoneId} forcedPart={currentPart(bank, fq.status)} />
      <ForcedHintCam hints={hints} />
    </>
  )
  if (fq.loading) return <Loading />
  // Đã làm một phần thì vào thẳng màn tổng kết thay cho Intro (D-224).
  if (hasProgress(fq.status)) return <ForcedSummary bank={bank} status={fq.status} queue={fq.queue} busy={starting} error={startError?.message ?? null} onRetry={(ids) => void fq.retry(ids)} />
  // Không có lượt dở và chưa nộp: chờ bấm "Bắt đầu" để không tốn lượt thi khi mở lại trang.
  return <Intro bank={bank} starting={starting} error={fq.error} onStart={() => void fq.begin()} />
}
