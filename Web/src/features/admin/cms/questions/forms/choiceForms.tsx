import { DropdownSelect } from '../../../../../components/DropdownSelect'
import { useRef, useState } from 'react'
import { trueFalseValues, trueFalseVariants } from '../../../../exercises/questionTypes'
import { tfLabel } from '../../../../practice/questions/TrueFalse'
import { labelCls } from '../../staffForm'
import { Err, LinesField, Labeled, smBtn, smInput } from '../fields'
import { RichText } from '../RichText'
import type { ChoiceDraft, Obj } from '../types'
import { uid } from '../util'
import { ChoiceImage } from './ChoiceImage'
import { joinChoiceHtml, splitChoiceHtml } from './choiceImg'
import type { EditorProps } from './props'

export const newChoice = (i: number): ChoiceDraft => ({ uid: uid(), label: String.fromCharCode(65 + i), contentHtml: '', isCorrect: false, explanation: '' })

export const ScoringSelect = ({ id, value, onChange }: { id: string; value?: string; onChange: (v: string) => void }) => (
  <Labeled label="Cách chấm" htmlFor={id}>
    <DropdownSelect id={id} className={smInput} value={value ?? 'PARTIAL'} onChange={(e) => onChange(e.target.value)}>
      <option value="PARTIAL">Chấm từng phần</option>
      <option value="ALL">Chấm cả câu (đúng hết mới có điểm)</option>
    </DropdownSelect>
  </Labeled>
)

interface RowProps {
  n: number
  c: ChoiceDraft
  multi: boolean
  canDelete: boolean
  errors: string[]
  set: (p: Partial<ChoiceDraft>) => void
  onDelete: () => void
  onAsset: (assetId: string, src: string) => void
}

// Một lựa chọn một hàng; ảnh và giải thích riêng nằm sau "⋯ Thêm" (tự mở khi đã có dữ liệu).
function ChoiceRow({ n, c, multi, canDelete, errors, set, onDelete, onAsset }: RowProps) {
  const { text, img } = splitChoiceHtml(c.contentHtml)
  const [more, setMore] = useState(() => !!img || !!c.explanation.trim())
  return (
    <div className="flex flex-col gap-2 rounded-sm border border-line-subtle p-2">
      <div className="flex flex-wrap items-start gap-2">
        <input aria-label={`Nhãn ${n}`} value={c.label} maxLength={10} onChange={(e) => set({ label: e.target.value })} className={`${smInput} h-10 max-w-16`} />
        {/* Ảnh tách khỏi RichText để giữ thuộc tính alt, cỡ, vị trí (D-196) */}
        <div className="min-w-48 flex-1">
          <RichText variant="line" label={`Nội dung lựa chọn ${n}`} value={text} onChange={(t) => set({ contentHtml: joinChoiceHtml(t, splitChoiceHtml(c.contentHtml).img) })} />
        </div>
        <label className="flex min-h-11 items-center gap-2 font-extrabold text-ink md:min-h-10">
          <input type={multi ? 'checkbox' : 'radio'} name="correct" checked={c.isCorrect} onChange={(e) => set({ isCorrect: multi ? e.target.checked : true })} />
          Đúng
        </label>
        <button type="button" className={smBtn} aria-expanded={more} onClick={() => setMore((v) => !v)}>
          ⋯ Thêm
        </button>
        <button type="button" className={smBtn} aria-label={`Xóa lựa chọn ${n}`} disabled={!canDelete} onClick={onDelete}>
          Xóa
        </button>
      </div>
      {more && (
        <>
          <ChoiceImage n={n} img={img} onChange={(next) => set({ contentHtml: joinChoiceHtml(splitChoiceHtml(c.contentHtml).text, next) })} onAsset={onAsset} />
          <input aria-label={`Giải thích lựa chọn ${n}`} placeholder="Giải thích riêng (không bắt buộc)" value={c.explanation} onChange={(e) => set({ explanation: e.target.value })} className={smInput} />
        </>
      )}
      <Err list={errors} />
    </div>
  )
}

