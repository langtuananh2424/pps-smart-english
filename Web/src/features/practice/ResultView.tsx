import { useQuery } from '@tanstack/react-query'
import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router'
import { BuyMoreLink } from './ai/QuotaGate'
import { allowsMotion } from './QuestionFeedback'
import { playSfx } from './sfx'
import { chip } from '../lectures/ui'
import { labelOf } from '../exercises/format'
import { fetchAttempt } from './api'
import { useGrammarElements } from './elements'
import { describeAnswer } from './describe'
import { IdentifyDetail, OrderDetail } from './ResultDetails'
import { isAnswerable } from './questions/registry'
import { isAiType, isReflexClip, isReflexSet, isReflexType } from '../exercises/format'
import { ChoiceNotes } from './ChoiceNotes'
import { AiReview } from './AiReview'
import { ReflexSetResult } from './speakingReflex/ReflexSetResult'
import { ReflexClipResult } from './reflexClip/ReflexClipResult'
import { PendingCard } from './PendingCard'
import { VideoResult } from './video/VideoResult'
import { hasVideoQuiz } from './video/quizQuestions'
import { QuestionStem } from './QuestionStem'
import { ResultList } from './ResultList'
import { useAiOutcomes } from './useAiOutcomes'
import { ForcedResultView } from './listening/ForcedResultView'
import { ResultBreakdown } from './ResultBreakdown'
import { ResultCamBubble } from './ResultCamBubble'
import { CamMascot } from '../gamification/cam/CamMascot'
import { XpEarned } from '../gamification/XpEarned'
import { useBackTo } from './useBackTo'
import { UnitNextSlot } from '../lectures/unitNext'
import { pillPrimary } from './questions/ui'
import type { Answers, AttemptResult, Bank, GroupLayout, Question, QuestionResult } from './types'

export const POLL_MS = 3000
export const POLL_LIMIT_MS = 120_000
// Giữ số lẻ, tối đa 2 chữ số (D-44).
export const formatScore = (n: number) => String(Math.round(n * 100) / 100)

interface Props {
  bank: Bank
  initial: AttemptResult
  answers?: Answers
  onRetry: (partIds?: number[]) => void
  past?: boolean // xem lại lượt cũ: không bật popup điểm của Luyện ép
  busy?: boolean // Luyện ép: đang mở lượt làm lại
  error?: string | null
  queue?: number[] // Luyện ép: các phần còn chờ
  onExit?: () => void
  embedded?: boolean
}

