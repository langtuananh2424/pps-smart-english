import { useLayoutEffect, useRef, type KeyboardEvent } from 'react'
import { slidePop } from '../motionFx'
import { useSfx } from '../sfx'
import type { Answer, Id, QuestionProps } from '../types'
import { answerResultRing, panel, panelTitle } from './ui'

type Unit = { id: Id; text: string }
const orderOf = (v: Answer | undefined) => (v?.order ?? []) as Id[]
export const orderAnswered = (v: Answer | undefined) => orderOf(v).length > 0

const chip = 'inline-flex min-h-11 items-center rounded-[12px] px-4 py-2 text-[15px] font-bold text-ink motion-safe:transition-[transform,colors,opacity] motion-safe:active:scale-95 disabled:opacity-60'
const tile = 'grid size-12 place-items-center rounded-md text-xl font-black uppercase text-ink motion-safe:transition-[transform,colors] motion-safe:active:scale-95 disabled:opacity-60'

// D-202: ORDER theo payload.join: SPACE xếp khối từ thành câu (Figma 10.10), NONE xếp chữ cái thành từ (Figma 10.11).
export function Order(props: QuestionProps) {
  return props.question.payload?.join === 'NONE' ? <OrderLetters {...props} /> : <OrderWords {...props} />
}

// Dùng chung hai kiểu: danh sách khối, thứ tự đã xếp, phát hiệu ứng khi thêm khối.
function useOrder({ question, value, onChange }: QuestionProps) {
  const sfx = useSfx()
  const units = (question.payload?.units ?? []) as Unit[]
  const order = orderOf(value)
  const slotRefs = useRef<(HTMLButtonElement | null)[]>([])
  const prevLen = useRef(order.length)
  useLayoutEffect(() => {
    if (order.length > prevLen.current) slidePop(slotRefs.current[order.length - 1], 8)
    prevLen.current = order.length
  }, [order.length])
  const textOf = (id: Id) => units.find((u) => String(u.id) === String(id))?.text ?? ''
  const emit = (o: Id[]) => {
    sfx('pop')
    onChange(o.length ? { order: o } : undefined)
  }
  return { units, order, slotRefs, textOf, emit }
}

// Vùng ghép câu (hàng ngang, không số/chữ "Ô trống") và Kho khối giữ chỗ cố định để card không đổi chiều cao.
function OrderWords(props: QuestionProps) {
  const { units, order, slotRefs, textOf, emit } = useOrder(props)
  const { disabled } = props
  const placed = new Set(order.map(String))
  return (
    <div className="flex flex-col gap-4">
      <section aria-label="Vùng ghép câu" className={panel}>
        <h3 className="text-[19px] font-black text-ink">Vùng ghép câu</h3>
        <div className="flex min-h-[72px] flex-wrap items-center gap-2.5 rounded-[14px] border-2 border-dashed border-line-dashed bg-page p-3">
          {order.length === 0 ? (
            <p className="text-sm font-semibold text-ink-muted">Chạm các khối bên dưới để ghép thành câu.</p>
          ) : (
            order.map((id, i) => (
              <button
                key={`${id}-${i}`}
                ref={(el) => { slotRefs.current[i] = el }}
                type="button"
                disabled={disabled}
                aria-label={`Bỏ khối ${textOf(id)}`}
                onClick={() => emit(order.filter((_, j) => j !== i))}
                className={`${chip} border-[1.5px] border-brand bg-brand-soft shadow-sm ${answerResultRing}`}
              >
                {textOf(id)}
              </button>
            ))
          )}
        </div>
        <p className="text-sm text-ink-secondary">Chạm khối đã đặt để trả về kho.</p>
      </section>
      <section aria-label="Kho khối" className={panel}>
        <h3 className={panelTitle}>Kho khối</h3>
        <div className="flex flex-wrap gap-2.5">
          {units.map((u) => {
            const used = placed.has(String(u.id))
            return (
              <button
                key={u.id}
                type="button"
                disabled={disabled || used}
                aria-hidden={used || undefined}
                onClick={() => emit([...order, u.id])}
                className={`${chip} ${used ? 'border-[1.5px] border-dashed border-line bg-muted/60 text-transparent shadow-none !opacity-45 select-none' : 'border-[1.5px] border-line bg-surface shadow-sm hover:border-brand'}`}
              >
                {u.text}
              </button>
            )
          })}
        </div>
      </section>
    </div>
  )
}

// Chạm chữ ở kho để xếp vào vùng ghép, chạm chữ đã xếp (ở vùng hoặc ở kho) để gỡ. Phím Backspace gỡ chữ cuối.
function OrderLetters(props: QuestionProps) {
  const { units, order, slotRefs, textOf, emit } = useOrder(props)
  const { disabled } = props
  const toggle = (id: Id) => emit(order.some((x) => String(x) === String(id)) ? order.filter((x) => String(x) !== String(id)) : [...order, id])
  const onKey = (e: KeyboardEvent) => {
    if (e.key === 'Backspace' && !disabled && order.length) emit(order.slice(0, -1))
  }
  return (
    <div className="flex flex-col gap-4" onKeyDown={onKey}>
      <section aria-label="Vùng ghép chữ" className={panel}>
        <h3 className={panelTitle}>Từ của bạn</h3>
        <ol className="flex flex-wrap gap-2">
          {units.map((_, i) => (
            <li key={i}>
              {order[i] != null ? (
                <button ref={(el) => { slotRefs.current[i] = el }} type="button" disabled={disabled} aria-label={`Bỏ chữ ${textOf(order[i])} ở vị trí ${i + 1}`} onClick={() => toggle(order[i])} className={`${tile} bg-brand-soft ${answerResultRing}`}>{textOf(order[i])}</button>
              ) : (
                <span aria-label={`Ô trống ${i + 1}`} className={`${tile} border-2 border-dashed border-line-input bg-muted/60`} />
              )}
            </li>
          ))}
        </ol>
      </section>
      <section aria-label="Kho chữ" className={panel}>
        <h3 className={panelTitle}>Kho chữ</h3>
        <div className="flex flex-wrap gap-2">
          {units.map((u) => {
            const used = order.some((x) => String(x) === String(u.id))
            return (
              <button key={u.id} type="button" disabled={disabled} aria-pressed={used} aria-label={`Chữ ${u.text}`} onClick={() => toggle(u.id)} className={`${tile} ${used ? 'bg-muted opacity-50' : 'bg-brand-soft'}`}>{u.text}</button>
            )
          })}
        </div>
        <p className="text-sm text-ink-secondary">Chạm chữ để xếp, chạm lại để gỡ.</p>
      </section>
    </div>
  )
}
