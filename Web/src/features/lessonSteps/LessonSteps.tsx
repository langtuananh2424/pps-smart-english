import { useEffect, useRef, useState, type ReactNode } from 'react'
import { CamHint } from '../practice/CamHint'
import { btnNeutral, btnPrimary } from '../lectures/ui'
import { QuestionCard } from './QuestionCard'
import { Results } from './Results'
import { StepBody } from './StepBody'
import { loadStates, saveLocal } from './storage'
import { isDone, solutionText, stepLabel, type Answer, type LessonStepsData, type Question, type QuestionState, type Step, type StepState, type StepsGateway } from './types'

interface Props {
  data: LessonStepsData
  gateway: StepsGateway
  // Chủ bản lưu trên máy (userId hoặc 'guest'); không có thì không lưu (xem trước).
  owner?: string
  // Nút sang mục kế tiếp, hiện ở màn kết quả.
  next?: ReactNode
  onCompleted?: () => void
  embedded?: boolean
}

interface Feedback { stepId: number; question: Question; state: QuestionState; offline?: boolean }

export function LessonSteps({ data, gateway, owner, next, onCompleted, embedded = true }: Props) {
  const [states, setStates] = useState<Record<number, StepState>>(() =>
    owner ? loadStates(owner, data) : Object.fromEntries(data.steps.map((s) => [s.id, s.state])))
  const total = data.steps.length
  const firstOpen = data.steps.findIndex((s) => !states[s.id]?.passed)
  const started = data.steps.some((s) => states[s.id]?.passed || Object.keys(states[s.id]?.questions ?? {}).length > 0)
  // -1: giới thiệu; total: kết quả.
  const [at, setAt] = useState(() => (total > 0 && firstOpen < 0 ? total : -1))
  const [feedback, setFeedback] = useState<Feedback | null>(null)
  const [openKey, setOpenKey] = useState(0)
  const [finish, setFinish] = useState<'idle' | 'saving' | 'done' | 'error'>(data.completed ? 'done' : 'idle')
  const heading = useRef<HTMLHeadingElement>(null)

  useEffect(() => {
    if (owner) saveLocal(owner, data.lessonId, data.steps, states)
  }, [states, owner, data])
  useEffect(() => {
    if (at >= 0) heading.current?.focus()
  }, [at])

  const complete = async () => {
    setFinish('saving')
    try {
      // Gửi lại các bước đã qua khi mất mạng; máy chủ tự kiểm đủ bước.
      for (const s of data.steps) if (!s.state.passed) await gateway.pass(s.id)
      await gateway.complete()
      setFinish('done')
      onCompleted?.()
    } catch {
      setFinish('error')
    }
  }
  useEffect(() => {
    if (at === total && total > 0 && finish === 'idle') void complete()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [at, finish])

  if (total === 0) return <p className="font-bold text-ink-secondary">Bài chưa có nội dung.</p>

  const put = (stepId: number, questionId: string, q: QuestionState) =>
    setStates((all) => ({ ...all, [stepId]: { passed: all[stepId]?.passed ?? false, questions: { ...all[stepId]?.questions, [questionId]: q } } }))

  const show = (f: Feedback) => {
    setFeedback(f)
    setOpenKey((k) => k + 1)
  }

  const check = async (step: Step, question: Question, answer: Answer) => {
    const tries = (states[step.id]?.questions[question.id]?.tries ?? 0) + 1
    try {
      const result = await gateway.check(step.id, question.id, answer, tries)
      put(step.id, question.id, result)
      if (result.correct === false || result.explanation) show({ stepId: step.id, question, state: result })
      else setFeedback(null)
    } catch (e) {
      show({ stepId: step.id, question, state: { tries: 0 }, offline: true })
      throw e
    }
  }

  const leave = (step: Step) => {
    setStates((all) => {
      const questions = { ...all[step.id]?.questions }
      for (const q of step.content.questions ?? []) questions[q.id] ??= { tries: 0, skipped: true }
      return { ...all, [step.id]: { passed: true, questions } }
    })
    setFeedback(null)
    // Lỗi mạng thì gửi lại lúc hoàn thành.
    void gateway.pass(step.id).catch(() => {})
    setAt((i) => i + 1)
  }

  if (at < 0) {
    return (
      <section aria-labelledby="steps-intro" className="flex flex-col items-start gap-3 rounded-2xl border border-line bg-surface p-4">
        <h2 id="steps-intro" className="text-xl font-black text-ink">Mục tiêu bài học</h2>
        <p className="whitespace-pre-line break-words font-semibold text-ink">{data.objective}</p>
        <p className="text-sm font-bold text-ink-secondary">
          {total} bước{data.estimatedMinutes ? ` · ${data.estimatedMinutes} phút` : ''}
        </p>
        <button type="button" className={btnPrimary} onClick={() => setAt(firstOpen < 0 ? total : firstOpen)}>
          {started ? 'Học tiếp' : 'Bắt đầu'}
        </button>
      </section>
    )
  }

  if (at >= total) {
    return (
      <Results steps={data.steps} states={states}>
        {finish === 'saving' && <p role="status" className="font-bold text-ink-secondary">Đang lưu…</p>}
        {finish === 'error' && (
          <div role="alert" className="flex flex-wrap items-center gap-3 font-bold text-danger-fg">
            Chưa lưu được hoàn thành.
            <button type="button" className={btnNeutral} onClick={() => void complete()}>Thử lại</button>
          </div>
        )}
        <div className="flex flex-wrap gap-2">
          <button type="button" className={btnNeutral} onClick={() => setAt(0)}>Xem lại bài</button>
          {next}
        </div>
      </Results>
    )
  }

  const step = data.steps[at]
  const state = states[step.id] ?? { passed: false, questions: {} }
  const questions = step.content.questions ?? []
  const inTable = new Set((step.content.table ?? []).flat().map((c) => c.questionId).filter(Boolean))
  const card = (q: Question, retry = false) => (
    <QuestionCard
      key={`${step.id}-${q.id}${retry ? '-retry' : ''}`}
      content={step.content}
      question={q}
      state={state.questions[q.id]}
      retry={retry}
      onCheck={(answer) => check(step, q, answer)}
      onSkip={() => put(step.id, q.id, { ...state.questions[q.id], tries: state.questions[q.id]?.tries ?? 0, skipped: true })}
      onShowCam={() => show({ stepId: step.id, question: q, state: state.questions[q.id] })}
    />
  )
  const retries = step.type === 'SCENARIO' ? [] : questions.filter((q) => state.questions[q.id]?.correct === false && state.questions[q.id]?.tries === 2)
  const essay = step.type === 'REAL_USE' ? questions.map((q) => state.questions[q.id]?.answer).filter((a) => typeof a === 'string').join(' ') : ''
  const open = questions.some((q) => !isDone(state.questions[q.id]))
  const fb = feedback?.stepId === step.id ? feedback : null
  const solution = fb?.state.solution != null ? solutionText(step.content, fb.question, fb.state.solution) : ''

  return (
    <section aria-labelledby="step-title" className="flex min-w-0 flex-col gap-3">
      <div className="flex items-center gap-3">
        <div role="progressbar" aria-label="Tiến độ bài học" aria-valuemin={0} aria-valuemax={total} aria-valuenow={at + 1} className="h-2.5 min-w-0 flex-1 overflow-hidden rounded-full bg-muted">
          <div className="h-full rounded-full bg-brand" style={{ width: `${((at + 1) / total) * 100}%` }} />
        </div>
        <span className="shrink-0 text-sm font-extrabold text-ink-secondary">{at + 1}/{total}</span>
      </div>
      <h2 id="step-title" ref={heading} tabIndex={-1} className="break-words text-xl font-black text-ink">
        {step.content.title || stepLabel[step.type]}
      </h2>
      <StepBody key={step.id} type={step.type} content={step.content} blank={(id) => {
        const q = questions.find((x) => x.id === id)
        return q ? card(q) : null
      }} />
      {questions.filter((q) => !inTable.has(q.id)).map((q) => card(q))}
      {essay && <p aria-label="Đoạn văn của bạn" className="whitespace-pre-line break-words rounded-2xl bg-brand-soft p-3 font-semibold text-ink">{essay}</p>}
      {retries.map((q) => card(q, true))}
      {/* D-150, D-163: gợi ý, báo sai, giải thích chỉ nằm trong bong bóng Cam. */}
      <CamHint
        embedded={embedded}
        openKey={openKey}
        hints={fb?.state.hint ? [{ id: 1, content: fb.state.hint }] : []}
        notice={fb?.offline ? 'Mất mạng, câu trả lời vẫn còn. Thử lại nhé.' : fb?.state.correct === false ? 'Chưa đúng rồi.' : null}
        reveal={(solution || fb?.state.explanation) && (
          <div className="text-sm font-semibold text-ink">
            {solution && <p><b>Đáp án:</b> {solution}</p>}
            {fb?.state.explanation && <p><b>Giải thích:</b> {fb.state.explanation}</p>}
          </div>
        )}
        mood={fb?.state.correct === false ? 'oops' : 'idle'}
        showMascot
        inline
      />
      <div className="flex justify-between gap-2">
        <button type="button" className={btnNeutral} onClick={() => { setFeedback(null); setAt(at - 1) }}>← Trước</button>
        <button type="button" className={btnPrimary} onClick={() => leave(step)}>{open ? 'Bỏ qua bước' : 'Tiếp tục'}</button>
      </div>
    </section>
  )
}
