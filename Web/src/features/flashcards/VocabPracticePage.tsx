import { useQueryClient } from '@tanstack/react-query'
import { useEffect, useRef, useState, type FormEvent } from 'react'
import { Link, Navigate, useLocation, useNavigate, useParams } from 'react-router'
import { ApiError } from '../../lib/api'
import { STATS_KEY } from '../gamification/api'
import { Skeleton } from '../home/BlockState'
import { btnNeutral, btnPrimary } from '../lectures/ui'
import { useUnitNext } from '../lectures/unitNext'
import { playSfx, setSfxAvailable, SfxContext } from '../practice/sfx'
import { sendAnswer, useSetXp, useVocabSession, type VocabAnswer, type VocabQuestion, type VocabResult, type VocabSession, type VocabSummary, type VocabWord } from './practiceApi'
import { isChoice, isComplete, taskTitle, VocabTask } from './VocabTask'

const primary = `${btnPrimary} rounded-xl text-base disabled:cursor-not-allowed disabled:opacity-50`

interface PracticeProps {
  session: VocabSession
  reload: () => void // ký lại link media, máy chủ trả đúng phiên đang dở
  again: () => void
}

function Practice({ session, reload, again }: PracticeProps) {
  const navigate = useNavigate()
  const [questions, setQuestions] = useState(session.questions)
  const [at, setAt] = useState(() => session.questions.findIndex((q) => !q.result))
  const [value, setValue] = useState<VocabAnswer>()
  const [sending, setSending] = useState(false)
  const [failed, setFailed] = useState<{ answer: VocabAnswer } | { skipped: true }>()
  const [stopped, setStopped] = useState<ApiError>()
  const [mediaBroken, setMediaBroken] = useState(false)
  const [summary, setSummary] = useState(session.summary)
  const [finished, setFinished] = useState(!!session.summary)
  const heading = useRef<HTMLHeadingElement>(null)
  const nextButton = useRef<HTMLButtonElement>(null)
  const moved = useRef(false)
  const q = questions[at] as VocabQuestion | undefined
  const answered = questions.filter((x) => x.result).length

  useEffect(() => {
    setSfxAvailable(true)
    return () => setSfxAvailable(false)
  }, [])
  // Bàn phím và trình đọc màn hình đi theo: có kết quả thì tới nút Tiếp, sang câu thì tới tên dạng câu.
  useEffect(() => {
    if (q?.result) nextButton.current?.focus()
    else if (moved.current) heading.current?.focus()
  }, [q?.id, q?.result])

  const send = async (body: { answer: VocabAnswer } | { skipped: true }) => {
    if (!q || sending) return
    setSending(true)
    setFailed(undefined)
    try {
      const r = await sendAnswer(session.id, q.id, body)
      setQuestions((list) => [...list.map((x) => (x.id === q.id ? { ...x, result: r.result } : x)), ...r.retries.filter((n) => !list.some((x) => x.id === n.id))])
      if (r.result.correct != null) playSfx(r.result.correct ? 'correct' : 'wrong')
      setSummary(r.summary)
    } catch (e) {
      // hết hạn, tạm đóng, mất quyền: gửi lại cũng không được
      if (e instanceof ApiError && [403, 404, 409].includes(e.status)) setStopped(e)
      else setFailed(body)
    } finally {
      setSending(false)
    }
  }
  const change = (v: VocabAnswer | undefined) => {
    setValue(v)
    if (q && v && isChoice(q.kind)) void send({ answer: v })
  }
  const submit = (e: FormEvent) => {
    e.preventDefault()
    if (q && !q.result && value && isComplete(q, value)) void send({ answer: value })
  }
  const next = () => {
    if (summary) {
      playSfx('complete')
      setFinished(true)
      return
    }
    moved.current = true
    setValue(undefined)
    setMediaBroken(false)
    setAt(questions.findIndex((x) => !x.result))
  }

  if (stopped) return <Problem error={stopped} onRestart={stopped.code === 'vocab_session_expired' ? again : undefined} setId={session.setId} />
  if (finished && summary) return <Result session={session} summary={summary} again={again} />
  if (!q) return null

  return (
    <SfxContext.Provider value={true}>
      <div className="mx-auto flex w-full min-w-0 max-w-xl flex-col gap-4">
        <div className="flex items-center gap-3">
          <div role="progressbar" aria-label="Tiến độ" aria-valuemin={0} aria-valuemax={questions.length} aria-valuenow={answered} className="h-2 flex-1 overflow-hidden rounded-full bg-subtle">
            <div className="h-full rounded-full bg-brand motion-safe:transition-[width]" style={{ width: `${(answered / questions.length) * 100}%` }} />
          </div>
          <span className="text-xs font-black text-brand-strong">
            {answered}/{questions.length}
          </span>
          <button type="button" onClick={() => navigate(`/bai-giang/khoa/${session.courseId}`)} className={`${btnNeutral} shrink-0`}>
            Thoát
          </button>
        </div>
        <form
          onSubmit={submit}
          data-check-result={q.result?.correct == null ? undefined : q.result.correct ? 'correct' : 'incorrect'}
          data-check-locked={q.result ? 'true' : undefined}
          className="group/question flex min-w-0 flex-col gap-4 rounded-lg border-2 border-line bg-surface p-4 shadow-edge-card md:p-5"
        >
          <h1 ref={heading} tabIndex={-1} className="flex flex-wrap items-center gap-2 text-lg font-black text-ink outline-none">
            {taskTitle[q.kind]}
            {q.retry && <span className="rounded-full bg-subtle px-2.5 py-0.5 text-xs font-extrabold text-brand-strong">Làm lại</span>}
          </h1>
          <VocabTask key={q.id} question={q} value={value} onChange={change} onMediaError={() => setMediaBroken(true)} disabled={!!q.result || sending} />
          {mediaBroken && !q.result && (
            <div role="alert" className="flex flex-wrap items-center gap-3 text-sm font-bold text-danger-fg">
              Không tải được {q.kind === 'IMAGE_CHOICE' ? 'ảnh' : 'âm thanh'}.
              <button type="button" onClick={reload} className={btnNeutral}>
                Tải lại
              </button>
              <button type="button" onClick={() => void send({ skipped: true })} disabled={sending} className={btnNeutral}>
                Bỏ qua
              </button>
            </div>
          )}
          {failed && (
            <div role="alert" className="flex flex-wrap items-center gap-3 text-sm font-bold text-danger-fg">
              Chưa gửi được.
              <button type="button" onClick={() => void send(failed)} className={btnNeutral}>
                Thử lại
              </button>
            </div>
          )}
          {q.result ? (
            <>
              <Feedback question={q} result={q.result} />
              <button ref={nextButton} type="button" onClick={next} className={primary}>
                {summary ? 'Xem kết quả' : 'Tiếp'}
              </button>
            </>
          ) : (
            !isChoice(q.kind) && (
              <button type="submit" disabled={sending || !isComplete(q, value)} className={primary}>
                Kiểm tra
              </button>
            )
          )}
        </form>
      </div>
    </SfxContext.Provider>
  )
}

