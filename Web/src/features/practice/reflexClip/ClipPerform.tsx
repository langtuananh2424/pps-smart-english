import { useCallback, useEffect, useRef, useState, type ReactNode } from 'react'
import { recorderMessage } from '../../speaking/errors'
import { canRecord, type RecorderError } from '../../speaking/useRecorder'
import { isSent } from '../ai/answer'
import { QuotaText } from '../ai/QuotaGate'
import { useAudioAnswer } from '../ai/useAudioAnswer'
import { pillPrimary } from '../questions/ui'
import { ReflexVideo, type ReflexApi } from '../reflex/ReflexVideo'
import { useSpeechOnset } from '../speakingReflex/useSpeechOnset'
import type { AiSession, BankGroup } from '../types'
import type { ClipQuestionView } from './api'

interface Props {
  attemptId: number
  group: BankGroup
  questions: ClipQuestionView[] // theo mốc tăng dần
  refs: Record<number, AiSession | undefined>
  disabled?: boolean
  onSpoken: (questionId: number, submissionId: number) => void
  onFinished: () => void
  track?: (ctl: AbortController) => () => void
}

type Phase = 'play' | 'ready' | 'upload' | 'saved'

// D-248 bước 3: phát clip, đến mốc thì video dừng, học viên tự bấm ghi âm và trả lời (không nghe lại, không bỏ qua câu).
// Bản ghi tải lên và chấm nền; video chạy tiếp ngay đến mốc sau. Câu cuối xong thì nộp bài.
export function ClipPerform({ attemptId, group, questions, refs, disabled, onSpoken, onFinished, track }: Props) {
  const root = useRef<HTMLDivElement>(null)
  const video = useRef<ReflexApi | null>(null)
  const [started, setStarted] = useState(false)
  const [blocked, setBlocked] = useState<RecorderError | null>(null)
  const [idx, setIdx] = useState(() => {
    const i = questions.findIndex((q) => !isSent(refs[q.questionId])) // vào lại thì tiếp ở câu chưa có bản ghi
    return i < 0 ? questions.length : i
  })
  const [phase, setPhase] = useState<Phase>('play')
  const [notice, setNotice] = useState<ReactNode>(null)
  const q = questions[idx]
  const from = idx > 0 ? questions[idx - 1].at : 0
  const stoppedAt = useRef<number | null>(null) // lúc video dừng ở mốc: thời gian phản xạ tính từ đây
  const getMs = useRef<() => number | null>(() => null)

  const next = useCallback(() => {
    setNotice(null)
    setPhase('play')
    setIdx((i) => i + 1)
  }, [])
  const a = useAudioAnswer({
    questionId: q?.questionId ?? 0, attemptId, maxSeconds: q?.maxSeconds ?? 30, track,
    onQuota: () => setNotice(<QuotaText />),
    reflexMs: () => getMs.current(),
    onSilent: () => { setNotice('Chưa nghe thấy giọng bạn, câu này tính 0 điểm.'); setPhase('saved') },
    onSent: (id) => { onSpoken(q.questionId, id); setPhase('saved') },
  })
  getMs.current = useSpeechOnset(a.rec.recording, a.rec.level, stoppedAt)

  useEffect(() => { if (a.audio) { setPhase('upload'); void a.send() } }, [a.audio]) // eslint-disable-line react-hooks/exhaustive-deps
  useEffect(() => { if (phase === 'saved') { a.reset(); next() } }, [phase]) // eslint-disable-line react-hooks/exhaustive-deps
  useEffect(() => { if (started && q && phase === 'play') video.current?.play(from, q.at) }, [started, idx, phase]) // eslint-disable-line react-hooks/exhaustive-deps
  const finished = idx >= questions.length
  useEffect(() => {
    if (!finished || !started) return
    if (document.fullscreenElement) void document.exitFullscreen?.().catch(() => {})
    onFinished()
  }, [finished]) // eslint-disable-line react-hooks/exhaustive-deps

  const onMark = useCallback(() => { stoppedAt.current = performance.now(); setPhase('ready') }, [])

  const begin = async () => {
    setBlocked(null)
    if (!canRecord()) return setBlocked('unsupported')
    try {
      const s = await navigator.mediaDevices.getUserMedia({ audio: true })
      s.getTracks().forEach((t) => t.stop())
      setStarted(true)
      void root.current?.requestFullscreen?.().catch(() => {})
    } catch {
      setBlocked('denied')
    }
  }

  if (finished) return <p role="status" className="rounded-lg border-[1.5px] border-line bg-surface p-6 text-center text-lg font-black text-ink">Bạn đã nói xong cả clip. Đang nộp bài để Cam chấm…</p>
  if (!started)
    return (
      <div ref={root}>
        <section aria-label="Bước 3 · Nói theo clip" className="flex flex-col items-center gap-3 rounded-lg border-[1.5px] border-line bg-surface p-6 text-center">
          <h2 className="text-xl font-black text-ink">Nói theo clip</h2>
          <p className="text-base font-semibold text-ink-secondary">Video dừng ở mỗi câu hỏi. Bạn bấm "Bắt đầu ghi âm" rồi trả lời ngay, nói xong bấm "Trả lời xong". Không xem lại câu hỏi và không bỏ qua câu.</p>
          {blocked && <p role="alert" className="rounded-md bg-danger-bg p-3 text-sm font-bold text-danger-fg">{recorderMessage(blocked)}</p>}
          <button type="button" onClick={() => void begin()} className={pillPrimary}>{blocked ? 'Thử lại' : idx > 0 ? 'Làm tiếp' : 'Bắt đầu'}</button>
        </section>
      </div>
    )

  const left = Math.max(0, Math.ceil(q.maxSeconds - a.rec.elapsed))
  const err = a.rec.error ? recorderMessage(a.rec.error) : notice ?? a.error
  return (
    <div ref={root} className="flex flex-col gap-3 bg-page p-3 md:p-4">
      <p className="text-[13px] font-extrabold tracking-wide text-brand-strong">
        {a.rec.recording ? 'ĐANG GHI ÂM' : phase === 'play' ? 'ĐANG PHÁT CLIP' : `CÂU HỎI ${idx + 1}/${questions.length}`}
      </p>
      <ReflexVideo group={group} apiRef={video} onMark={onMark} expectPlaying={phase === 'play'} />
      {phase === 'ready' && !a.rec.recording && !a.audio && !a.converting && (
        <button type="button" disabled={disabled} onClick={() => void a.rec.start()} className={`${pillPrimary} self-center`}>Bắt đầu ghi âm</button>
      )}
      {a.rec.recording && (
        <div className="flex items-center justify-between gap-3 rounded-md bg-danger-bg p-3">
          <p className="font-extrabold text-danger">Đang ghi âm · còn <span aria-label="Thời gian còn lại">{left}s</span></p>
          <button type="button" onClick={a.rec.stop} className={pillPrimary}>Trả lời xong</button>
        </div>
      )}
      {(a.converting || a.progress != null) && <p role="status" className="font-extrabold text-brand-ink">Đang lưu bản ghi…</p>}
      {err && <p role="alert" className="rounded-md bg-danger-bg p-3 text-sm font-bold text-danger-fg">{err}</p>}
      {a.audio && a.progress == null && (a.error || notice) && <button type="button" onClick={() => { setNotice(null); void a.send() }} className={`${pillPrimary} self-start`}>Gửi lại</button>}
    </div>
  )
}
