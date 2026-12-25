import { useState } from 'react'
import { btnNeutral } from '../lectures/ui'
import { AnswerInput, answered } from './AnswerInput'
import { AudioButton } from './AudioButton'
import { isDone, type Answer, type Content, type Question, type QuestionState } from './types'

interface Props {
  content: Content
  question: Question
  state?: QuestionState
  // Lượt làm lại cuối bước: ô trống mới, chỉ một lần.
  retry?: boolean
  onCheck: (answer: Answer) => Promise<void>
  onSkip: () => void
  onShowCam: () => void
}

function verdict(s: QuestionState) {
  if (s.skipped) return 'Đã bỏ qua'
  if (s.correct == null) return 'Đã lưu'
  return s.correct ? 'Đúng' : 'Chưa đúng'
}

export function QuestionCard({ content, question, state, retry, onCheck, onSkip, onShowCam }: Props) {
  const [value, setValue] = useState<Answer | undefined>(retry ? undefined : (state?.answer ?? undefined))
  const [busy, setBusy] = useState(false)
  // Lượt làm lại tự biến mất sau khi gửi (tries > 2).
  const locked = !retry && isDone(state)
  const submit = async () => {
    setBusy(true)
    try {
      await onCheck(value!)
    } catch {
      /* lỗi đã báo trong bong bóng Cam, giữ câu trả lời để gửi lại */
    } finally {
      setBusy(false)
    }
  }
  return (
    <div className="flex min-w-0 flex-col gap-2 rounded-2xl border border-line bg-surface p-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <p className="min-w-0 flex-1 break-words font-extrabold text-ink">{retry ? `Làm lại: ${question.prompt}` : question.prompt}</p>
        <AudioButton url={question.audioUrl} />
      </div>
      {question.requiresAudio && !question.audioUrl && <p role="status" className="text-sm font-bold text-ink-secondary">Không phát được âm thanh, bạn có thể bỏ qua câu này.</p>}
      <AnswerInput content={content} question={question} value={value} onChange={setValue} disabled={locked || busy} />
      <div className="flex flex-wrap items-center justify-end gap-2">
        {state && !retry && <span role="status" className={`mr-auto text-sm font-black ${state.correct === false ? 'text-danger-fg' : 'text-success-fg'}`}>{verdict(state)}</span>}
        {state && (state.hint || state.solution || state.explanation) && (
          <button type="button" onClick={onShowCam} className="min-h-11 px-2 text-sm font-extrabold text-brand-strong underline">Hỏi Cam</button>
        )}
        {!locked && (
          <>
            {!retry && <button type="button" onClick={onSkip} className="min-h-11 px-2 text-sm font-extrabold text-ink-secondary">Bỏ qua câu</button>}
            <button type="button" onClick={() => void submit()} disabled={busy || !answered(question.kind, value)} className={`${btnNeutral} disabled:opacity-50`}>
              {question.kind === 'PERSONAL' ? 'Lưu' : 'Kiểm tra'}
            </button>
          </>
        )}
      </div>
    </div>
  )
}