// Trắc nghiệm một đáp án (radio) hoặc nhiều đáp án (checkbox); đáp án nằm ở choices.
export function ChoiceEditor({ draft, patch, errors }: EditorProps) {
  const multi = draft.type === 'CHOICE_MANY'
  const rows = draft.choices
  const setPick = (v: string) => {
    const payload = { ...draft.payload }
    if (v === '') delete payload.pick
    else payload.pick = Number(v)
    patch({ payload })
  }
  const set = (i: number, p: Partial<ChoiceDraft>) =>
    patch({ choices: rows.map((c, j) => (j === i ? { ...c, ...p } : !multi && p.isCorrect ? { ...c, isCorrect: false } : c)) })
  // Tải ảnh xong sau khi người dùng đã sửa tiếp: chỉ đổi assetId/src của đúng lựa chọn (theo uid) trên bản mới nhất.
  const latest = useRef(rows)
  latest.current = rows
  const setAsset = (id: string, assetId: string, src: string) =>
    patch({
      choices: latest.current.map((c) => {
        if (c.uid !== id) return c
        const { text, img } = splitChoiceHtml(c.contentHtml)
        return { ...c, contentHtml: joinChoiceHtml(text, { alt: '', size: 'MD', pos: 'center', ...img, assetId, src }) }
      }),
    })
  return (
    <div className="flex flex-col gap-3">
      {multi && (
        <div className="grid gap-3 sm:grid-cols-2">
          <ScoringSelect id="scoring" value={draft.payload.scoring} onChange={(scoring) => patch({ payload: { ...draft.payload, scoring } })} />
          <Labeled label="Số đáp án cần chọn" htmlFor="q-pick-count">
            <input id="q-pick-count" type="number" min={2} max={rows.length} step={1} placeholder="Không bắt buộc" className={smInput} value={draft.payload.pick ?? ''} onChange={(e) => setPick(e.target.value)} />
          </Labeled>
        </div>
      )}
      <span className={labelCls}>Lựa chọn · tích vào đáp án đúng</span>
      {rows.map((c, i) => (
        <ChoiceRow
          key={c.uid}
          n={i + 1}
          c={c}
          multi={multi}
          canDelete={rows.length > 2}
          errors={Object.entries(errors).filter(([k]) => k.startsWith(`choices[${i}]`)).map(([, v]) => v)}
          set={(p) => set(i, p)}
          onDelete={() => patch({ choices: rows.filter((_, j) => j !== i) })}
          onAsset={(assetId, src) => setAsset(c.uid, assetId, src)}
        />
      ))}
      <button type="button" className={`${smBtn} self-start`} disabled={rows.length >= 10} onClick={() => patch({ choices: [...rows, newChoice(rows.length)] })}>
        Thêm lựa chọn
      </button>
      <Err list={errors.choices ? [errors.choices] : []} />
    </div>
  )
}

export function TrueFalseEditor({ draft, patch }: EditorProps) {
  const options = trueFalseValues(draft.variant)
  const setVariant = (variant: string) => {
    const values = trueFalseValues(variant)
    const current = draft.answerKey.value
    patch({ variant, answerKey: { value: values.includes(current) ? current : values[0] } })
  }
  return (
    <div className="grid gap-3 sm:grid-cols-2">
      <Labeled label="Biến thể" htmlFor="tf-set">
        <DropdownSelect id="tf-set" className={smInput} value={draft.variant ?? ''} onChange={(e) => setVariant(e.target.value)}>
          {trueFalseVariants.map((v) => <option key={v.code} value={v.code}>{v.label}</option>)}
        </DropdownSelect>
      </Labeled>
      <Labeled label="Đáp án đúng" htmlFor="tf-answer">
        <DropdownSelect id="tf-answer" className={smInput} value={draft.answerKey.value ?? ''} onChange={(e) => patch({ answerKey: { value: e.target.value } })}>
          {options.map((o) => (
            <option key={o} value={o}>
              {tfLabel(o)}
            </option>
          ))}
        </DropdownSelect>
      </Labeled>
      <div className="sm:col-span-2">
        <Labeled label="Phát biểu" htmlFor="tf-statement">
          <input id="tf-statement" className={smInput} maxLength={500} placeholder="Không bắt buộc" value={draft.payload.statement ?? ''} onChange={(e) => patch({ payload: e.target.value.trim() ? { statement: e.target.value } : {} })} />
        </Labeled>
      </div>
    </div>
  )
}
