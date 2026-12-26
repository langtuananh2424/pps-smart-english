import { Textarea } from '../../../../../components/staff'
import { useRef } from 'react'
import { Labeled, smBtn } from '../fields'
import { placeholders } from '../util'

export interface BlankTextProps {
  text: string
  onChange: (text: string) => void
}

// Ô văn bản có chỗ trống {id}; nút chèn đặt {n} (số nhỏ nhất chưa dùng) tại con trỏ.
export function BlankText({ text, onChange }: BlankTextProps) {
  const ref = useRef<HTMLTextAreaElement>(null)
  const insert = () => {
    const used = placeholders(text)
    let n = 1
    while (used.includes(String(n))) n++
    const el = ref.current
    const at = el?.selectionStart ?? text.length
    onChange(`${text.slice(0, at)}{${n}}${text.slice(el?.selectionEnd ?? at)}`)
  }
  return (
    <Labeled label="Văn bản" htmlFor="blank-text" hint="Chỗ trống viết dạng {1}, {2}...">
      <Textarea ref={ref} id="blank-text" rows={4} value={text} onChange={(e) => onChange(e.target.value)} />
      <button type="button" className={`${smBtn} self-start`} onClick={insert}>
        Chèn chỗ trống
      </button>
    </Labeled>
  )
}
