import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { useOnline } from '../../components/OfflineBanner'
import { ApiError } from '../../lib/api'
import { ExamClock } from '../practice/ExamClock'
import { Modal } from '../practice/Modal'
import { pillNeutral, pillPrimary } from '../practice/questions/ui'
import { TABLE_HTML } from '../practice/html'
import { QuestionStem } from '../practice/QuestionStem'
import { useCountdown } from '../practice/useCountdown'
import type { DraftStatus } from '../practice/useDraft'
import { area } from '../writing/Frame'
import { wordCount } from '../writing/useStoredText'
import { isNetworkError, saveWriting, submitWritingPart } from './api'
import { inlineMessage } from './errors'
import { clearWritingLocal, loadWritingLocal, saveWritingLocal } from './store'
import type { AttemptRef, Texts, WritingStart } from './types'
import { isClosedError, untilOnline, useSyncedDraft } from './useSyncedDraft'

const DRAFT_TEXT: Record<DraftStatus, string> = { idle: '', saving: 'Đang lưu…', saved: 'Đã lưu', failed: 'Lưu thất bại', offline: 'Đang lưu trên máy' }

// Token không còn dùng được (đã vào bài ở máy khác).
export const isLostError = (e: unknown) => e instanceof ApiError && [401, 403, 404].includes(e.status)
const isOver = (e: unknown) => isClosedError(e) || (e instanceof ApiError && e.code === 'placement_writing_closed')

interface Props {
  attempt: AttemptRef
  start: WritingStart
  onDone: () => void
  onLost: () => void
}

