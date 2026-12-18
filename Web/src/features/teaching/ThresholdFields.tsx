import { useEffect } from 'react'
import { Field } from '../../components/staff'
import { useForcedRule, type ForcedRule } from './api'
import { initThreshold, partName, validInt, validPct, type Threshold } from './threshold'
import { Gate, Labeled } from './ui'

interface Props {
  classId: number
  bankId: number
  value: Threshold | null
  onChange: (t: Threshold) => void
}

// Ngưỡng đạt của bài giao Luyện ép, điền sẵn theo luật của bộ (FR-EX-10, FR-ASG-01).
export function ThresholdFields({ classId, bankId, value, onChange }: Props) {
  const q = useForcedRule(classId, bankId)
  return <Gate q={q}>{(rule) => <Fields rule={rule} value={value} onChange={onChange} />}</Gate>
}

function Fields({ rule, value, onChange }: { rule: ForcedRule; value: Threshold | null; onChange: (t: Threshold) => void }) {
  // Chỉ nạp khi chưa có giá trị: đổi bài thì cha xóa giá trị, nạp lại theo bộ mới.
  useEffect(() => {
    if (!value) onChange(initThreshold(rule))
  }, [value, rule, onChange])
  if (!value) return null
  const set = (patch: Partial<Threshold>) => onChange({ ...value, ...patch })
  const toPart = () => {
    const allEmpty = value.meta.every((p) => (value.parts[p.groupId] ?? '').trim() === '')
    set({ mode: 'PART', parts: allEmpty ? Object.fromEntries(value.meta.map((p) => [p.groupId, value.total])) : value.parts })
  }
  const err = (v: string) => (v.trim() !== '' && !validPct(v) ? 'Nhập số nguyên từ 1 đến 100' : undefined)
  const noParts = value.meta.length === 0
  const num = (id: string, label: string, key: 'play' | 'hint' | 'wrong', max: number, unit?: string, hint?: string) => (
    <Labeled id={id} label={`${label}${unit ? ` (${unit})` : ''}`} hint={hint ?? `Từ 1 đến ${max}`} error={validInt(value[key], max) ? undefined : `Nhập số nguyên từ 1 đến ${max}`}>
      <Field id={id} inputMode="numeric" value={value[key]} onChange={(e) => set({ [key]: e.target.value })} />
    </Labeled>
  )
  return (
    <section aria-label="Luyện ép" className="flex flex-col gap-3">
    <h3 className="text-[13px] font-extrabold text-ink">Luyện ép</h3>
    <div className="grid gap-3 sm:grid-cols-3">
      {value.limits.hasAudio && num('fl-play', 'Số lần nghe', 'play', value.limits.play)}
      {value.limits.hasAudio && num('fl-hint', 'Hiện câu sai sau', 'hint', value.limits.hint, 'lượt', 'Đếm riêng từng phần.')}
      {num('fl-wrong', value.limits.hasAudio ? 'Sai nhiều từ' : 'Gợi ý khi sai từ', 'wrong', value.limits.wrong, 'lần')}
    </div>
    <fieldset className="flex flex-col gap-2">
      <legend className="mb-1 text-xs font-bold text-ink-secondary">Ngưỡng đạt</legend>
      <label className="flex min-h-11 items-center gap-2 text-[13px] font-bold text-ink md:min-h-9">
        <input type="radio" name="threshold" checked={value.mode === 'TOTAL'} onChange={() => set({ mode: 'TOTAL' })} className="size-4 accent-brand-strong" />
        Cả bài
      </label>
      <label className="flex min-h-11 items-center gap-2 text-[13px] font-bold text-ink md:min-h-9">
        <input type="radio" name="threshold" checked={value.mode === 'PART'} disabled={noParts} onChange={toPart} className="size-4 accent-brand-strong" />
        Từng phần
      </label>
      {value.mode === 'TOTAL' ? (
        <Labeled id="thr-total" label="Ngưỡng đạt cả bài (%)" error={value.total.trim() === '' ? 'Nhập số từ 1 đến 100' : err(value.total)}>
          <Field id="thr-total" inputMode="numeric" value={value.total} onChange={(e) => set({ total: e.target.value })} />
        </Labeled>
      ) : (
        <div className="grid gap-3 sm:grid-cols-2">
          {value.meta.map((p, i) => {
            const v = value.parts[p.groupId] ?? ''
            return (
              <Labeled key={p.groupId} id={`thr-${p.groupId}`} label={`${partName(p.title, i)} (${p.questionCount} câu) · %`} hint="Để trống nếu không bắt buộc" error={err(v)}>
                <Field id={`thr-${p.groupId}`} inputMode="numeric" value={v} onChange={(e) => set({ parts: { ...value.parts, [p.groupId]: e.target.value } })} />
              </Labeled>
            )
          })}
          {!value.meta.some((p) => (value.parts[p.groupId] ?? '').trim() !== '') && <p role="alert" className="text-xs font-bold text-danger-fg sm:col-span-2">Cần ít nhất một phần có ngưỡng</p>}
        </div>
      )}
    </fieldset>
    </section>
  )
}
