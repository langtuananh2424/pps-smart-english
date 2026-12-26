import { DropdownSelect } from '../../../../../components/DropdownSelect'
import { matchVariant, matchVariantList } from '../../../../exercises/questionTypes'
import { IdTextList, Labeled, smInput, type IdText } from '../fields'
import type { Obj } from '../types'
import { ScoringSelect } from './choiceForms'
import { PickEditor } from './pickForms'
import type { EditorProps } from './props'

// Giữ lại chỉ các cặp còn trỏ tới id tồn tại (sau khi xóa phần tử).
const prune = (map: Obj, keys: IdText[], vals: IdText[]): Obj =>
  Object.fromEntries(Object.entries(map).filter(([k, v]) => keys.some((x) => x.id === k) && vals.some((x) => x.id === v)))

interface PairProps {
  items: IdText[]
  options: IdText[]
  map: Obj
  onChange: (m: Obj) => void
  label: string
}

function PairPicker({ items, options, map, onChange, label }: PairProps) {
  return (
    <div className="flex flex-col gap-2">
      {items.map((it, i) => (
        <Labeled key={it.id} label={`${label} ${i + 1}: ${it.text || '(trống)'}`} htmlFor={`pair-${it.id}`}>
          <DropdownSelect id={`pair-${it.id}`} className={smInput} value={map[it.id] ?? ''} onChange={(e) => onChange({ ...map, [it.id]: e.target.value })}>
            <option value="">Chọn đáp án</option>
            {options.map((o, j) => (
              <option key={o.id} value={o.id}>
                {j + 1}. {o.text || '(trống)'}
              </option>
            ))}
          </DropdownSelect>
        </Labeled>
      ))}
    </div>
  )
}

export const emptyMatchTable = () => ({
  payload: { items: [{ id: 'i1', text: '' }], options: [{ id: 'o1', text: '' }, { id: 'o2', text: '' }], scoring: 'PARTIAL' },
  answerKey: { matches: {} },
})
const emptyPick = () => ({ payload: { item: '' }, answerKey: { option: '' } })

// D-202: không biến thể = Cách A (nối cả bảng); biến thể IELTS = Cách B (chọn từ danh sách của nhóm).
export function MatchEditor(props: EditorProps) {
  const { draft, patch, ielts, placement } = props
  const single = !!matchVariant(draft.variant)
  const setVariant = (code: string) => {
    patch({ variant: code || null })
    if (!!code !== single) patch(code ? emptyPick() : emptyMatchTable())
  }
  return (
    <div className="flex flex-col gap-3">
      <Labeled label="Biến thể" htmlFor="match-variant">
        <DropdownSelect id="match-variant" className={smInput} value={draft.variant ?? ''} onChange={(e) => setVariant(e.target.value)}>
          <option value="">Thường</option>
          {/* D-161: biến thể IELTS chỉ ở bộ của khóa IELTS; câu đã có vẫn hiện để giữ giá trị. */}
          {matchVariantList.filter((v) => ielts || placement || v.code === draft.variant).map((v) => <option key={v.code} value={v.code}>{v.label}</option>)}
        </DropdownSelect>
      </Labeled>
      {single ? <PickEditor {...props} /> : <MatchTableEditor {...props} />}
    </div>
  )
}

function MatchTableEditor({ draft, patch }: EditorProps) {
  const items: IdText[] = draft.payload.items ?? []
  const options: IdText[] = draft.payload.options ?? []
  const matches: Obj = draft.answerKey.matches ?? {}
  const apply = (it: IdText[], op: IdText[]) =>
    patch({ payload: { ...draft.payload, items: it, options: op }, answerKey: { matches: prune(matches, it, op) } })
  return (
    <div className="flex flex-col gap-4">
      <Labeled label="Cách làm" htmlFor="match-display">
        <DropdownSelect id="match-display" className={smInput} value={draft.payload.display ?? 'BUTTONS'} onChange={(e) => patch({ payload: { ...draft.payload, display: e.target.value } })}>
          <option value="BUTTONS">Chọn đáp án</option>
          <option value="LINES">Nối đường</option>
        </DropdownSelect>
      </Labeled>
      <ScoringSelect id="scoring" value={draft.payload.scoring} onChange={(scoring) => patch({ payload: { ...draft.payload, scoring } })} />
      <label className="flex min-h-11 md:min-h-9 items-center gap-2 font-bold text-ink">
        <input type="checkbox" checked={!!draft.payload.reuse} onChange={(e) => patch({ payload: { ...draft.payload, reuse: e.target.checked } })} />
        Một lựa chọn được dùng cho nhiều mục
      </label>
      <div className="grid gap-4 md:grid-cols-2">
        <IdTextList label="Mục" prefix="i" items={items} onChange={(it) => apply(it, options)} />
        <IdTextList label="Lựa chọn chung" prefix="o" min={2} items={options} onChange={(op) => apply(items, op)} />
      </div>
      <PairPicker label="Mục" items={items} options={options} map={matches} onChange={(m) => patch({ answerKey: { matches: m } })} />
    </div>
  )
}
