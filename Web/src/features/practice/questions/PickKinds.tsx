import { PickSelect, pickAnswered, pickKey, pickOptions } from '../layout/controls'
import { useSfx } from '../sfx'
import type { QuestionProps } from '../types'
export { pickAnswered }

// Câu chọn một mục từ danh sách chung của nhóm (heading, đoạn, đặc điểm, đuôi câu, điểm trên bản đồ, từ trong hộp).
export function MatchPick({ question, value, onChange, disabled, layout }: QuestionProps) {
  const sfx = useSfx()
  const options = pickOptions(layout)
  const key = pickKey(question)
  if (options.length === 0) return <p className="text-sm font-semibold text-ink-secondary">Thiếu danh sách lựa chọn của nhóm.</p>
  return (
    <PickSelect label="Chọn đáp án" value={value?.[key] as string | undefined} options={options} disabled={disabled} onChange={(v) => { sfx('pop'); onChange(v ? { [key]: v } : undefined) }} />
  )
}
