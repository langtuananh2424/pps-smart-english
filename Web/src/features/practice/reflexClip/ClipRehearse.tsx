import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useEffect, useRef, useState } from 'react'
import { ApiError } from '../../../lib/api'
import { recorderMessage } from '../../speaking/errors'
import { useRecorder } from '../../speaking/useRecorder'
import { ONSET_LEVEL } from '../speakingReflex/useSpeechOnset'
import { pillNeutral, pillPrimary } from '../questions/ui'
import { clipKey, markRehearsed, scriptOf, wordCount, type ClipView } from './api'

const TICK_MS = 150 // khớp nhịp đo mức âm của useRecorder

// D-247 bước 2: đọc to kịch bản (câu đã viết, câu chưa đạt thì bản sửa của Cam) để tập trước. Không tải bản ghi lên, không chấm:
// máy chỉ đo thời gian có tiếng, đủ tỉ lệ so với thời gian đọc ước tính thì tính là đã tập câu đó.
export function ClipRehearse({ attemptId, view, disabled }: { attemptId: number; view: ClipView; disabled?: boolean }) {
  const qc = useQueryClient()
  const q = view.questions.find((x) => !x.rehearsed)
  const done = view.questions.filter((x) => x.rehearsed).length
  const script = q ? scriptOf(q) : ''
  const needMs = Math.max(1000, wordCount(script) * view.rehearseSecondsPerWord * view.rehearseVoicedRatio * 1000)
  const maxSeconds = Math.min(120, Math.ceil(wordCount(script) * view.rehearseSecondsPerWord * 3) + 10)
  const [voiced, setVoiced] = useState(0)
  const [result, setResult] = useState<'ok' | 'short' | null>(null)
  const [notice, setNotice] = useState<string | null>(null)
  const voicedRef = useRef(0)
  const rec = useRecorder(maxSeconds, () => {
    const ok = voicedRef.current >= needMs
    setResult(ok ? 'ok' : 'short')
    if (ok && q) save.mutate(q.questionId)
  })
  const level = useRef(0)
  level.current = rec.level
  useEffect(() => {
    if (!rec.recording) return
    voicedRef.current = 0
    setVoiced(0)
    const t = setInterval(() => {
      if (level.current >= ONSET_LEVEL) { voicedRef.current += TICK_MS; setVoiced(voicedRef.current) }
    }, TICK_MS)
    return () => clearInterval(t)
  }, [rec.recording])
  useEffect(() => { setResult(null); setVoiced(0) }, [q?.questionId])

  const save = useMutation({
    mutationFn: (questionId: number) => markRehearsed(attemptId, questionId),
    onSuccess: (v) => { setNotice(null); qc.setQueryData(clipKey(attemptId), v) },
    onError: (e) => setNotice(e instanceof ApiError ? e.message : 'Chưa lưu được, thử lại nhé.'),
  })

  if (!q) return null
  return (
    <section aria-label="Bước 2 · Tập nói" className="flex flex-col gap-3 rounded-lg border-[1.5px] border-line bg-surface p-4 md:p-6">
      <p className="text-[13px] font-extrabold text-brand-strong">TẬP NÓI · CÂU {done + 1}/{view.questions.length}</p>
      <p className="text-lg font-black leading-6 text-ink md:text-2xl md:leading-[30px]">{q.prompt}</p>
      <div className="rounded-md bg-subtle p-3.5">
        <p className="text-sm font-extrabold text-ink-secondary">{!q.passed && q.correction ? 'Đọc bản sửa của Cam' : 'Đọc câu bạn đã viết'}</p>
        <p className="text-lg font-bold text-ink">{script}</p>
      </div>
      {rec.recording && <p role="status" className="font-extrabold text-danger">Đang ghi · {Math.round(voiced / 100) / 10}s có tiếng</p>}
      {result === 'short' && <p role="status" className="rounded-md bg-muted px-3.5 py-2 text-sm font-bold text-ink">Mình chưa nghe rõ bạn đọc, thử lại nhé.</p>}
      {result === 'ok' && <p role="status" className="rounded-md bg-success-bg px-3.5 py-2 text-sm font-bold text-success-fg">Tốt lắm, sang câu tiếp.</p>}
      {rec.error && <p role="alert" className="rounded-md bg-danger-bg p-3 text-sm font-bold text-danger-fg">{recorderMessage(rec.error)}</p>}
      {notice && <p role="alert" className="rounded-md bg-danger-bg p-3 text-sm font-bold text-danger-fg">{notice}</p>}
      <div className="flex flex-wrap gap-3">
        {rec.recording ? (
          <button type="button" onClick={rec.stop} className={pillPrimary}>Đọc xong</button>
        ) : (
          <button type="button" disabled={disabled || save.isPending} onClick={() => { setResult(null); void rec.start() }} className={pillPrimary}>
            {result === 'short' ? 'Đọc lại' : 'Bắt đầu đọc'}
          </button>
        )}
        {notice && q && <button type="button" onClick={() => save.mutate(q.questionId)} className={pillNeutral}>Lưu lại</button>}
      </div>
    </section>
  )
}
