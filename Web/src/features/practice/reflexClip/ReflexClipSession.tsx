import { useQuery } from '@tanstack/react-query'
import { useEffect, useRef, useState } from 'react'
import { ApiError } from '../../../lib/api'
import { pillPrimary } from '../questions/ui'
import { ReflexVideo, type ReflexApi } from '../reflex/ReflexVideo'
import type { AiSession, BankGroup } from '../types'
import { clipKey, fetchClip, type ClipStage } from './api'
import { ClipPerform } from './ClipPerform'
import { ClipRehearse } from './ClipRehearse'
import { ClipWriteChat } from './ClipWriteChat'

interface Props {
  attemptId: number
  group: BankGroup | null
  refs: Record<number, AiSession | undefined>
  disabled?: boolean
  onSpoken: (questionId: number, submissionId: number) => void
  track?: (ctl: AbortController) => () => void
  onFinished: () => void // nói xong câu cuối: nơi gọi tự nộp lượt
  submitError?: string | null
}

const STEPS: { stage: ClipStage; label: string }[] = [
  { stage: 'WRITE', label: '1 · Viết' },
  { stage: 'REHEARSE', label: '2 · Tập nói' },
  { stage: 'PERFORM', label: '3 · Nói theo clip' },
]

// Clip phản xạ (D-247, docs/ba/reflex-clip-spec.md): cả clip là một màn ba bước, máy chủ quyết bước nào đang mở.
export function ReflexClipSession({ attemptId, group, refs, disabled, onSpoken, track, onFinished, submitError }: Props) {
  const view = useQuery({ queryKey: clipKey(attemptId), queryFn: () => fetchClip(attemptId), retry: false, refetchInterval: (q) => (q.state.data?.pending ? 2500 : false) })
  const listen = useRef<ReflexApi | null>(null)
  const [listening, setListening] = useState<number | null>(null)
  const [seenWrite, setSeenWrite] = useState(false) // xem tổng hợp bước viết rồi mới sang tập nói
  const v = view.data
  const stage = v?.stage
  useEffect(() => { if (stage === 'WRITE') setSeenWrite(false) }, [stage])
  useEffect(() => {
    if (listening == null || !v) return
    const i = v.questions.findIndex((q) => q.questionId === listening)
    if (i >= 0) listen.current?.play(i > 0 ? v.questions[i - 1].at : 0, v.questions[i].at)
  }, [listening]) // eslint-disable-line react-hooks/exhaustive-deps

  if (view.isPending) return <p role="status" className="rounded-lg border-[1.5px] border-line bg-surface p-6 text-center font-extrabold text-ink">Đang tải clip…</p>
  if (!v) return <p role="alert" className="rounded-lg bg-danger-bg p-4 font-bold text-danger-fg">{view.error instanceof ApiError ? view.error.message : 'Không tải được clip, thử tải lại trang.'}</p>
  if (submitError)
    return (
      <section className="flex flex-col items-center gap-3 rounded-lg border-[1.5px] border-line bg-surface p-6 text-center">
        <p role="alert" className="text-lg font-black text-danger">Chưa nộp được bài. {submitError}</p>
        <button type="button" onClick={onFinished} className={pillPrimary}>Nộp lại</button>
      </section>
    )

  const showSummary = stage === 'REHEARSE' && !seenWrite && v.questions.every((q) => !q.rehearsed)
  const shown: ClipStage = showSummary ? 'WRITE' : stage!
  return (
    <div className="flex flex-col gap-3">
      <ol aria-label="Các bước" className="flex flex-wrap gap-2">
        {STEPS.map((s) => (
          <li key={s.stage} aria-current={s.stage === shown ? 'step' : undefined}
            className={`rounded-full px-3 py-1 text-sm font-extrabold ${s.stage === shown ? 'bg-brand text-white' : 'bg-subtle text-ink-secondary'}`}>{s.label}</li>
        ))}
      </ol>
      {stage === 'WRITE' && (
        <>
          {listening != null && group && <ReflexVideo group={group} apiRef={listen} onMark={() => setListening(null)} expectPlaying={listening != null} />}
          <ClipWriteChat attemptId={attemptId} view={v} disabled={disabled} onListen={group ? (id) => setListening(id) : undefined} />
        </>
      )}
      {showSummary && (
        <section aria-label="Tổng hợp bước viết" className="flex flex-col gap-3 rounded-lg border-[1.5px] border-line bg-surface p-4 md:p-6">
          <h2 className="text-lg font-black text-ink">Xong bước viết</h2>
          <ul className="flex flex-col gap-2">
            {v.questions.map((q) => (
              <li key={q.questionId} className="rounded-md bg-subtle p-3 text-sm font-semibold text-ink">
                <span className="font-extrabold">{q.passed ? '✓' : '✗'} {q.prompt}</span>
                {q.answer && <span className="block">Bạn viết: {q.answer}</span>}
                {q.note && <span className="block text-ink-secondary">{q.note}</span>}
                {!q.passed && q.correction && <span className="block">Bản sửa để bạn tham khảo: <span className="font-bold">{q.correction}</span></span>}
              </li>
            ))}
          </ul>
          <button type="button" onClick={() => setSeenWrite(true)} className={`${pillPrimary} self-start`}>Sang bước tập nói</button>
        </section>
      )}
      {stage === 'REHEARSE' && !showSummary && <ClipRehearse attemptId={attemptId} view={v} disabled={disabled} />}
      {stage === 'PERFORM' && group && (
        <ClipPerform attemptId={attemptId} group={group} questions={v.questions} refs={refs} disabled={disabled} onSpoken={onSpoken} onFinished={onFinished} track={track} />
      )}
      {stage === 'PERFORM' && !group && <p role="alert" className="rounded-lg bg-danger-bg p-4 font-bold text-danger-fg">Clip chưa có video. Hãy báo giáo viên.</p>}
    </div>
  )
}
