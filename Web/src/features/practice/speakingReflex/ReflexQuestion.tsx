import { useCallback, useEffect, useRef, useState } from 'react'
import { recorderMessage } from '../../speaking/errors'
import { QuotaText } from '../ai/QuotaGate'
import { useAudioAnswer } from '../ai/useAudioAnswer'
import { pillNeutral, pillPrimary } from '../questions/ui'
import type { Question } from '../types'
import { useSpeechOnset } from './useSpeechOnset'

const NEXT_MS = 3000 // tự sang câu sau sau khi lưu bản ghi
type Phase = 'play' | 'record' | 'saved'

interface Props {
  attemptId: number
  question: Question
  index: number
  total: number
  onSent: (submissionId: number) => void
  onNext: () => void
  track?: (ctl: AbortController) => () => void
}

// Một câu phản xạ (D-183): nghe câu hỏi → tự ghi âm → tự tải lên → lưu. Nghe lại thì hủy bản ghi và đo lại từ đầu.
export function ReflexQuestion({ attemptId, question, index, total, onSent, onNext, track }: Props) {
  const p = question.payload ?? {}
  const maxSeconds: number = p.maxSeconds ?? 30
  const [phase, setPhase] = useState<Phase>('play')
  const [round, setRound] = useState(0)
  const [silent, setSilent] = useState(false)
  const [outOfQuota, setOutOfQuota] = useState(false)
  const discard = useRef(false) // bản ghi vừa dừng do "Nghe lại": bỏ, không gửi
  const started = useRef(-1)
  const getMs = useRef<() => number | null>(() => null)

  const a = useAudioAnswer({
    questionId: question.id, attemptId, maxSeconds, track,
    onQuota: () => setOutOfQuota(true),
    reflexMs: () => getMs.current(),
    onSilent: () => { setSilent(true); setPhase('saved') },
    onSent: (id) => { setPhase('saved'); onSent(id) },
  })
  const playEnd = useRef<number | null>(null) // mốc phát xong câu hỏi: reflexMs tính từ đây, không phải lúc recorder chạy
  getMs.current = useSpeechOnset(a.rec.recording, a.rec.level, playEnd)
  const endPlay = useCallback(() => { playEnd.current = performance.now(); setPhase('record') }, [])

  // Giọng máy đọc đề khi câu không có audio; hết đọc thì sang ghi âm.
  useEffect(() => {
    if (phase !== 'play' || p.audioUrl) return
    const synth = typeof window !== 'undefined' ? window.speechSynthesis : undefined
    if (!synth || typeof SpeechSynthesisUtterance === 'undefined') { endPlay(); return }
    const u = new SpeechSynthesisUtterance(p.prompt)
    u.lang = 'en-US'
    u.onend = u.onerror = endPlay
    synth.cancel()
    synth.speak(u)
    return () => { u.onend = u.onerror = null; synth.cancel() }
  }, [phase, round, p.audioUrl, p.prompt, endPlay])

  useEffect(() => {
    if (phase !== 'record' || started.current === round) return
    started.current = round
    void a.rec.start()
  }, [phase, round]) // eslint-disable-line react-hooks/exhaustive-deps

  useEffect(() => {
    if (!a.audio) return
    if (discard.current) { discard.current = false; a.reset(); return }
    void a.send()
  }, [a.audio]) // eslint-disable-line react-hooks/exhaustive-deps

  useEffect(() => {
    if (phase !== 'saved') return
    const t = setTimeout(onNext, NEXT_MS)
    return () => clearTimeout(t)
  }, [phase, onNext])

  const replay = () => {
    if (a.rec.recording) { discard.current = true; a.rec.stop() } else a.reset()
    setSilent(false)
    setOutOfQuota(false)
    playEnd.current = null
    setRound((r) => r + 1)
    setPhase('play')
  }
  const left = Math.max(0, Math.ceil(maxSeconds - a.rec.elapsed))
  const err = a.rec.error ? recorderMessage(a.rec.error) : outOfQuota ? <QuotaText /> : a.error

  return (
    <article aria-label={`Câu ${index + 1}`} className="flex flex-col gap-3 rounded-lg border-[1.5px] border-line bg-surface p-4 md:p-6">
      <p className="text-[13px] font-extrabold text-brand-strong">Câu {index + 1}/{total}</p>
      <p className="text-lg font-black leading-6 text-ink md:text-2xl md:leading-[30px]">{p.prompt ?? question.prompt}</p>
      {phase === 'play' && (
        <>
          <p role="status" className="font-extrabold text-ink">Đang đọc câu hỏi…</p>
          {p.audioUrl && <audio key={round} aria-label="Câu hỏi" controls autoPlay src={p.audioUrl} onEnded={endPlay} onError={endPlay} className="w-full" />}
        </>
      )}
      {/* Báo trình đọc màn hình một lần khi tự ghi âm; đồng hồ đếm ngược không nằm trong vùng live */}
      {phase === 'record' && <p role="status" className="sr-only">Đang ghi âm</p>}
      {phase === 'record' && !a.audio && !a.converting && a.progress == null && (
        <div className="flex flex-col gap-2 rounded-md bg-danger-bg p-3">
          <p className="font-extrabold text-danger">Đang ghi âm · còn <span aria-label="Thời gian còn lại">{left}s</span></p>
          {a.rec.recording && <button type="button" onClick={a.rec.stop} className={`${pillPrimary} self-start`}>Trả lời xong</button>}
        </div>
      )}
      {a.progress != null && <p role="status" className="font-extrabold text-brand-ink">Đang tải lên {a.progress}%</p>}
      {a.converting && <p role="status" className="font-extrabold text-brand-ink">Đang xử lý bản ghi…</p>}
      {phase === 'saved' && (
        <p role="status" className="rounded-md bg-success-bg px-3.5 py-2 text-sm font-bold text-success-fg">
          {silent ? 'Chưa nghe thấy giọng bạn, câu này được bỏ qua.' : 'Đã lưu bản ghi. Cam sẽ chấm khi bạn nộp bài.'}
        </p>
      )}
      {err && <p role="alert" className="rounded-md bg-danger-bg p-3 text-sm font-bold text-danger-fg">{err}</p>}
      <div className="flex flex-wrap gap-3">
        {a.audio && a.progress == null && (a.error || outOfQuota) && <button type="button" onClick={() => { setOutOfQuota(false); void a.send() }} className={pillPrimary}>Gửi lại</button>}
        {phase === 'saved' ? (
          <button type="button" onClick={onNext} className={pillPrimary}>{index + 1 >= total ? 'Xong' : 'Câu tiếp'}</button>
        ) : (
          <>
            <button type="button" onClick={replay} className={pillNeutral}>Nghe lại</button>
            <button type="button" onClick={onNext} disabled={a.progress != null || a.converting || (!!a.audio && !!a.error)} className={pillNeutral}>Bỏ qua</button>
          </>
        )}
      </div>
    </article>
  )
}