function Words({ words }: { words: VocabWord[] }) {
  return (
    <ul className="flex flex-col gap-2 text-left">
      {words.map((w) => (
        <li key={w.word} className="min-w-0 break-words text-sm font-semibold text-ink">
          <span className="font-black">{w.word}</span>: {w.meaning}
          {w.example && <span className="block text-ink-secondary">{w.example}</span>}
        </li>
      ))}
    </ul>
  )
}

function Feedback({ question, result }: { question: VocabQuestion; result: VocabResult }) {
  // Nối cặp chỉ nhắc lại những cặp sai
  const words = question.kind === 'MATCH' && !result.correct
    ? result.words.filter((_, i) => result.answer?.matches?.[String(i + 1)] !== result.matches?.[String(i + 1)])
    : result.words
  const tone = result.correct == null ? 'bg-muted' : result.correct ? 'bg-success-bg' : 'bg-danger-bg'
  return (
    <div role="status" className={`flex flex-col gap-2 rounded-md p-3 ${tone}`}>
      <p className={`font-black ${result.correct == null ? 'text-ink' : result.correct ? 'text-success-fg' : 'text-danger-fg'}`}>
        {result.correct == null ? 'Đã bỏ qua' : result.correct ? 'Đúng rồi!' : 'Chưa đúng'}
      </p>
      {!(question.kind === 'MATCH' && result.correct) && <Words words={words} />}
    </div>
  )
}

