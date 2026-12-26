import { DropdownSelect } from '../../../../../components/DropdownSelect'
import { gapFillVariant, gapFillVariantList } from '../../../../exercises/questionTypes'
import { IdTextList, Labeled, LinesField, smInput, type IdText } from '../fields'
import { layoutChoices, layoutSlots } from '../layout/layoutModel'
import type { Obj } from '../types'
import { placeholders, slotName } from '../util'
import { BlankText } from './blankForms'
import { ScoringSelect } from './choiceForms'
import type { EditorProps } from './props'

// D-202: GAP_FILL. Cách A (payload.gaps): đoạn văn của riêng câu; Cách B (payload.slot): một chỗ trống của bố cục nhóm.
const MODES = [
  ['TYPE', 'Gõ chữ'],
  ['SELECT', 'Chọn trong danh sách'],
  ['BANK', 'Chọn từ trong hộp từ'],
] as const
type Mode = (typeof MODES)[number][0]

const emptyKey = (mode: Mode) => (mode === 'TYPE' ? { accepted: [] } : { option: '' })
const twoOptions = (): IdText[] => [{ id: 'o1', text: '' }, { id: 'o2', text: '' }]
const newBank = () => ({ words: [{ id: 'w1', text: '' }, { id: 'w2', text: '' }], reuse: false })

export const emptyGaps = () => ({ payload: { gaps: [{ id: '1', mode: 'TYPE' }] }, answerKey: { gaps: { '1': { accepted: [] } } } })
const emptySlot = () => ({ payload: { slot: '', mode: 'TYPE' }, answerKey: { accepted: [] } })

const ModeSelect = ({ id, value, onChange }: { id: string; value: Mode; onChange: (m: Mode) => void }) => (
  <Labeled label="Học viên trả lời bằng cách" htmlFor={id}>
    <DropdownSelect id={id} className={smInput} value={value} onChange={(e) => onChange(e.target.value as Mode)}>
      {MODES.map(([c, l]) => <option key={c} value={c}>{l}</option>)}
    </DropdownSelect>
  </Labeled>
)

const PickAnswer = ({ id, label, value, choices, onChange }: { id: string; label: string; value: string; choices: Partial<IdText>[]; onChange: (v: string) => void }) => (
  <Labeled label={label} htmlFor={id} hint={choices.length ? undefined : 'Cần có lựa chọn trước.'}>
    <DropdownSelect id={id} className={smInput} value={value} onChange={(e) => onChange(e.target.value)}>
      <option value="">Chọn đáp án</option>
      {choices.map((c) => <option key={c.id} value={c.id}>{c.text || c.id}</option>)}
    </DropdownSelect>
  </Labeled>
)

const MaxWords = ({ id, value, onChange }: { id: string; value?: number; onChange: (v: number | undefined) => void }) => (
  <Labeled label="Số từ tối đa (không bắt buộc)" htmlFor={id}>
    <input id={id} type="number" min={1} className={`${smInput} max-w-40`} value={value ?? ''} onChange={(e) => onChange(e.target.value === '' ? undefined : Number(e.target.value))} />
  </Labeled>
)

export function GapFillEditor(props: EditorProps) {
  const { draft, patch, ielts, placement } = props
  const slot = typeof draft.payload.slot === 'string'
  const info = gapFillVariant(draft.variant)
  // Biến thể quyết định cách: có bố cục (SUMMARY...) là Cách B, không có bố cục (SENTENCE, SHORT, DICTATION) là Cách A.
  const forced = info ? (info.layout ? 'SLOT' : 'GAPS') : null
  const reset = (toSlot: boolean) => patch(toSlot ? emptySlot() : emptyGaps())
  const setVariant = (code: string) => {
    const next = gapFillVariant(code)
    patch({ variant: code || null })
    if (next && !!next.layout !== slot) reset(!!next.layout)
  }
  return (
    <div className="flex flex-col gap-3">
      <Labeled label="Biến thể" htmlFor="gf-variant">
        <DropdownSelect id="gf-variant" className={smInput} value={draft.variant ?? ''} onChange={(e) => setVariant(e.target.value)}>
          <option value="">Thường</option>
          {/* D-161: biến thể IELTS chỉ ở bộ của khóa IELTS; câu đã có vẫn hiện để giữ giá trị. */}
          {gapFillVariantList.filter((v) => v.family !== 'IELTS' || ielts || (placement && v.layout) || v.code === draft.variant).map((v) => <option key={v.code} value={v.code}>{v.label}</option>)}
        </DropdownSelect>
      </Labeled>
      {draft.variant === 'DICTATION' && <p className="text-sm font-semibold text-ink-secondary">Audio gắn ở nhóm câu (bắt buộc có audio). Khi so, dấu câu bị bỏ qua.</p>}
      {!forced && (
        <Labeled label="Ô trống đặt ở đâu?" htmlFor="gf-where">
          <DropdownSelect id="gf-where" className={smInput} value={slot ? 'SLOT' : 'GAPS'} onChange={(e) => reset(e.target.value === 'SLOT')}>
            <option value="GAPS">Trong đề của chính câu này</option>
            <option value="SLOT">Trong khung dùng chung của nhóm (hộp từ, phiếu, bảng…)</option>
          </DropdownSelect>
        </Labeled>
      )}
      {slot ? <SlotEditor {...props} /> : <GapsEditor {...props} />}
    </div>
  )
}

