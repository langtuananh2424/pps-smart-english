import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { Navigate, useLocation, useNavigate, useParams, useSearchParams } from 'react-router'
import { UnitNextContext, unitQuery, useUnitNext } from '../lectures/unitNext'
import { ApiError } from '../../lib/api'
import { fetchBank, fetchForcedParts, fetchOpenAttempt, startAttempt } from './api'
import { isIeltsBank } from '../ielts/parts'
import { Intro } from './Intro'
import { ForcedSummary, hasProgress } from './listening/ForcedSummary'
import { useForcedHints } from './listening/useForcedHints'
import { currentPart, useForcedQueue } from './listening/useForcedQueue'
import { Player } from './Player'
import { ResultView } from './ResultView'
import { ErrorCard } from './StatusCard'
import type { Answers, AttemptResult, Bank } from './types'

const Loading = () => <p role="status" className="p-10 text-center font-bold text-ink-secondary">Đang tải…</p>

// /bai-tap/:bankId — màn tập trung trong AppShell (ẩn thanh tab mobile và banner email): giới thiệu → làm bài → kết quả (FR-EX-01..06).
export function PracticePage() {
  const bankId = Number(useParams().bankId)
  // key: sang bộ kế tiếp vẫn cùng route, phải bỏ kết quả và lượt làm của bộ trước
  return <BankScreen key={bankId} bankId={bankId} />
}

function BankScreen({ bankId }: { bankId: number }) {
  // shortcut: bài kiểm tra khóa chỉ nhận biết qua ?khoa do link ở trang khóa gắn; lượt dở mở từ nơi khác thì mất và rơi về ResultView — nâng cấp khi backend trả courseId và purpose.
  const params = useSearchParams()[0]
  const khoa = params.get('khoa')
  const unit = params.get('unit')
  // Có ?unit thì ?khoa chỉ là ngữ cảnh unit, không phải bài kiểm tra khóa.
  return (
    <UnitNextContext.Provider value={useUnitNext(bankId)}>
      <PracticeSession bankId={bankId} courseId={unit == null ? khoa : null} unitSearch={khoa && unit ? unitQuery(encodeURIComponent(khoa), encodeURIComponent(unit)) : ''} />
    </UnitNextContext.Provider>
  )
}

/** Có thể nhúng trực tiếp trong Không gian học (LessonPage) để chuyển bài giảng ↔ bài tập không tải lại trang. */
export function PracticeSession({ bankId, courseId = null, embedded = false, onExit, unitSearch = '' }: { bankId: number; courseId?: string | null; embedded?: boolean; onExit?: () => void; unitSearch?: string }) {
  const { state } = useLocation()
  const bank = useQuery({ queryKey: ['bank', bankId], queryFn: () => fetchBank(bankId), retry: false, staleTime: Infinity })
  const open = useQuery({ queryKey: ['bank', bankId, 'open-attempt'], queryFn: () => fetchOpenAttempt(bankId), enabled: bank.isSuccess, retry: false, staleTime: 0, gcTime: 0 })

  if (bank.isError) return <ErrorCard error={bank.error} onRetry={() => bank.refetch()} />
  if (open.isError) return <ErrorCard error={open.error} onRetry={() => open.refetch()} />
  if (!bank.data || open.data === undefined) return <Loading />
  // D-151: bộ IELTS Reading/Listening mở khung thi riêng; bài kiểm tra khóa (?khoa) giữ đường cũ.
  if (!courseId && isIeltsBank(bank.data)) return <Navigate to={`/ielts/${bankId}${unitSearch}`} state={state} replace />
  return <Runner bank={bank.data} reloadBank={() => bank.refetch()} openAttemptId={open.data?.id ?? null} courseId={courseId} embedded={embedded} onExit={onExit} />
}

