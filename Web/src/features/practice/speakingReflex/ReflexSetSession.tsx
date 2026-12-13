import { useCallback, useEffect, useState } from 'react'
import cam from '../../../assets/exercises/cam-kinh-lup.webp'
import { useAiEstimate } from '../../wallet/AiCostNote'
import { recorderMessage } from '../../speaking/errors'
import { canRecord, type RecorderError } from '../../speaking/useRecorder'
import { isSent } from '../ai/answer'
import { pillPrimary } from '../questions/ui'
import type { AiSession, Question } from '../types'
import { ReflexQuestion } from './ReflexQuestion'

interface Props {
  attemptId: number
  questions: Question[] // câu của bộ, theo thứ tự
  refs: Record<number, AiSession | undefined>
  onSpoken: (questionId: number, submissionId: number) => void
  track?: (ctl: AbortController) => () => void
  onFinished?: () => void // làm xong câu cuối trong phiên này: nơi gọi tự nộp lượt
  submitError?: string | null // tự nộp lỗi (mạng, 429): hiện lỗi và nút Nộp lại thay vì "Đang nộp bài"
}

// Bộ Luyện phản xạ nói (D-183): giới thiệu + kiểm tra micro → từng câu → báo xong, kết quả hiện sau khi nộp bài.
export function ReflexSetSession({ attemptId, questions, refs, onSpoken, track, onFinished, submitError }: Props) {
  // Lượt của đúng khóa chứa bộ (không cộng các khóa khác) và đúng trọng số cả bộ.
  const est = useAiEstimate({ kind: 'SPEAKING', questionId: questions[0]?.id ?? 0, attemptId }, questions.length > 0).data
  const [started, setStarted] = useState(false)
  const [blocked, setBlocked] = useState<RecorderError | null>(null)
  // Vào lại thì tiếp ở câu đầu chưa có bản ghi.
  const [idx, setIdx] = useState(() => {
    const i = questions.findIndex((q) => !isSent(refs[q.id]))
    return i < 0 ? questions.length : i
  })
  const next = useCallback(() => setIdx((i) => i + 1), [])

  const begin = async () => {
    setBlocked(null)
    if (!canRecord()) return setBlocked('unsupported')
    try {
      const s = await navigator.mediaDevices.getUserMedia({ audio: true })
      s.getTracks().forEach((t) => t.stop())
      setStarted(true)
    } catch {
      setBlocked('denied')
    }
  }

  const finished = idx >= questions.length
  const autoSubmit = finished && started
  useEffect(() => { if (autoSubmit) onFinished?.() }, [autoSubmit]) // eslint-disable-line react-hooks/exhaustive-deps -- chỉ một lần khi vừa xong; Player chặn nộp hai lần
  if (finished && autoSubmit && onFinished && submitError) {
    return (
      <section className="flex flex-col items-center gap-3 rounded-lg border-[1.5px] border-line bg-surface p-6 text-center">
        <p role="alert" className="text-lg font-black text-danger">Chưa nộp được bài. {submitError}</p>
        <button type="button" onClick={onFinished} className={pillPrimary}>Nộp lại</button>
      </section>
    )
  }
  if (finished)
    return <p role="status" className="rounded-lg border-[1.5px] border-line bg-surface p-6 text-center text-lg font-black text-ink">{autoSubmit && onFinished ? 'Bạn đã làm xong bộ. Đang nộp bài để Cam chấm…' : 'Bạn đã làm xong bộ. Bấm Nộp bài để Cam chấm và xem kết quả.'}</p>
  if (!started) {
    const seconds = questions.map((q) => q.payload?.maxSeconds ?? 30)
    return (
      <section aria-label="Giới thiệu" className="flex flex-col items-center gap-3 rounded-lg border-[1.5px] border-line bg-surface p-6 text-center">
        <img src={cam} alt="" width={96} height={96} />
        <h2 className="text-xl font-black text-ink">Luyện phản xạ nói</h2>
        <p className="text-base font-semibold text-ink-secondary">{questions.length} câu · mỗi câu tối đa {Math.max(...seconds)} giây. Nghe câu hỏi rồi trả lời ngay, máy tự ghi âm.</p>
        <p className="text-sm font-bold text-ink-secondary">{est?.free ? 'Bài được giao: không trừ lượt chấm.' : <>Nộp bài sẽ trừ {est?.cost ?? 1} lượt chấm cho cả bộ.{est && ` Bạn còn ${est.available} lượt.`}</>}</p>
        {blocked && <p role="alert" className="rounded-md bg-danger-bg p-3 text-sm font-bold text-danger-fg">{recorderMessage(blocked)}</p>}
        <button type="button" onClick={() => void begin()} className={pillPrimary}>{blocked ? 'Thử lại' : idx > 0 ? 'Làm tiếp' : 'Bắt đầu'}</button>
      </section>
    )
  }
  return (
    <ReflexQuestion
      key={questions[idx].id} attemptId={attemptId} question={questions[idx]} index={idx} total={questions.length}
      onSent={(id) => onSpoken(questions[idx].id, id)} onNext={next} track={track}
    />
  )
}
