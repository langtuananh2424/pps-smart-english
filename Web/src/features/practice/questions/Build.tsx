import { useLayoutEffect, useRef } from 'react'
import { slidePop } from '../motionFx'
import { useSfx } from '../sfx'
import type { Answer, Id, QuestionProps } from '../types'
import { answerResultRing, panel, panelTitle } from './ui'

const orderOf = (v: Answer | undefined) => (v?.order ?? []) as Id[]
export const buildAnswered = (v: Answer | undefined) => orderOf(v).length > 0

const chip = 'inline-flex min-h-11 items-center rounded-[12px] px-4 py-2 text-[15px] font-bold text-ink motion-safe:transition-[transform,colors,opacity] motion-safe:active:scale-95 disabled:opacity-60'

// Vùng ghép câu (hàng ngang, không số/chữ "Ô trống") và Kho khối giữ chỗ cố định để card không đổi chiều cao.
export function Build({ question, value, onChange, disabled }: QuestionProps) {
  const sfx = useSfx()
  const blocks = question.payload.blocks as { id: Id; text: string }[]
  const order = orderOf(value)
  const slotRefs = useRef<(HTMLButtonElement | null)[]>([])
  const prevLen = useRef(order.length)
  useLayoutEffect(() => {
    if (order.length > prevLen.current) slidePop(slotRefs.current[order.length - 1], 8)
    prevLen.current = order.length
  }, [order.length])
  const textOf = (id: Id) => blocks.find((b) => String(b.id) === String(id))?.text
  const emit = (o: Id[]) => {
    sfx('pop')
    onChange(o.length ? { order: o } : undefined)
  }
  const placed = new Set(order.map(String))
  return (
    <div className="flex flex-col gap-4">
      <section aria-label="Vùng ghép câu" className={panel}>
        <h3 className="text-[19px] font-black text-ink">Vùng ghép câu</h3>
        <div className="flex min-h-[72px] flex-wrap items-center gap-2.5 rounded-[14px] border-2 border-dashed border-line-dashed bg-subtle/40 p-3">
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
          {blocks.map((b) => {
            const used = placed.has(String(b.id))
            return (
              <button
                key={b.id}
                type="button"
                disabled={disabled || used}
                aria-hidden={used || undefined}
                onClick={() => emit([...order, b.id])}
                className={`${chip} ${used ? 'border-[1.5px] border-dashed border-line bg-muted/60 text-transparent shadow-none !opacity-45 select-none' : 'border-[1.5px] border-line bg-surface shadow-sm hover:border-brand'}`}
              >
                {b.text}
              </button>
            )
          })}
        </div>
      </section>
    </div>
  )
}
