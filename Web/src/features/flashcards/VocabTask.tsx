import { useState } from 'react'
import { MatchLines, linesComplete } from '../practice/questions/MatchLines'
import { Order } from '../practice/questions/Order'
import { field, fieldLabel, option, optionCode } from '../practice/questions/ui'
import type { Answer, Question } from '../practice/types'
import { btnNeutral } from '../lectures/ui'
import type { VocabAnswer, VocabKind, VocabQuestion } from './practiceApi'

export const taskTitle: Record<VocabKind, string> = {
  MEANING_CHOICE: 'Chọn nghĩa đúng',
  IMAGE_CHOICE: 'Chọn ảnh đúng',
  MATCH: 'Nối từ với nghĩa',
  LISTEN_CHOICE: 'Nghe và chọn từ',
  SPELL: 'Xếp chữ thành từ',
  GAP: 'Điền từ vào câu',
}

// Dạng chọn: chạm là chấm ngay, không cần nút Kiểm tra.
export const isChoice = (kind: VocabKind) => kind === 'MEANING_CHOICE' || kind === 'IMAGE_CHOICE' || kind === 'LISTEN_CHOICE'

// Mượn thành phần câu hỏi của màn làm bài cho Nối cặp và Xếp chữ.
const asQuestion = (q: VocabQuestion): Question => ({
  id: q.id,
  type: q.kind === 'MATCH' ? 'MATCH' : 'ORDER',
  prompt: '',
  payload: q.kind === 'MATCH' ? { items: q.items, options: q.options } : { join: 'NONE', units: q.options },
})

export function isComplete(q: VocabQuestion, value: VocabAnswer | undefined) {
  if (!value) return false
  if (q.kind === 'MATCH') return linesComplete(asQuestion(q), value as Answer)
  if (q.kind === 'SPELL') return value.order?.length === q.options?.length
  if (q.kind === 'GAP') return !!value.text?.trim()
  return value.option != null
}

interface Props {
  question: VocabQuestion
  value: VocabAnswer | undefined
  onChange: (v: VocabAnswer | undefined) => void
  onMediaError: () => void
  disabled: boolean
}

export function VocabTask(props: Props) {
  const { question: q, value, onChange, disabled } = props
  const shared = { question: asQuestion(q), value: value as Answer | undefined, onChange: (v: Answer | undefined) => onChange(v as VocabAnswer | undefined), disabled }
  if (q.kind === 'MATCH') {
    const checkState = q.result && {
      questionId: q.id, correct: !!q.result.correct, checksLeft: 0, wrongCount: 0, correctAnswer: { matches: q.result.matches },
    }
    return <MatchLines {...shared} checkState={checkState} />
  }
  if (q.kind === 'SPELL') {
    return (
      <>
        <Prompt>{q.meaning}</Prompt>
        <Order {...shared} />
      </>
    )
  }
  if (q.kind === 'GAP') return <GapTask {...props} />
  return <ChoiceTask {...props} />
}

const Prompt = ({ children }: { children: React.ReactNode }) => <p className="break-words text-center text-2xl font-black text-ink">{children}</p>

function ChoiceTask({ question: q, value, onChange, onMediaError, disabled }: Props) {
  const images = q.kind === 'IMAGE_CHOICE'
  // Có kết quả thì tô đáp án đúng, và tô đỏ lựa chọn sai của học viên.
  const tone = (id: number) => {
    if (!q.result) return option(value?.option === id)
    const mark = id === q.result.option ? 'border-success bg-success-bg' : id === value?.option ? 'border-danger bg-danger-bg' : 'border-line bg-surface opacity-60'
    // không dùng lại option(): lớp hover của nó đè màu đáp án
    return `flex min-h-[52px] w-full items-center gap-2.5 rounded-md border-[1.5px] py-2 pl-2 pr-5 text-left text-base font-semibold text-ink ${mark}`
  }
  return (
    <>
      {q.kind === 'LISTEN_CHOICE' ? <ListenButton url={q.audioUrl} onError={onMediaError} /> : <Prompt>{q.word}</Prompt>}
      <div role="radiogroup" aria-label="Các lựa chọn" className={`grid gap-3 ${images ? 'grid-cols-2' : 'grid-cols-1'}`}>
        {(q.options ?? []).map((o, i) => (
          <button
            key={o.id}
            type="button"
            role="radio"
            aria-checked={value?.option === o.id}
            disabled={disabled}
            onClick={() => onChange({ option: o.id })}
            className={`${tone(o.id)} ${images ? 'flex-col !p-2' : ''}`}
          >
            {images ? (
              <OptionImage url={o.imageUrl} alt={o.text} onError={onMediaError} />
            ) : (
              <>
                <span className={optionCode}>{String.fromCharCode(65 + i)}</span>
                <span className="min-w-0 break-words">{o.text}</span>
              </>
            )}
          </button>
        ))}
      </div>
    </>
  )
}

function OptionImage({ url, alt, onError }: { url?: string; alt: string; onError: () => void }) {
  return <img src={url} alt={alt} onError={onError} className="aspect-[4/3] w-full rounded-sm object-cover" />
}

function ListenButton({ url, onError }: { url?: string; onError: () => void }) {
  const [playing, setPlaying] = useState(false)
  const play = () => {
    if (!url) return onError()
    const audio = new Audio(url)
    setPlaying(true)
    audio.onended = () => setPlaying(false)
    Promise.resolve(audio.play()).catch((e: unknown) => {
      setPlaying(false)
      // trình duyệt chặn hoặc bấm dồn thì bấm lại được, không phải file hỏng
      const name = e instanceof Error || e instanceof DOMException ? e.name : ''
      if (name !== 'NotAllowedError' && name !== 'AbortError') onError()
    })
  }
  return (
    <button type="button" onClick={play} disabled={playing} className={`${btnNeutral} min-h-14 self-center px-8 text-base`}>
      Nghe
    </button>
  )
}

function GapTask({ question: q, value, onChange, disabled }: Props) {
  const id = `gap-${q.id}`
  return (
    <>
      <Prompt>{q.meaning}</Prompt>
      <p className="break-words text-center text-lg font-semibold text-ink">{q.sentence}</p>
      <div className="flex flex-col gap-1.5">
        <label htmlFor={id} className={fieldLabel}>
          Bắt đầu bằng “{q.firstLetter}” · {q.length} ký tự
        </label>
        <input
          id={id}
          value={value?.text ?? ''}
          onChange={(e) => onChange(e.target.value ? { text: e.target.value } : undefined)}
          disabled={disabled}
          maxLength={500}
          autoComplete="off"
          autoCapitalize="none"
          autoCorrect="off"
          spellCheck={false}
          className={field}
        />
      </div>
    </>
  )
}