function Result({ session, summary, again }: { session: VocabSession; summary: VocabSummary; again: () => void }) {
  const qc = useQueryClient()
  const next = useUnitNext(session.setId, 'FLASHCARD')
  const earned = useSetXp(session.setId, summary.first).data?.xp
  const xp = summary.first ? earned : undefined // phiên sau vẫn đọc được số cũ trong cache nhưng không được cộng nữa
  const title = useRef<HTMLHeadingElement>(null)
  useEffect(() => title.current?.focus(), [])
  useEffect(() => {
    void qc.invalidateQueries({ queryKey: STATS_KEY }) // XP và chuỗi ngày trên thanh đầu
  }, [qc, xp])
  return (
    <section aria-label="Kết quả" className="mx-auto flex w-full min-w-0 max-w-md flex-col gap-4 rounded-lg border-2 border-brand bg-page p-5 text-center">
      <h1 ref={title} tabIndex={-1} className="text-2xl font-black text-ink outline-none">
        {summary.totalWords > 0 ? `Đúng ${summary.correctWords}/${summary.totalWords} từ` : 'Đã xong'}
      </h1>
      {!!xp && <p role="status" className="text-xl font-black text-reward-fg">+{xp} XP</p>}
      {summary.wrongWords.length > 0 && (
        <div className="flex flex-col gap-2">
          <h2 className="text-left text-sm font-extrabold text-ink-secondary">Cần ôn lại</h2>
          <Words words={summary.wrongWords} />
        </div>
      )}
      <button type="button" onClick={again} className={btnNeutral}>
        Luyện tiếp
      </button>
      {next ?? (
        <Link to={`/bai-giang/khoa/${session.courseId}`} className={`${btnPrimary} rounded-xl text-sm`}>
          Danh sách bài
        </Link>
      )}
    </section>
  )
}

function Problem({ error, onRestart, onRetry, setId }: { error: ApiError | null; onRestart?: () => void; onRetry?: () => void; setId: number }) {
  const { search } = useLocation()
  const gate = error?.details as { courseId?: number; topicId?: number } | undefined
  if (error?.code === 'unit_locked' && gate?.courseId) return <Navigate replace to={`/bai-giang/khoa/${gate.courseId}/unit/${gate.topicId}`} />
  return (
    <div role="alert" className="mx-auto mt-6 flex max-w-md flex-col items-center gap-3 text-center font-bold text-ink-secondary">
      {error?.message ?? 'Không tải được bài luyện. Kiểm tra kết nối rồi thử lại.'}
      {(onRestart ?? onRetry) && (
        <button type="button" onClick={onRestart ?? onRetry} className={btnNeutral}>
          {onRestart ? 'Bắt đầu lại' : 'Thử lại'}
        </button>
      )}
      <Link to={`/the-tu/${setId}${search}`} className="font-extrabold text-brand-strong underline">
        Về bộ thẻ
      </Link>
    </div>
  )
}

function PracticeLoader({ setId }: { setId: number }) {
  const [round, setRound] = useState(0)
  const s = useVocabSession(setId, round)
  if (s.data) return <Practice key={`${s.data.id}-${s.dataUpdatedAt}`} session={s.data} reload={() => void s.refetch()} again={() => setRound((r) => r + 1)} />
  if (s.isPending) return <Skeleton className="mx-auto mt-4 h-64 w-full max-w-xl" />
  return <Problem error={s.error instanceof ApiError ? s.error : null} onRetry={() => void s.refetch()} setId={setId} />
}

// /the-tu/:setId/luyen — luyện từ của bộ thẻ (FR-LMS-08).
export function VocabPracticePage() {
  const id = Number(useParams().setId)
  if (!Number.isInteger(id) || id <= 0) return <p className="font-bold text-ink-secondary">Không tìm thấy bộ thẻ.</p>
  return <PracticeLoader key={id} setId={id} />
}