function Runner({ bank, reloadBank, openAttemptId, courseId, embedded, onExit }: { bank: Bank; reloadBank: () => Promise<unknown>; openAttemptId: number | null; courseId: string | null; embedded?: boolean; onExit?: () => void }) {
  const navigate = useNavigate()
  const { state } = useLocation()
  const [attemptId, setAttemptId] = useState<number | null>(openAttemptId)
  const [done, setDone] = useState<{ result: AttemptResult; answers?: Answers } | null>(null)
  const [starting, setStarting] = useState(false)
  const [startError, setStartError] = useState<ApiError | Error | null>(null)

  // D-146: thứ tự hộp từ theo id lượt; bộ tải trước khi có lượt mang seed 0 nên tải lại sau khi lượt đã mở rồi mới hiện Player.
  const open = async (id: number) => {
    await reloadBank()
    setAttemptId(id)
  }

  // Trả true khi đã mở được lượt (kể cả làm tiếp lượt dở).
  const start = async (partIds?: number[]) => {
    setStarting(true)
    setStartError(null)
    try {
      await open((await startAttempt(bank.id, partIds)).id)
      return true
    } catch (e) {
      // Đang có lượt dở (nơi khác, hoặc bấm Bắt đầu hai lần): làm tiếp lượt đó thay vì báo lỗi (D-147: mỗi bộ một lượt mở).
      const resume = e instanceof ApiError && (e.code === 'exam_in_progress' || e.code === 'attempt_in_progress') ? (e.details as { attemptId?: number } | undefined)?.attemptId : null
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

  // D-224: nộp từng phần thì hàng đợi các phần do hook điều khiển; bộ không nộp từng phần giữ D-210 (gửi cả mảng partIds một lượt).
  const fq = useForcedQueue({ enabled: bank.playbackMode === 'LOCKED', queryKey: [bank.id], fetchStatus: () => fetchForcedParts(bank.id), start })
  const hints = useForcedHints(attemptId ?? 0, attemptId != null && bank.playbackMode === 'LOCKED')
  // D-210: làm lại theo part mở luôn lượt mới (lỗi hiện ngay tại màn kết quả); làm lại cả bài về Intro.
  // Bộ đang lưu có thể là bản đã lọc theo lượt part nên tải lại cho đủ câu trước khi về Intro.
  const retry = async (partIds?: number[]) => {
    if (partIds) {
      if (await fq.retry(partIds)) setDone(null)
      return
    }
    setStartError(null)
    if (done?.result.forced) await reloadBank()
    setDone(null)
    setAttemptId(null)
  }

  // Khóa/hết lượt thi là lỗi chặn; lỗi khác (mạng, 429) chỉ báo ngay trên nút Bắt đầu.
  if (startError instanceof ApiError && startError.status === 403) return <ErrorCard error={startError} />
  if (startError instanceof ApiError && (startError.code === 'exam_attempts_exhausted' || startError.code === 'bank_assigned_as_exam' || startError.code === 'practice_set_course_required' || startError.status === 402)) return <ErrorCard error={startError} />
  if (done) return <ResultView bank={bank} initial={done.result} answers={done.answers} embedded={embedded} onExit={onExit} onRetry={(ids) => void retry(ids)} busy={starting} error={startError ? startError.message : null} queue={fq.queue} />
  if (attemptId != null) return <Player key={attemptId} bank={bank} attemptId={attemptId} embedded={embedded} part={currentPart(bank, fq.status)} forcedHints={hints} back={onExit ? { to: '#', label: 'Quay lại bài giảng', onClick: onExit } : undefined} onDone={(result, answers) =>
    // Luyện ép có kết quả riêng (D-142): không chuyển sang màn kiểm tra khóa.
    courseId && !result.forced ? navigate(`/bai-tap/khoa/${encodeURIComponent(courseId)}/kiem-tra/${result.id}/ket-qua`, { replace: true, state }) : setDone({ result, answers })
  } />
  if (fq.loading) return <Loading />
  // Đã làm một phần thì vào thẳng màn tổng kết thay cho Intro (D-224).
  if (hasProgress(fq.status)) return <ForcedSummary bank={bank} status={fq.status} queue={fq.queue} busy={starting} error={startError ? startError.message : null} onRetry={(ids) => void fq.retry(ids)} />
  return (
    <div className={embedded ? 'rounded-[20px] border border-line bg-page p-4' : 'flex flex-1 flex-col bg-page px-4'}>
      <Intro bank={bank} starting={starting} error={startError ? startError.message : fq.error} onStart={() => void fq.begin()} />
    </div>
  )
}