export function WritingSession({ attempt, start, onDone, onLost }: Props) {
  const { attemptId, guestToken } = attempt
  const [initial] = useState(() => {
    const local = loadWritingLocal(attemptId)
    const server: Texts = Object.fromEntries((start.draft ?? []).map((d) => [d.questionId, d.text]))
    // Máy còn chữ chưa gửi được thì bản máy thắng; không thì theo máy chủ (có thể đã viết tiếp ở máy khác).
    const texts = local?.pending ? { ...server, ...local.texts } : { ...local?.texts, ...server }
    return { texts, pending: !!local?.pending, deadlineMs: Date.now() + start.remainingSec * 1000 }
  })
  const submitRef = useRef<() => void>(() => {})
  const closed = (e: unknown) => (isLostError(e) ? onLost() : submitRef.current())
  const sync = useSyncedDraft<Texts>({
    initial: initial.texts,
    pending: initial.pending,
    deadlineMs: initial.deadlineMs,
    persist: (texts, _ms, pending) => saveWritingLocal(attemptId, texts, pending),
    send: (texts) => saveWriting(attemptId, texts, guestToken),
    isClosed: (e) => isLostError(e) || isOver(e),
    onClosed: closed,
  })
  const { stop, getValue } = sync
  const [confirm, setConfirm] = useState(false)
  const [busy, setBusy] = useState(false)
  const [waiting, setWaiting] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const submitting = useRef(false)
  const alive = useRef(true)
  useEffect(() => {
    alive.current = true
    return () => { alive.current = false }
  }, [])

  const submit = useCallback(async () => {
    if (submitting.current) return
    submitting.current = true
    setBusy(true)
    setError(null)
    stop()
    while (alive.current) {
      try {
        await submitWritingPart(attemptId, getValue(), guestToken)
        clearWritingLocal(attemptId)
        return onDone()
      } catch (e) {
        if (isOver(e)) return onDone() // máy chủ đã tự nộp theo nháp
        if (isLostError(e)) return onLost()
        if (!isNetworkError(e)) {
          submitting.current = false
          setBusy(false)
          setConfirm(false)
          setError(inlineMessage(e))
          return
        }
        setWaiting(true)
        await untilOnline()
      }
    }
  }, [attemptId, guestToken, stop, getValue, onDone, onLost])
  submitRef.current = () => void submit()

  const initialLeft = useMemo(() => Math.max(0, Math.ceil((sync.deadlineMs - Date.now()) / 1000)), [sync.deadlineMs])
  const secondsLeft = useCountdown(initialLeft, false, sync.deadlineMs, () => void submit())
  const online = useOnline()
  const [index, setIndex] = useState(0)
  const question = start.questions[index]
  const group = start.groups?.find((g) => g.id === question.groupId)
  const text = sync.value[question.id] ?? ''
  const required = question.payload?.requiredWords as number | undefined
  const empty = start.questions.filter((q) => !sync.value[q.id]?.trim()).length
  const task = (i: number) => `Bài ${i + 1}`

  return (
    <div className={`flex min-h-dvh flex-col bg-page ${online ? '' : 'pt-16 md:pt-12'}`}>
      <header className="sticky top-0 z-10 flex flex-wrap items-center gap-2 border-b border-line bg-surface px-3 py-2 md:px-6">
        <h1 className="min-w-0 flex-1 text-xl font-black text-ink">Thi Viết</h1>
        <span role="status" className={`text-xs font-extrabold ${sync.status === 'failed' ? 'text-danger' : 'text-ink-secondary'}`}>{DRAFT_TEXT[sync.status]}</span>
        {secondsLeft != null && <ExamClock secondsLeft={secondsLeft} />}
        <button type="button" onClick={() => setConfirm(true)} disabled={busy} className={`${pillPrimary} !px-4`}>Nộp bài</button>
      </header>
      {(sync.status === 'offline' || waiting) && (
        <p role="status" className="mx-3 mt-2 rounded-md bg-surface px-4 py-2 text-sm font-bold text-ink md:mx-6">
          {waiting ? 'Mất mạng: bài sẽ được nộp khi có mạng.' : 'Đang lưu trên máy, sẽ gửi khi có mạng.'}
        </p>
      )}
      {error && <p role="alert" className="mx-3 mt-2 rounded-md bg-danger-bg px-4 py-2 text-sm font-bold text-danger md:mx-6">{error}</p>}
      <main className="mx-auto flex w-full max-w-[1200px] flex-1 flex-col gap-3 p-3 md:p-6">
        {start.questions.length > 1 && (
          <nav aria-label="Các bài viết" className="flex flex-wrap gap-2">
            {start.questions.map((q, i) => (
              <button key={q.id} type="button" aria-current={i === index ? 'true' : undefined} onClick={() => setIndex(i)} className={i === index ? pillPrimary : pillNeutral}>
                {task(i)}
              </button>
            ))}
          </nav>
        )}
        <div className="grid items-start gap-4 lg:grid-cols-2">
          <section aria-label="Đề viết" className="flex min-w-0 flex-col gap-3 rounded-lg border border-line bg-surface p-4 md:p-6">
            <h2 className="text-sm font-extrabold text-brand-strong">{question.payload?.ieltsTask ? `Task ${String(question.payload.ieltsTask).replace('TASK', '')}` : task(index)}</h2>
            {group?.instruction && <p className="whitespace-pre-line font-semibold text-ink-secondary">{group.instruction}</p>}
            {/* passageHtml và promptHtml đã được máy chủ làm sạch */}
            {group?.passageHtml && <div className={`break-words [&_img]:h-auto [&_img]:max-w-full ${TABLE_HTML}`} dangerouslySetInnerHTML={{ __html: group.passageHtml }} />}
            {question.instruction && <p className="whitespace-pre-line break-words font-semibold text-ink-secondary">{question.instruction}</p>}
            <QuestionStem question={question} className="whitespace-pre-line break-words text-lg font-black text-ink" />
            {question.payload?.task && <p className="whitespace-pre-line font-semibold text-ink-secondary">{question.payload.task}</p>}
            {required != null && <p className="text-sm font-extrabold text-ink-secondary">Yêu cầu tối thiểu {required} từ</p>}
          </section>
          <div className="flex min-w-0 flex-col gap-2">
            <textarea
              key={question.id}
              aria-label={`Bài viết, ${task(index)}`}
              className={`${area} !min-h-[50vh]`}
              value={text}
              maxLength={20000}
              disabled={busy}
              spellCheck={false}
              placeholder="Viết bài của bạn tại đây…"
              onChange={(e) => sync.setValue({ ...sync.getValue(), [question.id]: e.target.value })}
            />
            <p className="text-sm font-extrabold text-ink-secondary">{required != null ? `${wordCount(text)}/${required} từ` : `${wordCount(text)} từ`}</p>
          </div>
        </div>
      </main>
      {confirm && (
        <Modal title="Nộp bài Viết?" locked={busy} onClose={() => setConfirm(false)}>
          <p className="mt-2 text-sm font-semibold text-ink-secondary">
            {empty > 0 ? `Còn ${empty} bài chưa viết. ` : ''}Nộp rồi không sửa được.
          </p>
          {waiting && <p className="mt-2 text-sm font-bold text-ink">Đang chờ mạng để nộp…</p>}
          <div className="mt-5 flex flex-wrap justify-end gap-3">
            <button type="button" disabled={busy} onClick={() => setConfirm(false)} className={`${pillNeutral} !h-11 !text-base`}>Viết tiếp</button>
            <button type="button" disabled={busy} onClick={() => void submit()} className={`${pillPrimary} !h-11 !text-base`}>{busy ? 'Đang nộp…' : 'Nộp bài'}</button>
          </div>
        </Modal>
      )}
    </div>
  )
}