function SlotEditor({ draft, patch, layout }: EditorProps) {
  const p: Obj = draft.payload
  const mode = (p.mode ?? 'TYPE') as Mode
  const setP = (key: string, value: unknown) => {
    const next: Obj = { ...p, [key]: value }
    if (value === undefined || value === '') delete next[key]
    patch({ payload: next })
  }
  const changeMode = (m: Mode) => {
    const next: Obj = { ...p, mode: m }
    delete next.maxWords
    if (m === 'SELECT') next.options = twoOptions()
    else delete next.options
    patch({ payload: next, answerKey: emptyKey(m) })
  }
  const slots = layoutSlots(layout)
  const options: IdText[] = p.options ?? []
  return (
    <>
      <Labeled label="Chỗ trống của câu" htmlFor="q-slot" hint={slots.length ? undefined : 'Chọn bài (Ex.) có bố cục chứa chỗ trống trước.'}>
        <DropdownSelect id="q-slot" className={smInput} value={p.slot ?? ''} onChange={(e) => setP('slot', e.target.value)}>
          <option value="">Chọn chỗ trống</option>
          {slots.map((s) => <option key={s} value={s}>{slotName(s) === s ? s : `${slotName(s)} · ${s}`}</option>)}
        </DropdownSelect>
        {p.slot && !slots.includes(p.slot) && <p role="status" className="text-sm font-bold text-reward-fg">Chỗ trống chưa có trong bố cục của bài</p>}
      </Labeled>
      {draft.variant === 'DIAGRAM' && (
        <Labeled label="Mô tả vị trí nhãn" htmlFor="q-description">
          <input id="q-description" className={smInput} value={p.description ?? ''} onChange={(e) => setP('description', e.target.value)} />
        </Labeled>
      )}
      <ModeSelect id="gf-mode" value={mode} onChange={changeMode} />
      {mode === 'TYPE' && (
        <>
          <LinesField id="accepted" label="Đáp án chấp nhận" hint="Mỗi dòng một đáp án; không phân biệt hoa thường." value={draft.answerKey.accepted ?? []} onChange={(accepted) => patch({ answerKey: { accepted } })} />
          <MaxWords id="q-maxWords" value={p.maxWords} onChange={(v) => setP('maxWords', v)} />
        </>
      )}
      {mode === 'SELECT' && (
        <>
          <IdTextList label="Lựa chọn" prefix="o" min={2} items={options} onChange={(o) => setP('options', o)} />
          <PickAnswer id="q-pick" label="Đáp án đúng" value={draft.answerKey.option ?? ''} choices={options} onChange={(option) => patch({ answerKey: { option } })} />
        </>
      )}
      {mode === 'BANK' && (
        <PickAnswer id="q-pick" label="Từ đúng trong hộp từ của bài" value={draft.answerKey.option ?? ''} choices={layoutChoices(layout, 'words')} onChange={(option) => patch({ answerKey: { option } })} />
      )}
    </>
  )
}

interface Gap { id: string; mode: Mode; maxWords?: number; options?: IdText[]; label?: string }

