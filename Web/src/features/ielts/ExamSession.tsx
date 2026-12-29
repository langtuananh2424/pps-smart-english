import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { ApiError } from '../../lib/api'
import { fetchProgress, fromItems, pauseAttempt, resumeAttempt, submitOrFetch } from '../practice/api'
import { pillPrimary } from '../practice/questions/ui'
import { isAnswered } from '../practice/questions/registry'
import { ErrorCard } from '../practice/StatusCard'
import type { Answer, Answers, Bank, Progress } from '../practice/types'
import { useCountdown } from '../practice/useCountdown'
import { useCheck, isLocked } from '../practice/useCheck'
import { useDraft } from '../practice/useDraft'
import { AiNav } from './AiNav'
import { AiStage } from './AiStage'
import { EndConfirm } from './EndConfirm'
import { ExamHeader } from './ExamHeader'
import { IeltsCam } from './IeltsCam'
import { LeaveGuard } from '../practice/LeaveGuard'
import { aiStageOf, buildParts, flatParts, navState, partLabel, skillTitle, type NavState } from './parts'
import { PartNav } from './PartNav'
import { GroupPassage } from '../practice/GroupPassage'
import { SplitHandle, splitCols } from '../practice/SplitHandle'
import { labelOf } from '../exercises/format'
import { ListenAudio } from './ListenAudio'
import { QuestionsPane } from './QuestionsPane'
import { ReviewScreen } from './ReviewScreen'
import type { IeltsMode } from './types'
import { useAiStage, type AiStageState } from './useAiStage'
import { useFlags } from './useFlags'
import { useMarks } from './useMarks'
import { isSent, writingKey } from '../practice/ai/answer'
import { clearStoredText } from '../writing/useStoredText'

interface Props { bank: Bank; attemptId: number; onDone: (attemptId: number) => void; forcedPart?: { n: number; total: number; title: string } | null }

const SYNC_MS = 60_000
const FONTS = ['text-base', 'text-lg', 'text-xl']

// Nạp tiến độ (nháp, đồng hồ theo giờ máy chủ, chế độ) rồi mới dựng phiên thi.
export function ExamSession(props: Props) {
  const q = useQuery({ queryKey: ['attempt', props.attemptId, 'progress'], queryFn: () => fetchProgress(props.attemptId), refetchInterval: SYNC_MS, retry: false })
  if (q.isError && !q.data) return <ErrorCard error={q.error} onRetry={() => q.refetch()} />
  if (!q.data) return <p role="status" className="p-8 text-center font-bold text-ink-secondary">Đang tải…</p>
  // Khung Viết/Nói cần phiên chấm của lượt; khung đọc/nghe không gọi API này.
  const Host = aiStageOf(props.bank) ? AiHost : Session
  return <Host {...props} progress={q.data} syncedAt={q.dataUpdatedAt} />
}

function AiHost(p: Props & { progress: Progress; syncedAt: number }) {
  return <Session {...p} ai={useAiStage(p.attemptId)} />
}

