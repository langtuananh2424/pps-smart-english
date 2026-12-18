import { useEffect, useId, useRef, useState } from 'react'
import { inputCls } from '../staffForm'

export type TagOption = { value: number; label: string; group?: string }

// Bỏ dấu để lọc "chao hoi" ra "Chào hỏi".
const fold = (s: string) => s.normalize('NFD').replace(/[\u{300}-\u{36f}]/gu, '').replace(/đ/gi, 'd').toLowerCase()

// Combobox chọn nhiều: tag đã chọn nằm trong ô, danh sách còn lại mở bằng dropdown.
export function TagSelect({ options, value, onChange, placeholder, disabled, id, ariaLabel, emptyText = 'Không có lựa chọn phù hợp.' }: {
  options: TagOption[]
  value: number[]
  onChange: (v: number[]) => void
  placeholder?: string
  disabled?: boolean
  id?: string
  ariaLabel?: string
  emptyText?: string
}) {
  const uid = useId()
  const listId = `${uid}-list`
  const root = useRef<HTMLDivElement>(null)
  const input = useRef<HTMLInputElement>(null)
  const [open, setOpen] = useState(false)
  const [q, setQ] = useState('')
  const [hi, setHi] = useState(0)

  const byValue = new Map(options.map((o) => [o.value, o]))
  const chosen = value.map((v) => byValue.get(v)).filter((o): o is TagOption => !!o)
  const needle = fold(q.trim())
  const shown = options.filter((o) => !value.includes(o.value) && fold(o.label).includes(needle))
  const active = Math.min(hi, shown.length - 1)

  useEffect(() => {
    if (!open) return
    const out = (e: MouseEvent) => { if (!root.current?.contains(e.target as Node)) setOpen(false) }
    document.addEventListener('mousedown', out)
    return () => document.removeEventListener('mousedown', out)
  }, [open])

  const add = (o: TagOption) => {
    onChange([...value, o.value])
    setQ('')
    setHi(0)
    input.current?.focus()
  }
  const remove = (v: number) => onChange(value.filter((x) => x !== v))

  const onKey = (e: React.KeyboardEvent) => {
    if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
      e.preventDefault()
      setOpen(true)
      if (shown.length) setHi((active + (e.key === 'ArrowDown' ? 1 : -1) + shown.length) % shown.length)
    } else if (e.key === 'Enter') {
      if (open) { e.preventDefault(); if (shown[active]) add(shown[active]) } // đang mở thì Enter không gửi form
    } else if (e.key === 'Escape') {
      if (open) { e.stopPropagation(); setOpen(false) }
    } else if (e.key === 'Backspace' && !q && value.length) {
      remove(value[value.length - 1])
    }
  }

  return (
    <div ref={root} className="relative">
      <div onClick={() => !disabled && (input.current?.focus(), setOpen(true))}
        className={`${inputCls} focus-within:border-brand flex flex-wrap items-center gap-1.5 py-1.5 ${disabled ? 'opacity-60' : 'cursor-text'}`}>
        {chosen.map((o) => (
          <span key={o.value} className="inline-flex min-h-8 items-center gap-1 rounded-full bg-subtle pl-3 pr-1 text-sm font-extrabold text-ink">
            {o.label}
            <button type="button" aria-label={`Bỏ ${o.label}`} disabled={disabled} onClick={(e) => { e.stopPropagation(); remove(o.value) }}
              className="relative after:absolute after:-inset-2.5 after:content-[''] grid size-6 place-items-center rounded-full hover:bg-muted">×</button>
          </span>
        ))}
        <input ref={input} id={id} role="combobox" aria-label={ariaLabel} aria-expanded={open} aria-controls={listId} aria-autocomplete="list"
          aria-activedescendant={open && shown[active] ? `${uid}-o${shown[active].value}` : undefined}
          disabled={disabled} value={q} placeholder={value.length ? undefined : placeholder} autoComplete="off"
          onChange={(e) => { setQ(e.target.value); setHi(0); setOpen(true) }} onFocus={() => setOpen(true)} onKeyDown={onKey}
          className="min-w-24 flex-1 bg-transparent py-1 font-bold outline-none placeholder:text-[#757575]" />
      </div>
      {open && !disabled && (
        <ul id={listId} role="listbox" aria-multiselectable="true" className="absolute z-20 mt-1 max-h-64 w-full overflow-auto rounded-md border border-line-input bg-input py-1 shadow-lg">
          {!shown.length && <li role="presentation" className="px-4 py-2 text-sm font-semibold text-ink-secondary">{emptyText}</li>}
          {shown.map((o, i) => (
            <li key={o.value} role="presentation">
              {o.group && o.group !== shown[i - 1]?.group && <p className="px-4 pb-1 pt-2 text-xs font-black uppercase text-ink-secondary">{o.group}</p>}
              <div id={`${uid}-o${o.value}`} role="option" aria-selected={false} onMouseEnter={() => setHi(i)} onMouseDown={(e) => e.preventDefault()} onClick={() => add(o)}
                className={`min-h-11 cursor-pointer px-4 py-2 font-semibold text-ink ${i === active ? 'bg-subtle' : ''}`}>
                {o.label}
              </div>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}
