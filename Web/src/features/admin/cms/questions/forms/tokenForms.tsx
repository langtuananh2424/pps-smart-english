import { DropdownSelect } from '../../../../../components/DropdownSelect'
import { useState } from 'react'
import { Labeled, LinesField, smBtn, smInput } from '../fields'
import { tokenize } from '../util'
import type { EditorProps } from './props'

// Ô nhập câu: tách từ theo khoảng trắng; đổi số từ thì xóa đáp án cũ vì chỉ số từ không còn đúng.
function SentenceInput({ tokens, onTokens }: { tokens: string[]; onTokens: (t: string[]) => void }) {
  const [text, setText] = useState(tokens.join(' '))
  return (
    <Labeled label="Câu" htmlFor="sentence" hint="Hệ thống tự tách thành từng từ.">
      <input
        id="sentence"
        value={text}
        className={smInput}
        onChange={(e) => {
          setText(e.target.value)
          const next = tokenize(e.target.value)
          if (next.join(' ') !== tokens.join(' ')) onTokens(next)
        }}
      />
    </Labeled>
  )
}

const chip = 'min-h-9 rounded-sm border px-2.5 font-bold'

// Chọn trong câu: bấm từ đầu rồi từ cuối để chọn cụm (kiểu Từ: bấm một từ), gán yếu tố ngữ pháp đang chọn; chọn cách chọn và cách chấm.
export function IdentifyEditor({ draft, patch, elements }: EditorProps) {
  const tokens: string[] = draft.payload.tokens ?? []
  const spans: { start: number; end: number; element: string }[] = draft.answerKey.spans ?? []
  const [start, setStart] = useState<number | null>(null)
  const [element, setElement] = useState(elements[0]?.code ?? '')
  const color = (code: string) => elements.find((e) => e.code === code)?.colorHex
  const wordOnly = draft.payload.select === 'WORD'
  const setPayload = (o: object) => patch({ payload: { ...draft.payload, ...o }, ...('select' in o ? { answerKey: { spans: [] } } : {}) })
  const click = (i: number) => {
    if (start === null && !wordOnly) return setStart(i)
    const from = start ?? i
    patch({ answerKey: { spans: [...spans, { start: Math.min(from, i), end: Math.max(from, i), element }] } })
    setStart(null)
  }
  const covering = (i: number) => spans.filter((s) => s.start <= i && i <= s.end).map((s) => color(s.element) ?? '#999')
  return (
    <div className="flex flex-col gap-3">
      <SentenceInput tokens={tokens} onTokens={(t) => patch({ payload: { ...draft.payload, tokens: t }, answerKey: { spans: [] } })} />
      <div className="grid gap-3 sm:grid-cols-2">
        <Labeled label="Cách chọn" htmlFor="pick-select">
          <DropdownSelect id="pick-select" className={smInput} value={draft.payload.select ?? 'PHRASE'} onChange={(e) => setPayload({ select: e.target.value })}>
            <option value="PHRASE">Cụm từ</option>
            <option value="WORD">Từ</option>
          </DropdownSelect>
        </Labeled>
        <Labeled label="Cách chấm" htmlFor="pick-scoring">
          <DropdownSelect id="pick-scoring" className={smInput} value={draft.payload.scoring ?? 'PARTIAL'} onChange={(e) => setPayload({ scoring: e.target.value })}>
            <option value="PARTIAL">Từng phần</option>
            <option value="ALL">Cả câu</option>
          </DropdownSelect>
        </Labeled>
      </div>
      <Labeled label="Yếu tố ngữ pháp cho cụm sắp chọn" htmlFor="el">
        <DropdownSelect id="el" className={smInput} value={element} onChange={(e) => setElement(e.target.value)}>
          {elements.map((e) => (
            <option key={e.code} value={e.code}>
              {e.name}
            </option>
          ))}
        </DropdownSelect>
      </Labeled>
      <div className="flex flex-wrap gap-1.5" role="group" aria-label="Các từ của câu">
        {tokens.map((t, i) => (
          <button
            key={i}
            type="button"
            aria-pressed={start === i}
            onClick={() => click(i)}
            className={`${chip} ${start === i ? 'border-brand bg-subtle' : 'border-line bg-surface'}`}
            style={covering(i).length ? { borderBottom: `4px solid ${covering(i).at(-1)}` } : undefined}
          >
            {t}
          </button>
        ))}
      </div>
      <p className="text-sm font-semibold text-ink-secondary">{wordOnly ? 'Bấm từ cần chọn.' : start === null ? 'Bấm từ đầu của cụm.' : 'Bấm từ cuối của cụm.'}</p>
      <ul className="flex flex-col gap-1.5">
        {spans.map((s, i) => (
          <li key={i} className="flex items-center gap-2 font-semibold text-ink">
            <span>
              {tokens.slice(s.start, s.end + 1).join(' ')} → {elements.find((e) => e.code === s.element)?.name ?? s.element}
            </span>
            <button type="button" className={`${smBtn} ml-auto`} aria-label={`Xóa cụm ${i + 1}`} onClick={() => patch({ answerKey: { spans: spans.filter((_, j) => j !== i) } })}>
              Xóa
            </button>
          </li>
        ))}
      </ul>
    </div>
  )
}

// Sửa lỗi: bấm đúng một từ sai, nhập các cách sửa chấp nhận.
export function SpotFixEditor({ draft, patch }: EditorProps) {
  const tokens: string[] = draft.payload.tokens ?? []
  const key = draft.answerKey
  const setKey = (o: object) => patch({ answerKey: { ...key, ...o } })
  return (
    <div className="flex flex-col gap-3">
      <SentenceInput tokens={tokens} onTokens={(t) => patch({ payload: { tokens: t }, answerKey: { corrections: key.corrections ?? [] } })} />
      <div className="flex flex-wrap gap-1.5" role="group" aria-label="Chọn từ sai">
        {tokens.map((t, i) => (
          <button key={i} type="button" aria-pressed={key.position === i} onClick={() => setKey({ position: i })} className={`${chip} ${key.position === i ? 'border-danger bg-danger-bg text-danger-fg' : 'border-line bg-surface'}`}>
            {t}
          </button>
        ))}
      </div>
      <LinesField id="corrections" label="Cách sửa chấp nhận" value={key.corrections ?? []} onChange={(corrections) => setKey({ corrections })} />
    </div>
  )
}
