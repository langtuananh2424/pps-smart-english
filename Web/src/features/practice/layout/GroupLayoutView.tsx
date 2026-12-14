import { useState, type ReactNode } from 'react'
import { popBounce } from '../motionFx'
import { panel, panelTitle } from '../questions/ui'
import { useSfx } from '../sfx'
import type { Answer, Answers, GroupLayout } from '../types'
import { slotMode } from '../questions/GapFill'
import { SlotCell, slotOf, type LayoutItem } from './controls'
import { ImageStage } from './ImageStage'
import { HtmlWithSlots, SlotText, slotsIn } from './slots'

type Inline = Exclude<GroupLayout, { kind: 'OPTIONS' | 'MAP' }>
export const isInlineLayout = (l?: GroupLayout | null): l is Inline => !!l && l.kind !== 'OPTIONS' && l.kind !== 'MAP'

interface Props {
  layout: Inline
  items: LayoutItem[]
  answers: Answers
  onChange: (questionId: number, v: Answer | undefined) => void
  onFocus?: (questionId: number) => void
  anchor?: (questionId: number) => string
}

const html = 'break-words text-base leading-8 text-ink [&_img]:h-auto [&_img]:max-w-full [&_p]:my-1 [&_ul]:list-disc [&_ul]:pl-5'

// Slot có trong bố cục (để câu không có chỗ vẫn được hiện ở cuối, không bị mất).
function layoutSlots(l: Inline): string[] {
  switch (l.kind) {
    case 'TEXT': return slotsIn(l.html)
    case 'NOTE': return l.lines.flatMap((x) => slotsIn(x.html))
    case 'TABLE': return [...l.header, ...l.rows.flat()].flatMap(slotsIn)
    case 'FLOW': return l.steps.flatMap(slotsIn)
    case 'FORM': return l.rows.flatMap((r) => (r.slot ? [r.slot] : []))
    case 'DIAGRAM': return l.points.map((p) => p.slot)
  }
}

// D-154: dựng bảng, ghi chú, sơ đồ khối, phiếu, đoạn tóm tắt, sơ đồ có ô nhập đặt đúng chỗ {slot}; mỗi ô gắn một câu qua payload.slot.
export function GroupLayoutView({ layout, items, ...rest }: Props) {
  const sfx = useSfx()
  const [selectedId, setSelectedId] = useState<number | null>(null)
  // Hộp từ chỉ phục vụ các câu có mode BANK; câu gõ chữ hay chọn danh sách cùng nhóm không dùng.
  const bankItems = items.filter((i) => slotMode(i.question) === 'BANK')
  const bank = layout.kind === 'TEXT' ? layout.bank : undefined
  const filled = (i: LayoutItem) => !!rest.answers[i.question.id]?.value
  const firstEmpty = bankItems.find((i) => !i.disabled && !filled(i))?.question.id ?? bankItems.find((i) => !i.disabled)?.question.id
  const activeId = selectedId && bankItems.some((i) => i.question.id === selectedId && !i.disabled) ? selectedId : firstEmpty
  const usedWords = new Set(bankItems.map((i) => rest.answers[i.question.id]?.value as string | undefined).filter((w): w is string => !!w))

  const pickWord = (wordId: string) => {
    if (activeId == null) return
    sfx('pop')
    rest.onChange(activeId, { value: wordId })
    rest.onFocus?.(activeId)
    const nextEmpty = bankItems.find((i) => i.question.id !== activeId && !i.disabled && !filled(i))?.question.id
    setSelectedId(nextEmpty ?? null)
  }

  const bySlot = new Map(items.map((i) => [slotOf(i.question), i]))
  const cell = (slot: string): ReactNode => {
    const item = bySlot.get(slot)
    return item ? (
      <SlotCell
        item={item}
        layout={layout}
        answers={rest.answers}
        onChange={rest.onChange}
        onFocus={rest.onFocus}
        anchor={rest.anchor}
        activeSlot={!item.disabled && !filled(item) && activeId === item.question.id}
        onSelectSlot={(id) => setSelectedId(id)}
      />
    ) : null
  }
  const placed = new Set(layoutSlots(layout))
  const orphans = layout.kind === 'DIAGRAM' ? [] : items.filter((i) => !placed.has(slotOf(i.question)))
  const max = [...new Set(items.map((i) => i.question.payload?.maxWords as number | undefined))]
  const title = 'title' in layout ? layout.title : undefined
  const maxBadge = max.length === 1 && max[0] != null
    ? <span className="rounded-full bg-subtle px-3 py-1 text-xs font-extrabold text-brand-ink">Tối đa {max[0]} từ cho mỗi chỗ trống.</span>
    : null
  return (
    <section aria-label={title ?? 'Bố cục câu hỏi'} className={panel}>
      {(title || maxBadge) && (
        <div className="flex flex-wrap items-center justify-between gap-2">
          {title && <h3 className={panelTitle}>{title}</h3>}
          {maxBadge}
        </div>
      )}
      {bank && bankItems.length > 0 && (
        <WordBox
          words={bank.words}
          used={usedWords}
          allowReuse={bank.reuse}
          disabled={items.every((i) => i.disabled)}
          onPick={pickWord}
        />
      )}
      <Body layout={layout} cell={cell} items={items} />
      {orphans.length > 0 && <div className="flex flex-col gap-2">{orphans.map((i) => <div key={i.question.id}><SlotCell item={i} layout={layout} {...rest} /></div>)}</div>}
    </section>
  )
}