// Màn kết quả theo Figma 608-17885 / 294-38468: tiêu đề có nút quay lại, tóm tắt (+ danh sách câu), nút Làm lại cố định cuối trang.
export function ResultView({ bank, initial, answers, onRetry, onExit, embedded = false, busy, error, queue, past }: Props) {
  const back = useBackTo()
  const [gaveUp, setGaveUp] = useState(false)
  const [review, setReview] = useState<number | null>(null)
  const q = useQuery({
    queryKey: ['attempt', initial.id, 'result'],
    queryFn: () => fetchAttempt(initial.id),
    initialData: initial,
    // initial (từ lúc nộp) chưa có breakdown: gọi lại một lần khi mở màn; giữ initialData nên điểm không chớp.
    staleTime: 0,
    refetchOnWindowFocus: false,
    refetchOnReconnect: false,
    // Còn câu AI đang chấm thì hỏi lại mỗi 3 giây, dừng sau 2 phút.
    refetchInterval: (query) => ((query.state.data?.pendingJobs?.length ?? 0) > 0 && !gaveUp ? POLL_MS : false),
  })
  const r = q.data
  const pending = (r.pendingJobs?.length ?? 0) > 0
  // D-147: máy chủ bỏ score khi còn câu AI chưa chốt (kể cả hết lượt AI, không có job chờ): không dựng điểm hay đáp án từ gì cả.
  const hidden = pending || r.score == null
  useEffect(() => {
    if (!pending) return
    const t = setTimeout(() => setGaveUp(true), POLL_LIMIT_MS)
    return () => clearTimeout(t)
  }, [pending])

  const elements = useGrammarElements()
  const hasAi = bank.questions.some((x) => isAiType(x.type))
  const reflex = bank.questions.filter((x) => isReflexType(x.type, x.variant)) // D-158: tổng "Đã hoàn thành n/n câu"
  // Điểm từng câu Viết/Nói chỉ mở khi cả bộ đã chấm xong (D-147).
  const ai = useAiOutcomes(r.id, hasAi && !hidden)
  const celebrated = useRef<number | null>(null)
  const [shownScore, setShownScore] = useState<number | null>(() => (r.score != null && !allowsMotion() ? r.score : null))
  useEffect(() => {
    if (hidden || r.score == null) return
    if (!allowsMotion()) {
      setShownScore(r.score)
      return
    }
    const target = r.score
    const start = performance.now()
    const duration = 450
    let raf = 0
    const tick = (now: number) => {
      const t = Math.min(1, (now - start) / duration)
      const eased = 1 - Math.pow(1 - t, 3)
      setShownScore(target * eased)
      if (t < 1) raf = requestAnimationFrame(tick)
    }
    raf = requestAnimationFrame(tick)
    return () => cancelAnimationFrame(raf)
  }, [hidden, r.score])
  useEffect(() => {
    if (hidden || r.passed !== true || r.forced || celebrated.current === r.id) return
    celebrated.current = r.id
    if (!hasAi) playSfx('complete')
    if (!allowsMotion()) return
    void import('canvas-confetti').then(({ default: confetti }) => {
      void confetti({ particleCount: 55, spread: 68, origin: { y: 0.58 }, disableForReducedMotion: true })
    }).catch(() => {})
  }, [hasAi, hidden, r.forced, r.id, r.passed])
  if (r.forced) return <ForcedResultView past={past} bank={bank} attemptId={r.id} forced={r.forced} onRetry={onRetry} busy={busy} error={error} queue={queue} />
  const byQuestion = new Map((r.results ?? []).map((x) => [x.questionId, x]))
  const quotaNotice = r.aiQuotaRequired && (
    <p role="alert" className="rounded-md bg-reward-bg px-4 py-2 text-sm font-bold text-reward-fg">
      Bạn đã dùng hết lượt chấm bài kỳ này nên một số câu chưa được chấm.
      {r.products && r.products.length > 0 && ` Gói bổ sung: ${r.products.map((p) => p.name).join(', ')}.`} <BuyMoreLink />
    </p>
  )
  const failed = (r.results ?? []).filter((x) => x.aiFailure).length
  if (pending) {
    const total = (ai.sessions ?? []).filter((s) => s.status !== 'NOT_SUBMITTED').length
    return (
      <>
        <PendingCard title={bank.title} pending={r.pendingJobs?.length ?? 0} total={total} gaveUp={gaveUp} onReload={() => { setGaveUp(false); void q.refetch() }} notice={quotaNotice} />
        <div className="flex justify-center bg-page px-4 pb-4"><UnitNextSlot /></div>
      </>
    )
  }
  if (review != null) return <AiReview bank={bank} questionId={review} outcomes={ai.outcomes} onGo={setReview} onBack={() => setReview(null)} />
  // Có câu Viết/Nói: hai cột theo Figma 608-17885 (tóm tắt trái, "Kết quả từng câu" phải); còn lại một cột giữa (Figma 294-38468).
  const split = hasAi && !hidden
  // Cam theo kết quả (HV-GAME-11): đạt thì ăn mừng, chưa đạt thì động viên, chưa có ngưỡng thì vẫy chào.
  const camMood = hidden ? 'thinking' : r.passed === true ? 'celebrate' : r.passed === false ? 'oops' : 'idle'
  const writingBand = r.bands?.skills.WRITING?.band
  const overallBand = r.bands?.overall
  const summary = (
    <section aria-label="Điểm" className={split ? 'flex items-center gap-4 rounded-lg border-[1.5px] border-line bg-surface p-4 md:sticky md:top-4 md:flex-col md:p-6 md:text-center' : 'flex flex-col items-center gap-2.5 p-6 text-center'}>
      <div className={split ? 'size-[76px] shrink-0 md:size-[135px]' : 'size-[120px]'}>
        <CamMascot mood={camMood} />
      </div>
      <div className="flex min-w-0 flex-col items-start gap-2 md:items-center">
        {/* D-145 hướng b: chấm xong hết câu AI mới hiện điểm, Đạt/Chưa đạt và nhận xét. */}
        {!hidden && (
          <p className="text-5xl font-black text-brand-strong tabular-nums">
            {r.score != null ? formatScore(shownScore ?? r.score) : '—'}
            <span className="text-2xl text-ink-muted">/{r.maxScore ?? '—'}</span>
          </p>
        )}
        {!hidden && writingBand != null && (
          <div className="text-sm font-bold text-ink-secondary">
            <p>Band Viết {writingBand.toFixed(1)}</p>
            {overallBand != null && <p>Band tổng {overallBand.toFixed(1)}</p>}
          </div>
        )}
        {!hidden && r.passed != null && (
          <p className={`text-lg font-black ${r.passed ? 'text-success-fg' : 'text-danger-fg'}`}>
            {r.passed ? 'Đạt yêu cầu' : 'Chưa đạt yêu cầu'}
            {r.passPct != null && <span className="text-sm font-bold text-ink-secondary"> · Ngưỡng đạt {r.passPct}%</span>}
          </p>
        )}
        {!hidden && r.passed === false && <p className="text-base font-semibold text-ink-secondary">Thử lại câu cần xem nhé.</p>}
        {failed > 0 && <p className="text-base font-semibold text-ink-secondary">{failed} câu không chấm được, đã tính 0 điểm.</p>}
        {quotaNotice}
        {/* HV-GAME-01: XP lượt này; lượt Thi cũng chỉ báo sau khi nộp (HV-GAME-14) */}
        <XpEarned attemptId={r.id} ready={!hidden} score={r.score} />
      </div>
    </section>
  )
  return (
    <div className={embedded ? 'rounded-[20px] border border-line bg-page px-4 py-4' : 'flex flex-1 flex-col bg-page px-4 py-4 md:px-4'}>
      <main className={`mx-auto flex w-full flex-col gap-[18px] ${split ? 'max-w-[1216px]' : 'max-w-[900px]'}`}>
        <header className="flex items-center gap-3">
          {onExit ? (
            <button type="button" onClick={onExit} aria-label="Quay lại bài giảng" className="grid size-12 shrink-0 place-items-center rounded-md border-[1.5px] border-line bg-surface text-[28px] font-black leading-5 text-brand-strong">
              ‹
            </button>
          ) : (
            <Link to={back.to} aria-label={back.label} className="grid size-12 shrink-0 place-items-center rounded-md border-[1.5px] border-line bg-surface text-[28px] font-black leading-5 text-brand-strong">
              ‹
            </Link>
          )}
          <div>
            <p className="text-[13px] font-extrabold leading-[18px] text-brand-strong">BÀI TẬP</p>
            <h1 className="text-2xl font-black leading-[30px] text-ink md:text-[30px] md:leading-[38px]">{bank.title}</h1>
          </div>
        </header>

        {split ? (
          <div className="grid items-start gap-[18px] md:grid-cols-[344px_minmax(0,1fr)] md:gap-5">
            {summary}
            {bank.questions.some((x) => isReflexClip(x.type))
              ? <ReflexClipResult attemptId={r.id} outcomes={ai.outcomes} ready={ai.ready} />
              : bank.questions.some((x) => isReflexSet(x.type))
              ? <ReflexSetResult bank={bank} outcomes={ai.outcomes} ready={ai.ready} />
              : <ResultList bank={bank} results={r.results ?? []} outcomes={ai.outcomes} ready={ai.ready} onReview={setReview} />}
          </div>
        ) : summary}

        {!hidden && hasVideoQuiz(bank.questions, bank.groups) && <VideoResult attemptId={r.id} />}

        {!hidden && reflex.length > 0 && (
          <p role="status" className="text-center text-lg font-black text-ink">
            Đã hoàn thành {reflex.filter((x) => ai.outcomes.get(x.id)?.session.status === 'GRADED').length}/{reflex.length} câu
          </p>
        )}

        {!hidden && <ResultBreakdown breakdown={r.breakdown} bank={bank} elementName={elements.name} />}

        {!hidden && <ol className="flex flex-col gap-4">
          {bank.questions.map((question, i) => (isAiType(question.type) ? null : (
            <Row key={question.id} index={i} question={question} result={byQuestion.get(question.id)} mine={answers?.[question.id]} showMine={answers !== undefined} layout={bank.groups?.find((g) => g.id === question.groupId)?.layout} pending={pending} elementName={elements.name} />
          )))}
        </ol>}

        {/* Nhúng trong bài giảng: nút nằm trong khung, không cố định đè trang */}
        <div className={embedded ? 'flex flex-wrap justify-center gap-3 pt-2' : 'sticky bottom-[var(--tab-h,0px)] z-20 flex flex-wrap justify-center gap-3 bg-page px-4 pb-4 pt-2'}>
          <button type="button" onClick={() => onRetry()} className={`${pillPrimary} w-full md:w-[332px]`}>
            Làm lại
          </button>
          <UnitNextSlot />
        </div>
      </main>
      {!hidden && !embedded && <ResultCamBubble mood={r.passed ? 'happy' : 'oops'} message={r.passed ? 'Sẵn sàng cho bài tiếp theo chưa?' : 'Xem lại câu sai rồi thử lại nhé!'} />}
    </div>
  )
}

