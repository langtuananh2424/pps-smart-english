import { useLayoutEffect, useRef, useState } from 'react'
import { useGrammarElements } from '../elements'
import { popBounce, slidePop } from '../motionFx'
import { useSfx } from '../sfx'
import type { Answer, QuestionProps } from '../types'
import { answerResultRing, panel, panelTitle, token } from './ui'

export interface Span { start: number; end: number; element: string }
export const spansOf = (v: Answer | null | undefined) => (v?.spans ?? []) as Span[]
export const identifyAnswered = (v: Answer | undefined) => spansOf(v).length > 0
export const spanText = (tokens: string[], s: { start: number; end: number }) => tokens.slice(s.start, s.end + 1).join(' ')

const isPunctuation = (t: string) => /^[.,!?;:…]+$/.test(t)

// Dòng từ với gạch chân màu theo nhãn; hỗ trợ preview dải từ khi rê chuột hoặc kéo quét.
export function SpanTokens({ tokens, spans, selected, preview, onPick, onHover, onDragStart, onDragEnd, disabled, size = 'h-11' }: {
  tokens: string[]; spans: Span[]; selected?: (i: number) => boolean; preview?: (i: number) => boolean
  onPick?: (i: number) => void; onHover?: (i: number | null) => void; onDragStart?: (i: number) => void; onDragEnd?: (i: number) => void
  disabled?: boolean; size?: string
}) {
  const { color: elementColor } = useGrammarElements()
  return (
    <div role="group" aria-label="Các từ trong câu" onMouseLeave={() => onHover?.(null)} className="flex flex-wrap items-center gap-1">
      {tokens.map((t, i) => {
        if (onPick && isPunctuation(t)) {
          return <span key={i} aria-hidden="true" className="px-0.5 text-lg font-bold text-ink">{t}</span>
        }
        const marks = spans.filter((s) => i >= s.start && i <= s.end)
        const isSelected = !!selected?.(i)
        const isPreview = !isSelected && !!preview?.(i)
        const cls = `${token(isSelected || (!onPick && marks.length > 0))} ${isPreview ? 'bg-brand-soft focus-halo' : ''} ${size} flex min-w-11 flex-col items-center justify-center gap-0.5 ${marks.length ? answerResultRing : ''}`
        const inner = (
          <>
            {t}
            {marks.map((m, k) => <span key={k} aria-hidden="true" className="h-0.5 w-full rounded-[1px]" style={{ background: elementColor(m.element) }} />)}
          </>
        )
        return onPick ? (
          <button
            key={i}
            type="button"
            disabled={disabled}
            aria-pressed={isSelected}
            onClick={() => onPick(i)}
            onMouseEnter={() => onHover?.(i)}
            onPointerDown={() => onDragStart?.(i)}
            onPointerUp={() => onDragEnd?.(i)}
            className={cls}
          >
            {inner}
          </button>
        ) : (
          <span key={i} className={cls}>{inner}</span>
        )
      })}
    </div>
  )
}