function Session({ bank, attemptId, onDone, forcedPart, progress, syncedAt, ai }: Props & { progress: Progress; syncedAt: number; ai?: AiStageState }) {
  const stage = ai ? aiStageOf(bank) : null
  const qc = useQueryClient()
  const mode: IeltsMode = progress.mode ?? 'PRACTICE'
  const paused = progress.paused
  const canPause = mode === 'PRACTICE' && bank.timeLimitSec != null // D-67, D-151
  const { parts, ordered } = useMemo(() => (stage ? flatParts(bank) : buildParts(bank)), [bank, stage])
  const [answers, setAnswers] = useState<Answers>(() => fromItems(progress.answers))
  const [currentId, setCurrentId] = useState(ordered[0]?.id ?? 0)
  const [view, setView] = useState<'exam' | 'review'>('exam')
  const [confirm, setConfirm] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [font, setFont] = useState(0)
  const [tab, setTab] = useState<'passage' | 'questions'>('questions') // mobile dọc: Bài đọc | Câu hỏi (Figma 283:931)
  const { flags, toggle, clear } = useFlags(attemptId)
  const { marks, setGroup, clearMarks } = useMarks(attemptId)
  const submitting = useRef(false)
  const answersRef = useRef(answers)
  answersRef.current = answers

  const submit = useCallback(async () => {
    if (submitting.current) return
    submitting.current = true
    setBusy(true)
    setError(null)
    try {
      draft.discard()
      await submitOrFetch(attemptId, answersRef.current)
      if (stage) bank.questions.forEach((x) => clearStoredText(writingKey(attemptId, x.id)))
      clear()
      clearMarks()
      onDone(attemptId)
    } catch (e) {
      submitting.current = false
      setBusy(false)
      setError(e instanceof ApiError && (e.status === 429 || e.status === 503) ? 'Hệ thống đang bận, vui lòng nộp lại sau ít giây.' : e instanceof ApiError ? e.message : 'Không nộp được, kiểm tra kết nối rồi nộp lại.')
    }
  }, [attemptId, onDone, clear, clearMarks, stage, bank.questions])
  const draft = useDraft(attemptId, answers, !paused, () => void submit())
  // Hết giờ theo đồng hồ máy chủ: tự nộp thẳng, không qua màn xem lại.
  const secondsLeft = useCountdown(progress.remainingSec, paused, syncedAt, () => void submit())

  // D-150: thử lại chỉ có ở lượt Luyện tập (máy chủ chỉ trả progress.retry khi áp dụng)
  const retry = useCheck(attemptId, progress.retry, () => void submit())
  const [motionQuestionIds, setMotionQuestionIds] = useState<number[]>([])
  const clearCheckMotion = () => {
    setMotionQuestionIds([])
    retry.clearLastCheck()
  }
  const runCheck = async (id: number) => {
    setError(null)
    retry.clearLastCheck()
    setMotionQuestionIds([id])
    const msg = await retry.check(id, answersRef.current[id] ?? {})
    if (msg) setError(msg)
  }
  const runCheckMany = async (ids: number[]) => {
    setError(null)
    retry.clearLastCheck()
    setMotionQuestionIds(ids)
    const msg = await retry.checkMany(ids.map((id) => ({ questionId: id, answer: answersRef.current[id] ?? {} })))
    if (msg) setError(msg)
  }

  const toggleRun = async (fn: typeof pauseAttempt) => {
    clearCheckMotion()
    try {
      qc.setQueryData(['attempt', attemptId, 'progress'], await fn(attemptId))
    } catch (e) {
      setError(e instanceof ApiError ? e.message : 'Không thực hiện được, thử lại.')
    }
  }

  const states = useMemo(() => Object.fromEntries(ordered.map((x) => [x.id, navState(ai ? isSent(ai.refs[x.id]) : isAnswered(x.type, answers[x.id]), flags.has(x.id))])) as Record<number, NavState>, [ordered, answers, flags, ai])
  const partIdx = Math.max(0, parts.findIndex((p) => p.questions.some((x) => x.id === currentId)))
  const part = parts[partIdx]
  const partNo = forcedPart?.n ?? partIdx + 1 // nộp từng phần: lượt chỉ chứa một phần, giữ số thật của nó
  if (!part) return <ErrorCard error={new Error('Bộ bài chưa có câu hỏi.')} />

  const focusQuestion = (id: number) => {
    if (id !== currentId) clearCheckMotion()
    setCurrentId(id)
  }
  const go = (id: number) => {
    clearCheckMotion()
    setCurrentId(id)
    setTab('questions')
    setView('exam')
    requestAnimationFrame(() => document.getElementById(`ielts-q-${id}`)?.scrollIntoView?.({ block: 'center' }))
  }
  const showReview = () => {
    clearCheckMotion()
    setView('review')
  }
  const onChange = (id: number, v: Answer | undefined) => setAnswers((a) => ({ ...a, [id]: v }))

  const unsent = ai ? ordered.filter((x) => !isSent(ai.refs[x.id])).length : 0
  const unsentNote = unsent > 0 ? `${unsent} câu chưa gửi chấm sẽ tính 0 điểm.` : null
  const guard = <LeaveGuard active={() => !submitting.current} clock={secondsLeft != null && !paused} />
  if (view === 'review') {
    return (
      <>
        {guard}
        <ReviewScreen skill={bank.skill} parts={parts} states={states} onBack={() => setView('exam')} onGo={go} onConfirm={() => setConfirm(true)} />
        {confirm && <EndConfirm byPart={!!forcedPart} busy={busy} error={error} onBack={() => setConfirm(false)} note={unsentNote} onConfirm={() => void submit()} />}
      </>
    )
  }
  const lock = paused || busy || !!ai?.uploading
  // Listening: không có cột bài đọc, audio là thanh ngang đầu trang, câu hỏi một cột giữa (Figma 283:3438)
  const hasLeft = !stage && bank.skill !== 'LISTENING' && !!part.group && (!!part.group.passageHtml || !!part.group.title)
  const audio = !stage && part.group?.hasAudio ? <ListenAudio bank={bank} group={part.group} attemptId={attemptId} disabled={paused || busy} exam={mode === 'EXAM'} partNo={partNo} /> : null
  const lastCheck = !lock && retry.lastCheck && motionQuestionIds.includes(retry.lastCheck.questionId) ? retry.lastCheck : undefined
  const lastChecks = !lock ? Object.fromEntries(Object.entries(retry.lastChecks).filter(([id]) => motionQuestionIds.includes(Number(id)))) : undefined
  return (
    <div className="flex flex-1 flex-col bg-page land:h-[calc(100dvh-0.5rem)] land:flex-none land:overflow-hidden">
      {guard}
      <ExamHeader title={bank.title} mode={mode} secondsLeft={secondsLeft} canPause={canPause} paused={paused} onPause={() => void toggleRun(pauseAttempt)} onFont={() => setFont((f) => (f + 1) % FONTS.length)} />
      <main className={`relative mx-auto w-full max-w-[1440px] px-4 py-4 md:px-7 land:min-h-0 land:flex-1 land:overflow-y-auto land:py-2 ${FONTS[font]}`}>
        {forcedPart && <p className="mb-2 text-[13px] font-extrabold text-brand-strong">Phần {forcedPart.n}/{forcedPart.total} · {forcedPart.title}</p>}
        {error && !confirm && <p role="alert" className="mb-3 rounded-md bg-danger-bg px-4 py-2 text-sm font-bold text-danger">{error}</p>}
        {stage && ai ? (
          <AiStage kind={stage} bank={bank} attemptId={attemptId} currentId={currentId} ai={ai} disabled={paused || busy} onFocus={setCurrentId} onSkip={(id) => { const n = ordered[ordered.findIndex((x) => x.id === id) + 1]; if (n) go(n.id); else setView('review') }} />
        ) : (
        <>
        <div className="mb-3 land:hidden">
          <p className="text-xs font-extrabold uppercase tracking-wide text-brand-strong">IELTS {(bank.skill && skillTitle[bank.skill]) ?? bank.skill}</p>
          <h2 className="text-xl font-black text-ink md:text-2xl">{part.group ? partLabel(bank.skill, partIdx + 1) : labelOf(part.questions[0].type)}</h2>
        </div>
        {audio && <div className="mb-4">{audio}</div>}
        {hasLeft && (
          <div
            role="tablist"
            aria-label="Bài đọc và câu hỏi"
            onKeyDown={(e) => {
              if (e.key !== 'ArrowLeft' && e.key !== 'ArrowRight') return
              const next = tab === 'passage' ? 'questions' : 'passage'
              setTab(next)
              document.getElementById(`ielts-tab-${next}`)?.focus()
            }}
            className="mb-3 flex gap-2 md:hidden land:hidden"
          >
            {(['passage', 'questions'] as const).map((t) => (
              <button key={t} type="button" role="tab" id={`ielts-tab-${t}`} aria-selected={tab === t} aria-controls={`ielts-panel-${t}`} tabIndex={tab === t ? 0 : -1} onClick={() => setTab(t)} className={`min-h-11 rounded-full border-[1.5px] px-5 text-sm font-extrabold ${tab === t ? 'border-brand bg-surface text-brand-strong' : 'border-line bg-surface text-ink-secondary'}`}>
                {t === 'passage' ? 'Bài đọc' : 'Câu hỏi'}
              </button>
            ))}
          </div>
        )}
        <div className={hasLeft ? `grid grid-cols-1 items-start gap-4 md:gap-x-0 ${splitCols} land:h-full land:grid-cols-2 land:items-stretch land:gap-4` : bank.skill === 'LISTENING' ? 'mx-auto max-w-[800px]' : 'mx-auto max-w-[900px]'}>
          {hasLeft && part.group && (
            <div id="ielts-panel-passage" role="tabpanel" aria-labelledby="ielts-tab-passage" className={`${tab === 'passage' ? '' : 'hidden'} md:sticky md:top-[88px] md:block md:max-h-[calc(100dvh-184px)] md:overflow-y-auto land:static land:block land:max-h-none land:min-h-0 land:overflow-y-auto`}>
              <GroupPassage key={part.key} group={part.group} variant="ielts" label={`Reading Passage ${partNo}`} marks={marks[part.group.id]} onMarks={(m) => setGroup(part.group!.id, m)} />
            </div>
          )}
          {hasLeft && part.group && <SplitHandle className="sticky top-[88px] h-[calc(100dvh-184px)] land:!hidden" />}
          <div id="ielts-panel-questions" role={hasLeft ? 'tabpanel' : undefined} aria-labelledby={hasLeft ? 'ielts-tab-questions' : undefined} className={`${tab === 'questions' || !hasLeft ? '' : 'hidden'} md:block land:block land:min-h-0 land:overflow-y-auto land:pb-14`}>
            <QuestionsPane part={part} answers={answers} flagged={flags} currentId={currentId} disabled={paused || busy} onChange={onChange} onFocus={focusQuestion}
              retry={mode === 'PRACTICE' && retry.enabled ? { checks: retry.checks, pending: retry.pending, onCheck: (id) => void runCheck(id), onCheckMany: (ids) => void runCheckMany(ids), lastCheck, lastChecks, totalQuestions: ordered.length } : undefined} />
          </div>
        </div>
        </>
        )}
        {paused && (
          <div className="absolute inset-0 z-10 grid place-items-center bg-page/95 px-4 backdrop-blur-sm">
            <div className="flex flex-col items-center gap-3 text-center">
              <p className="text-xl font-black text-ink">Đang tạm dừng</p>
              <button type="button" onClick={() => void toggleRun(resumeAttempt)} className={pillPrimary}>Tiếp tục</button>
            </div>
          </div>
        )}
      </main>
      {mode === 'PRACTICE' && <IeltsCam bankId={bank.id} attemptId={attemptId} questionId={currentId} hidden={paused} notice={retry.wrong?.questionId === currentId && !isLocked(retry.checks[currentId]) ? 'Cần sửa, thử lại nhé' : null} openKey={retry.wrong?.questionId === currentId ? retry.wrong.n : undefined} />}
      {stage ? (
        <AiNav tabs={stage === 'WRITING' ? ordered.map((x, i) => ({ id: x.id, label: `Task ${i + 1}` })) : undefined} currentId={currentId} onGo={go} onSubmit={() => setView('review')} submitLabel={stage === 'WRITING' ? 'Nộp bài' : 'Kết thúc'} disabled={lock} />
      ) : (
        <PartNav skill={bank.skill} parts={parts} partNo={forcedPart?.n} currentId={currentId} states={states} flaggedNow={flags.has(currentId)} onGo={go} onFlag={() => toggle(currentId)} onSubmit={showReview} disabled={lock} submitLabel={forcedPart ? 'Nộp phần này' : undefined} />
      )}
    </div>
  )
}
