import { useRef } from 'react'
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
    <select id={id} className={smInput} value={value ?? 'PARTIAL'} onChange={(e) => onChange(e.target.value)}>
      <option value="PARTIAL">Chấm từng phần</option>
      <option value="ALL">Chấm cả câu (đúng hết mới có điểm)</option>
    </select>
  </Labeled>
)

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
        <div key={c.uid} className="flex flex-col gap-2 rounded-sm border border-line-subtle p-3">
          <div className="flex items-center gap-2">
            <input aria-label={`Nhãn ${i + 1}`} value={c.label} maxLength={10} onChange={(e) => set(i, { label: e.target.value })} className={`${smInput} max-w-24`} />
            <label className="flex min-h-10 items-center gap-2 font-extrabold text-ink">
              <input type={multi ? 'checkbox' : 'radio'} name="correct" checked={c.isCorrect} onChange={(e) => set(i, { isCorrect: multi ? e.target.checked : true })} />
              Đúng
            </label>
            <button type="button" className={`${smBtn} ml-auto`} aria-label={`Xóa lựa chọn ${i + 1}`} disabled={rows.length <= 2} onClick={() => patch({ choices: rows.filter((_, j) => j !== i) })}>
              Xóa
            </button>
          </div>
          {/* Ảnh tách khỏi RichText để giữ thuộc tính alt, cỡ, vị trí (D-196) */}
          <RichText compact label={`Nội dung lựa chọn ${i + 1}`} value={splitChoiceHtml(c.contentHtml).text} onChange={(text) => set(i, { contentHtml: joinChoiceHtml(text, splitChoiceHtml(c.contentHtml).img) })} />
          <ChoiceImage n={i + 1} img={splitChoiceHtml(c.contentHtml).img} onChange={(img) => set(i, { contentHtml: joinChoiceHtml(splitChoiceHtml(c.contentHtml).text, img) })} onAsset={(assetId, src) => setAsset(c.uid, assetId, src)} />
          <input aria-label={`Giải thích lựa chọn ${i + 1}`} placeholder="Giải thích riêng (không bắt buộc)" value={c.explanation} onChange={(e) => set(i, { explanation: e.target.value })} className={smInput} />
          <Err list={Object.entries(errors).filter(([k]) => k.startsWith(`choices[${i}]`)).map(([, v]) => v)} />
        </div>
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
        <select id="tf-set" className={smInput} value={draft.variant ?? ''} onChange={(e) => setVariant(e.target.value)}>
          {trueFalseVariants.map((v) => <option key={v.code} value={v.code}>{v.label}</option>)}
        </select>
      </Labeled>
      <Labeled label="Đáp án đúng" htmlFor="tf-answer">
        <select id="tf-answer" className={smInput} value={draft.answerKey.value ?? ''} onChange={(e) => patch({ answerKey: { value: e.target.value } })}>
          {options.map((o) => (
            <option key={o} value={o}>
              {tfLabel(o)}
            </option>
          ))}
        </select>
      </Labeled>
      <div className="sm:col-span-2">
        <Labeled label="Phát biểu" htmlFor="tf-statement">
          <input id="tf-statement" className={smInput} maxLength={500} placeholder="Không bắt buộc" value={draft.payload.statement ?? ''} onChange={(e) => patch({ payload: e.target.value.trim() ? { statement: e.target.value } : {} })} />
        </Labeled>
      </div>
    </div>
  )
}

export function FillTextEditor({ draft, patch }: EditorProps) {
  const maxWords = draft.payload.maxWords as number | undefined
  const setMax = (v: string) => {
    const payload: Obj = { ...draft.payload }
    if (v === '') delete payload.maxWords
    else payload.maxWords = Number(v)
    patch({ payload })
  }
  return (
    <div className="flex flex-col gap-3">
      <LinesField id="accepted" label="Đáp án chấp nhận" hint="Mỗi dòng một đáp án; không phân biệt hoa thường." value={draft.answerKey.accepted ?? []} onChange={(accepted) => patch({ answerKey: { accepted } })} />
      <Labeled label="Số từ tối đa (không bắt buộc)" htmlFor="maxWords">
        <input id="maxWords" type="number" min={1} className={`${smInput} max-w-40`} value={maxWords ?? ''} onChange={(e) => setMax(e.target.value)} />
      </Labeled>
    </div>
  )
}