function WordBox({ words, used, allowReuse, disabled, onPick }: {
  words: { id: string; text: string }[]; used: Set<string>; allowReuse?: boolean; disabled: boolean; onPick: (id: string) => void
}) {
  return (
    <ul aria-label="Hộp từ" className="flex flex-wrap gap-2 rounded-md bg-muted p-2.5">
      {words.map((w) => {
        const locked = allowReuse === false && used.has(w.id)
        return (
          <li key={w.id}>
            <button
              type="button"
              disabled={disabled || locked}
              onClick={(e) => { popBounce(e.currentTarget); onPick(w.id) }}
              className={`inline-flex min-h-9 items-center rounded-[10px] border-[1.5px] px-3.5 py-1 text-[15px] font-bold text-ink motion-safe:transition-[transform,colors,opacity] motion-safe:active:scale-95 ${
                locked ? 'border-dashed border-line bg-muted/60 text-transparent shadow-none !opacity-45 select-none' : 'border-line bg-surface shadow-sm hover:border-brand'
              }`}
            >
              {w.text}
            </button>
          </li>
        )
      })}
    </ul>
  )
}

function Body({ layout, cell, items }: { layout: Inline; cell: (slot: string) => ReactNode; items: LayoutItem[] }) {
  switch (layout.kind) {
    case 'TEXT':
      return <HtmlWithSlots html={layout.html} className={html} cell={cell} />
    case 'NOTE':
      return <ul className="flex flex-col gap-1">{layout.lines.map((l, i) => <li key={i}><HtmlWithSlots html={l.html} className={html} cell={cell} /></li>)}</ul>
    case 'TABLE':
      return (
        <div className="overflow-x-auto md:overflow-visible rounded-[12px] border border-line bg-surface">
          <table className="w-full border-separate border-spacing-0 text-left text-base text-ink">
            <thead className="bg-subtle text-sm font-extrabold text-ink">
              <tr>{layout.header.map((h, i) => <th key={i} scope="col" className="border-b border-r border-line px-4 py-3 first:rounded-tl-[11px] last:rounded-tr-[11px] last:border-r-0"><SlotText text={h} cell={cell} /></th>)}</tr>
            </thead>
            <tbody>
              {layout.rows.map((row, r) => (
                <tr key={r} className="even:bg-page">{row.map((c, i) => <td key={i} className={`border-r border-line px-4 py-3 align-middle font-semibold last:border-r-0 ${r > 0 ? 'border-t border-line' : ''}`}><SlotText text={c} cell={cell} /></td>)}</tr>
              ))}
            </tbody>
          </table>
        </div>
      )
    case 'FLOW':
      return (
        <ol className="flex flex-col items-stretch gap-1">
          {layout.steps.map((s, i) => (
            <li key={i} className="flex flex-col items-center gap-1">
              <p className="w-full rounded-md border-[1.5px] border-line-brand bg-surface px-3 py-2 text-base font-semibold leading-8 text-ink"><SlotText text={s} cell={cell} /></p>
              {i < layout.steps.length - 1 && <span aria-hidden className="font-black text-brand-strong">↓</span>}
            </li>
          ))}
        </ol>
      )
    case 'FORM':
      return (
        <dl className="grid grid-cols-[minmax(0,2fr)_minmax(0,3fr)] items-center gap-x-3 gap-y-2">
          {layout.rows.map((r, i) => (
            <div key={i} className="contents">
              <dt className="text-base font-extrabold text-ink-secondary">{r.label}</dt>
              <dd className="text-base font-semibold text-ink">{r.slot ? cell(r.slot) : r.value}</dd>
            </div>
          ))}
        </dl>
      )
    case 'DIAGRAM':
      return (
        <div className="flex flex-col gap-3">
          <ImageStage image={layout.image} alt={layout.title ?? 'Sơ đồ'} markers={layout.points.flatMap((p) => { const it = items.find((i) => slotOf(i.question) === p.slot); return it ? [{ key: p.slot, label: String(it.n), x: p.x, y: p.y }] : [] })} />
          <ul className="flex flex-col gap-2">
            {items.map((i) => (
              <li key={i.question.id} className="flex flex-wrap items-center gap-2 text-base font-semibold text-ink">
                {cell(slotOf(i.question))}
                {typeof i.question.payload?.description === 'string' && <span>{i.question.payload.description}</span>}
              </li>
            ))}
          </ul>
        </div>
      )
  }
}
