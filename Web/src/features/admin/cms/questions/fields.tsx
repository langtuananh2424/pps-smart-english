import { Textarea } from '../../../../components/staff'
import { useState, type ReactNode } from 'react'
import { btnOutline, inputCls, labelCls, MoveButton } from '../staffForm'
import { nextId } from './util'

export const smBtn = btnOutline
export const smInput = inputCls

export const Err = ({ list }: { list: string[] }) =>
  list.length ? (
    <ul role="alert" className="text-sm font-bold text-danger-fg">
      {[...new Set(list)].map((m) => (
        <li key={m}>{m}</li>
      ))}
    </ul>
  ) : null

export function Labeled({ label, htmlFor, children, hint }: { label: string; htmlFor?: string; children: ReactNode; hint?: string }) {
  return (
    <div className="flex min-w-0 flex-col gap-1.5">
      <label htmlFor={htmlFor} className={labelCls}>
        {label}
      </label>
      {children}
      {hint && <p className="text-xs text-ink-muted">{hint}</p>}
    </div>
  )
}

// Mỗi dòng một giá trị; giữ chữ gõ ở state riêng để không mất dòng trống đang gõ.
export function LinesField({ id, label, value, onChange, rows = 3, hint }: { id: string; label: string; value: string[]; onChange: (v: string[]) => void; rows?: number; hint?: string }) {
  const [raw, setRaw] = useState(value.join('\n'))
  return (
    <Labeled label={label} htmlFor={id} hint={hint ?? 'Mỗi dòng một giá trị.'}>
      <Textarea
        id={id}
        rows={rows}
        value={raw}
       
        onChange={(e) => {
          setRaw(e.target.value)
          onChange(e.target.value.split('\n').map((s) => s.trim()).filter(Boolean))
        }}
      />
    </Labeled>
  )
}

export interface IdText {
  id: string
  text: string
}

// Danh sách phần tử {id,text}; id tự đánh, người soạn chỉ thấy chữ. movable: có nút đổi thứ tự.
export function IdTextList({ label, items, onChange, prefix, min = 1, movable = false, paste = false }: { label: string; items: IdText[]; onChange: (v: IdText[]) => void; prefix: string; min?: number; movable?: boolean; paste?: boolean }) {
  const [raw, setRaw] = useState('')
  const set = (i: number, text: string) => onChange(items.map((x, j) => (j === i ? { ...x, text } : x)))
  const move = (i: number, d: number) => {
    const next = [...items]
    ;[next[i], next[i + d]] = [next[i + d], next[i]]
    onChange(next)
  }
  // Dán nhanh: tách theo dòng hoặc dấu phẩy, bỏ trống và trùng (kể cả trùng nhau), cấp id kế tiếp.
  const addPasted = () => {
    const seen = new Set(items.map((x) => x.text.trim()))
    const next = [...items]
    for (const t of raw.split(/[\n,]/).map((x) => x.trim())) {
      if (!t || seen.has(t)) continue
      seen.add(t)
      next.push({ id: nextId(next.map((x) => x.id), prefix), text: t })
    }
    onChange(next)
    setRaw('')
  }
  return (
    <fieldset className="flex flex-col gap-2">
      <legend className={labelCls}>{label}</legend>
      {items.map((it, i) => (
        <div key={it.id} className="flex items-center gap-2">
          <input aria-label={`${label} ${i + 1}`} value={it.text} onChange={(e) => set(i, e.target.value)} className={smInput} />
          {movable && (
            <>
              <MoveButton dir="up" aria-label={`Đưa ${label} ${i + 1} lên`} disabled={i === 0} onClick={() => move(i, -1)} />
              <MoveButton dir="down" aria-label={`Đưa ${label} ${i + 1} xuống`} disabled={i === items.length - 1} onClick={() => move(i, 1)} />
            </>
          )}
          <button type="button" className={smBtn} aria-label={`Xóa ${label} ${i + 1}`} disabled={items.length <= min} onClick={() => onChange(items.filter((_, j) => j !== i))}>
            Xóa
          </button>
        </div>
      ))}
      <button type="button" className={`${smBtn} self-start`} onClick={() => onChange([...items, { id: nextId(items.map((x) => x.id), prefix), text: '' }])}>
        Thêm {label.toLowerCase()}
      </button>
      {paste && (
        <div className="flex flex-col gap-1.5">
          <Textarea aria-label={`Dán nhanh ${label.toLowerCase()}`} rows={2} placeholder="Dán nhanh: mỗi dòng hoặc mỗi dấu phẩy một từ" value={raw} onChange={(e) => setRaw(e.target.value)} />
          <button type="button" className={`${smBtn} self-start`} disabled={!raw.trim()} onClick={addPasted}>
            Thêm
          </button>
        </div>
      )}
    </fieldset>
  )
}