export function Row({ index, question, result, mine, showMine, pending, elementName, layout, credit, mineLabel }: { mineLabel?: string; credit?: number | null; layout?: GroupLayout | null; index: number; question: Question; result?: QuestionResult; mine?: Answers[number]; showMine: boolean; pending: boolean; elementName: (c: string) => string }) {
  const skipped = !isAnswerable(question.type)
  const grading = !skipped && result?.isCorrect == null && pending
  const badge = skipped ? null : grading ? ['Đang chấm…', 'bg-muted text-ink-secondary'] : result?.isCorrect ? ['Đúng', 'bg-success-bg text-success-fg'] : result?.isCorrect === false ? ['Chưa đúng', 'bg-danger-bg text-danger-fg'] : ['Chưa chấm', 'bg-muted text-ink-secondary']
  const yours = describeAnswer(question, mine, elementName, layout)
  const correct = describeAnswer(question, result?.correctAnswer, elementName, layout)
  // Hai dạng có bố cục kết quả riêng (Figma 415); các dạng còn lại hiện dòng Bài làm / Đáp án đúng.
  const custom = result?.correctAnswer && (question.type === 'PICK_IN_TEXT' ? IdentifyDetail : question.type === 'ORDER' && question.payload?.join !== 'NONE' ? OrderDetail : null)
  return (
    <li className="flex flex-col gap-3 rounded-lg border-[1.5px] border-line bg-surface p-4 md:p-6">
      <div className="flex items-center justify-between gap-2">
        <p className="text-[13px] font-extrabold leading-[18px] text-brand-strong">Câu {index + 1} · {question.instruction ?? labelOf(question.type, question.variant)}</p>
        <span className="flex items-center gap-2">
          {credit != null && <span className="text-xs font-extrabold text-ink-secondary">{formatScore(credit)} điểm</span>}
          {badge && <span className={`${chip} ${badge[1]}`}>{badge[0]}</span>}
        </span>
      </div>
      <QuestionStem question={question} className="text-lg font-black leading-6 text-ink" />
      {skipped ? (
        <>
          <p className="text-sm font-semibold text-ink-secondary">Câu này làm ở màn Viết/Nói; điểm bài đã nộp trong lượt này được cộng vào điểm tổng.</p>
        </>
      ) : (
        <>
          {custom ? (
            (() => {
              const Detail = custom
              return <Detail question={question} mine={showMine ? mine : undefined} correct={result!.correctAnswer!} mineLabel={mineLabel} />
            })()
          ) : (
            <dl className="flex flex-col gap-1.5 text-sm font-semibold">
              {showMine && <Line label="Bài làm" text={yours ?? 'Chưa làm'} />}
              {correct && <Line label="Đáp án đúng" text={correct} />}
            </dl>
          )}
          <dl className="flex flex-col gap-1.5 text-sm font-semibold">
            {result?.explanation && <Line label="Giải thích" text={result.explanation} />}
            {result?.feedback && <Line label="Nhận xét" text={result.feedback} />}
          </dl>
          <ChoiceNotes notes={result?.choiceNotes} />
        </>
      )}
    </li>
  )
}

export const Line = ({ label, text }: { label: string; text: string }) => (
  <div className="flex gap-2">
    <dt className="shrink-0 font-extrabold text-ink-secondary">{label}:</dt>
    <dd className="text-ink">{text}</dd>
  </div>
)
