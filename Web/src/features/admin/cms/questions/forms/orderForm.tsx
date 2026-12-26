import { DropdownSelect } from '../../../../../components/DropdownSelect'
import { useEffect, useState } from 'react'
import { IdTextList, Labeled, smBtn, smInput } from '../fields'
import type { Obj } from '../types'
import { nextId, tokenize } from '../util'
import type { EditorProps } from './props'

interface Unit {
  id: string
  text: string
}
const MAX = 30

// Xáo tới khi khác thứ tự gốc (nếu có thể) để câu không bị giải sẵn.
export function shuffle(xs: Unit[]): Unit[] {
  const out = [...xs]
  for (let t = 0; t < 8; t++) {
    for (let i = out.length - 1; i > 0; i--) {
      const j = Math.floor(Math.random() * (i + 1))
      ;[out[i], out[j]] = [out[j], out[i]]
    }
    if (out.some((l, i) => l.text !== xs[i].text)) break
  }
  return out
}

// Câu lưu khối theo thứ tự đã xáo: sắp lại theo accepted[0] (dò từ đầu câu, quay lui khi nhiều khối cùng tiền tố) để form hiện đúng thứ tự đáp án.
export function sortByAccepted(units: Unit[], accepted: string): Unit[] | null {
  const target = accepted.toLowerCase()
  const walk = (pos: number, left: Unit[]): Unit[] | null => {
    while (target[pos] === ' ') pos++
    if (!left.length) return /^[\s.,!?;:]*$/.test(target.slice(pos)) ? [] : null
    for (let i = 0; i < left.length; i++) {
      const t = left[i].text.trim().toLowerCase()
      if (t && target.startsWith(t, pos)) {
        const rest = walk(pos + t.length, left.filter((_, j) => j !== i))
        if (rest) return [left[i], ...rest]
      }
    }
    return null
  }
  return walk(0, units)
}

// Id ngẫu nhiên, không mang thứ tự; server cũng sinh lại khi lưu.
const randomId = () => Math.random().toString(36).slice(2, 8).padEnd(6, '0')
const lettersOf = (word: string): Unit[] => [...word.replace(/\s+/g, '')].slice(0, MAX).map((text) => ({ id: randomId(), text }))

// Đổi kiểu xếp thì làm lại từ đầu: hai kiểu có dữ liệu khác hẳn (khối từ nối bằng dấu cách, chữ cái ghép liền).
const EMPTY: Record<string, { payload: Obj; answerKey: Obj }> = {
  SPACE: { payload: { units: [{ id: 'u1', text: '' }, { id: 'u2', text: '' }], join: 'SPACE' }, answerKey: { accepted: [''] } },
  NONE: { payload: { units: [], join: 'NONE' }, answerKey: { accepted: [''] } },
}

// D-202: ORDER. Chọn "Xếp từ" (khối nối bằng dấu cách) hoặc "Xếp chữ cái" (ghép liền, tối đa 30 chữ, có nút xáo).
export function OrderEditor({ draft, patch }: EditorProps) {
  const letters = draft.payload.join === 'NONE'
  return (
    <div className="flex flex-col gap-3">
      <Labeled label="Kiểu xếp" htmlFor="order-join">
        <DropdownSelect id="order-join" className={smInput} value={letters ? 'NONE' : 'SPACE'} onChange={(e) => patch(EMPTY[e.target.value])}>
          <option value="SPACE">Xếp từ</option>
          <option value="NONE">Xếp chữ cái</option>
        </DropdownSelect>
      </Labeled>
      {letters ? <LettersEditor draft={draft} patch={patch} /> : <WordsEditor draft={draft} patch={patch} />}
    </div>
  )
}

// Xếp từ: thứ tự trong danh sách chính là thứ tự đúng; đáp án chấp nhận là các khối nối bằng dấu cách.
function WordsEditor({ draft, patch }: Pick<EditorProps, 'draft' | 'patch'>) {
  const units: Unit[] = draft.payload.units ?? []
  const [sentence, setSentence] = useState('')
  useEffect(() => {
    const sorted = sortByAccepted(units, draft.answerKey.accepted?.[0] ?? '')
    if (sorted && sorted.some((u, i) => u.id !== units[i].id)) patch({ payload: { units: sorted, join: 'SPACE' } })
    // eslint-disable-next-line react-hooks/exhaustive-deps -- chỉ chạy khi mở câu
  }, [])
  const apply = (u: Unit[]) => patch({ payload: { units: u, join: 'SPACE' }, answerKey: { accepted: [u.map((x) => x.text).join(' ')] } })
  const split = () => {
    const ids: string[] = []
    apply(tokenize(sentence).map((text) => ({ id: (ids.push(nextId(ids, 'u')), ids.at(-1) as string), text })))
  }
  return (
    <>
      <Labeled label="Câu đúng (để tách khối nhanh)" htmlFor="build-sentence">
        <div className="flex gap-2">
          <input id="build-sentence" value={sentence} onChange={(e) => setSentence(e.target.value)} className={smInput} />
          <button type="button" className={smBtn} onClick={split}>
            Tách khối
          </button>
        </div>
      </Labeled>
      <IdTextList label="Khối" prefix="u" min={2} movable items={units} onChange={apply} />
    </>
  )
}

// Xếp chữ cái: nhập từ thì sinh khối chữ đã xáo; người soạn xáo lại hoặc đổi thứ tự hiển thị. accepted[0] luôn là từ đúng.
function LettersEditor({ draft, patch }: Pick<EditorProps, 'draft' | 'patch'>) {
  const word: string = draft.answerKey.accepted?.[0] ?? ''
  const letters: Unit[] = draft.payload.units ?? []
  const apply = (u: Unit[]) => patch({ payload: { units: u, join: 'NONE' } })
  const move = (i: number, d: number) => {
    const next = [...letters]
    ;[next[i], next[i + d]] = [next[i + d], next[i]]
    apply(next)
  }
  return (
    <>
      <Labeled label="Từ đúng" htmlFor="lo-word" hint="Các khối chữ được sinh từ từ này (bỏ khoảng trắng, tối đa 30 chữ).">
        <input
          id="lo-word"
          className={smInput}
          value={word}
          maxLength={MAX}
          onChange={(e) => {
            const w = e.target.value.replace(/\s+/g, '')
            patch({ answerKey: { accepted: [w] }, payload: { units: shuffle(lettersOf(w)), join: 'NONE' } })
          }}
        />
      </Labeled>
      <div className="flex flex-col gap-2">
        <span className="text-sm font-extrabold text-ink">Thứ tự khối chữ học viên thấy</span>
        <div className="flex flex-wrap gap-2" aria-label="Khối chữ">
          {letters.map((l, i) => (
            <div key={l.id} className="flex items-center gap-1 rounded-sm border border-line px-2 py-1 font-black text-ink">
              <button type="button" className={smBtn} aria-label={`Đưa khối ${i + 1} sang trái`} disabled={i === 0} onClick={() => move(i, -1)}>
                ←
              </button>
              <span aria-label={`Khối ${i + 1}`}>{l.text}</span>
              <button type="button" className={smBtn} aria-label={`Đưa khối ${i + 1} sang phải`} disabled={i === letters.length - 1} onClick={() => move(i, 1)}>
                →
              </button>
            </div>
          ))}
        </div>
        <button type="button" className={`${smBtn} self-start`} disabled={letters.length < 2} onClick={() => apply(shuffle(letters))}>
          Xáo
        </button>
      </div>
    </>
  )
}