// Chạm từ đầu rồi từ cuối để chọn cụm (chạm một từ hai lần = cụm một từ), rồi chọn nhãn yếu tố; payload.select = WORD thì chạm một từ là chọn luôn.
export function Identify({ question, value, onChange, disabled }: QuestionProps) {
  const sfx = useSfx()
  const { list: grammarElements, name: elementName, color: elementColor } = useGrammarElements()
  const tokens = question.payload.tokens as string[]
  const spanCount = question.payload.spanCount as number | undefined
  const wordOnly = question.payload.select === 'WORD'
  const spans = spansOf(value)
  const spanRefs = useRef<(HTMLLIElement | null)[]>([])
  const prevLen = useRef(spans.length)
  useLayoutEffect(() => {
    if (spans.length > prevLen.current) slidePop(spanRefs.current[spans.length - 1], 8)
    prevLen.current = spans.length
  }, [spans.length])
  const [anchor, setAnchor] = useState<number | null>(null)
  const [hover, setHover] = useState<number | null>(null)
  const [range, setRange] = useState<[number, number] | null>(null)
  const dragStart = useRef<number | null>(null)
  const justDragged = useRef(false)
  const emit = (s: Span[]) => {
    sfx('pop')
    onChange(s.length ? { spans: s } : undefined)
  }

  const click = (i: number) => {
    if (justDragged.current) {
      justDragged.current = false
      return
    }
    sfx('pop')
    if (wordOnly) {
      setRange([i, i])
      setAnchor(null)
      setHover(null)
    } else if (anchor == null || range) {
      setAnchor(i)
      setHover(i)
      setRange(null)
    } else {
      setRange([Math.min(anchor, i), Math.max(anchor, i)])
      setAnchor(null)
      setHover(null)
    }
  }
  const onDragStart = (i: number) => {
    dragStart.current = i
  }
  const onDragEnd = (i: number) => {
    const start = dragStart.current
    dragStart.current = null
    if (start != null && i !== start) {
      justDragged.current = true
      sfx('pop')
      setRange([Math.min(start, i), Math.max(start, i)])
      setAnchor(null)
      setHover(null)
    }
  }
  const selected = (i: number) => (range ? i >= range[0] && i <= range[1] : i === anchor)
  const preview = (i: number) => {
    if (anchor == null || hover == null || range) return false
    const [lo, hi] = [Math.min(anchor, hover), Math.max(anchor, hover)]
    return i >= lo && i <= hi
  }
  const assign = (element: string) => {
    if (!range) return
    emit([...spans, { start: range[0], end: range[1], element }])
    setRange(null)
  }
  return (
    <div className="flex flex-col gap-4">
      <section aria-label="Câu cần gắn nhãn" className={panel}>
        <SpanTokens tokens={tokens} spans={spans} selected={selected} preview={preview} onPick={click} onHover={setHover} onDragStart={wordOnly ? undefined : onDragStart} onDragEnd={wordOnly ? undefined : onDragEnd} disabled={disabled} />
        <p className="text-sm font-bold text-ink-secondary">
          {range
            ? `Bước 2: Chọn nhãn bên dưới cho cụm “${spanText(tokens, { start: range[0], end: range[1] })}”.`
            : anchor != null
              ? `Đang chọn từ đầu “${tokens[anchor]}” — rê & chạm từ cuối để bao cả cụm (chạm lại “${tokens[anchor]}” nếu chỉ chọn 1 từ).`
              : wordOnly
                ? `Bước 1: ${spanCount != null ? `Tìm ${spanCount} từ — chạm` : 'Chạm'} vào từ cần chọn.`
                : spanCount != null
                  ? `Bước 1: Tìm ${spanCount} cụm — chạm từ đầu rồi chạm từ cuối (hoặc kéo qua cụm từ).`
                  : 'Bước 1: Chạm từ đầu rồi chạm từ cuối (hoặc kéo qua cụm từ).'}
        </p>
      </section>
      <section aria-label="Gắn nhãn cho cụm" className={panel}>
        <h3 className="text-lg font-black text-ink">Gắn nhãn cho cụm</h3>
        <div className="flex flex-wrap gap-2">
          {grammarElements.map((e) => (
            <button
              key={e.code}
              type="button"
              disabled={disabled || !range}
              onClick={(ev) => { popBounce(ev.currentTarget); assign(e.code) }}
              style={{ color: e.colorHex ?? elementColor(e.code) }}
              className="min-h-12 rounded-full md:min-h-10 border border-line bg-surface px-4 text-[13px] font-bold shadow-sm hover:border-brand hover:bg-brand-soft disabled:border-transparent disabled:bg-muted disabled:opacity-45 disabled:shadow-none motion-safe:transition-[transform,opacity,colors] motion-safe:active:scale-95"
            >
              {e.name}
            </button>
          ))}
        </div>
      </section>
      <section aria-label="Các cụm đã chọn" className={panel}>
        <h3 className={panelTitle}>Cụm đã chọn</h3>
        {spans.length === 0 ? (
          <p className="text-sm text-ink-secondary">Chưa có cụm nào.</p>
        ) : (
          <ul className="flex flex-col gap-2">
            {spans.map((s, i) => (
              <li key={i} ref={(el) => { spanRefs.current[i] = el }} className={`flex items-center justify-between gap-2 rounded-[12px] bg-muted px-3 py-2 text-[15px] font-bold text-ink ${answerResultRing}`}>
                <span>{spanText(tokens, s)} → {elementName(s.element)}</span>
                <button type="button" disabled={disabled} aria-label={`Xóa cụm ${spanText(tokens, s)}`} onClick={() => emit(spans.filter((_, j) => j !== i))} className="min-h-12 shrink-0 rounded-full md:min-h-9 px-3 text-[13px] font-bold text-danger-fg hover:bg-danger-bg">
                  Xóa
                </button>
              </li>
            ))}
          </ul>
        )}
      </section>
    </div>
  )
}
