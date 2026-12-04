import { ChoiceNotes } from './ChoiceNotes'
import { useGrammarElements } from './elements'
import { describeAnswer } from './describe'
import { pillPrimary } from './questions/ui'
import { Line } from './ResultView'
import type { CheckState, GroupLayout, Question } from './types'
import { isLocked } from './useCheck'

interface Props {
  state?: CheckState
  question: Question
  layout?: GroupLayout | null
  // Nút Kiểm tra/Câu tiếp chỉ hiện khi truyền onCheck (IELTS); Player đặt nút ở thanh dưới.
  canCheck?: boolean // đã có câu trả lời và lượt không tạm dừng
  pending?: boolean
  onCheck?: () => void
  onNext?: () => void
  showReveal?: boolean
}

// D-150, D-163: kết quả của câu (và nút Kiểm tra nếu có onCheck); chỉ khi hết lượt mà vẫn sai mới hiện đáp án đúng và giải thích.
export function CheckBar({ state, question, layout, canCheck, pending, onCheck, onNext, showReveal = true }: Props) {
  const locked = isLocked(state)
  return (
    <>
      <span role="status" className="sr-only">
        {state?.correct ? 'Đúng rồi!' : state && locked ? 'Cần sửa' : state ? 'Cần sửa, thử lại nhé' : ''}
      </span>
      {!locked && onCheck ? (
        <div className="flex justify-end">
          <button type="button" onClick={onCheck} disabled={!canCheck || !!pending} className={`${pillPrimary} !h-11 !text-base`}>
            Kiểm tra
          </button>
        </div>
      ) : state?.correct && onNext ? (
        <div className="flex justify-end">
          <button type="button" onClick={onNext} className={`${pillPrimary} !h-11 !text-base`}>
            Câu tiếp ›
          </button>
        </div>
      ) : null}
      {showReveal && state && !state.correct && locked && <RevealedAnswer state={state} question={question} layout={layout} />}
    </>
  )
}

export function RevealedAnswer({ state, question, layout }: { state: CheckState; question: Question; layout?: GroupLayout | null }) {
  const elements = useGrammarElements()
  const correct = describeAnswer(question, state.correctAnswer, elements.name, layout)
  if (!correct && !state.explanation && !state.choiceNotes?.length) return null
  return (
    <div className="flex flex-col gap-2">
      <dl className="flex flex-col gap-1.5 text-sm font-semibold">
        {correct && <Line label="Đáp án đúng" text={correct} />}
        {state.explanation && <Line label="Giải thích" text={state.explanation} />}
      </dl>
      <ChoiceNotes notes={state.choiceNotes} />
    </div>
  )
}