function GapsEditor({ draft, patch }: EditorProps) {
  const p: Obj = draft.payload
  const gaps: Gap[] = p.gaps ?? []
  const keys: Obj = draft.answerKey.gaps ?? {}
  const text: string = p.text ?? ''
  const bank: { words: IdText[]; reuse?: boolean } | undefined = p.bank

  // Gộp payload/answerKey mới, giữ cho bank luôn khớp với việc còn chỗ trống BANK hay không.
  const commit = (nextGaps: Gap[], nextKeys: Obj, extra: Obj = {}) => {
    const payload: Obj = { ...p, ...extra, gaps: nextGaps }
    if (!String(payload.text ?? '').trim()) delete payload.text
    const needBank = nextGaps.some((g) => g.mode === 'BANK')
    if (!needBank) delete payload.bank
    else if (!payload.bank) payload.bank = newBank()
    patch({ payload, answerKey: { gaps: nextKeys } })
  }
  const setText = (t: string) => {
    const ids = placeholders(t)
    const used = ids.length ? ids : ['1']
    commit(
      used.map((id) => gaps.find((g) => g.id === id) ?? { id, mode: 'TYPE' as Mode }),
      Object.fromEntries(used.map((id) => [id, keys[id] ?? emptyKey('TYPE')])),
      { text: t },
    )
  }
  const setGap = (id: string, change: Partial<Gap>) => commit(gaps.map((g) => (g.id === id ? { ...g, ...change } : g)), keys)
  const dropEmpty = (g: Gap): Gap => Object.fromEntries(Object.entries(g).filter(([, v]) => v !== undefined && v !== '')) as unknown as Gap
  const changeMode = (g: Gap, m: Mode) => {
    const next: Gap = { id: g.id, mode: m, label: g.label }
    if (m === 'SELECT') next.options = twoOptions()
    commit(gaps.map((x) => (x.id === g.id ? dropEmpty(next) : x)), { ...keys, [g.id]: emptyKey(m) })
  }
  const single = gaps.length === 1 && !text.trim()
  const setBank = (change: Partial<{ words: IdText[]; reuse: boolean }>) => patch({ payload: { ...p, bank: { ...bank, ...change } } })
  return (
    <>
      {draft.variant !== 'SHORT' && draft.variant !== 'DICTATION' && <BlankText text={text} onChange={setText} />}
      {gaps.map((g) => (
        <div key={g.id} className="flex flex-col gap-2 rounded-sm border border-line-subtle p-3">
          {!single && <p className="text-sm font-extrabold text-ink">Chỗ trống {`{${g.id}}`}</p>}
          <ModeSelect id={`gf-mode-${g.id}`} value={g.mode} onChange={(m) => changeMode(g, m)} />
          {g.mode === 'TYPE' && (
            <>
              <LinesField id={`gf-acc-${g.id}`} label="Đáp án chấp nhận" hint="Mỗi dòng một đáp án; không phân biệt hoa thường." value={keys[g.id]?.accepted ?? []} onChange={(accepted) => commit(gaps, { ...keys, [g.id]: { accepted } })} />
              <MaxWords id={`gf-max-${g.id}`} value={g.maxWords} onChange={(v) => setGap(g.id, { maxWords: v })} />
            </>
          )}
          {g.mode === 'SELECT' && (
            <>
              <IdTextList label="Lựa chọn" prefix="o" min={2} items={g.options ?? []} onChange={(options) => setGap(g.id, { options })} />
              <PickAnswer id={`gf-pick-${g.id}`} label="Đáp án đúng" value={keys[g.id]?.option ?? ''} choices={g.options ?? []} onChange={(option) => commit(gaps, { ...keys, [g.id]: { option } })} />
            </>
          )}
          {g.mode === 'BANK' && (
            <PickAnswer id={`gf-pick-${g.id}`} label="Từ đúng trong hộp từ" value={keys[g.id]?.option ?? ''} choices={bank?.words ?? []} onChange={(option) => commit(gaps, { ...keys, [g.id]: { option } })} />
          )}
          {!single && (
            <input aria-label={`Tên chỗ trống {${g.id}}`} placeholder="Tên chỗ trống (không bắt buộc)" maxLength={100} value={g.label ?? ''} onChange={(e) => setGap(g.id, { label: e.target.value || undefined })} className={smInput} />
          )}
        </div>
      ))}
      {bank && (
        <>
          <IdTextList label="Hộp từ" prefix="w" min={2} paste items={bank.words} onChange={(words) => setBank({ words })} />
          <label className="flex min-h-11 md:min-h-10 items-center gap-2 font-extrabold text-ink">
            <input type="checkbox" checked={!!bank.reuse} onChange={(e) => setBank({ reuse: e.target.checked })} />
            Cho dùng lại một từ ở nhiều chỗ trống
          </label>
        </>
      )}
      {gaps.length > 1 && <ScoringSelect id="scoring" value={p.scoring} onChange={(scoring) => patch({ payload: { ...p, scoring } })} />}
    </>
  )
}
