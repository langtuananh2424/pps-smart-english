import { describeNewType } from './describeNew'
import { tfLabel } from './questions/TrueFalse'
import type { Answer, GroupLayout, Id, Question } from './types'

const same = (a: Id, b: Id) => String(a) === String(b)
type Block = { id: Id; text: string }

// Đổi đáp án (của học viên hoặc đáp án đúng) thành chữ để hiện ở màn kết quả; null = không có gì để hiện.
export function describeAnswer(q: Question, a: Answer | null | undefined, elementName: (code: string) => string = (c) => c, layout?: GroupLayout | null): string | null {
  if (!a) return null
  const added = describeNewType(q, a, layout)
  if (added !== undefined) return added
  const p = q.payload ?? {}
  switch (q.type) {
    case 'CHOICE_ONE': {
      const c = q.choices?.find((x) => x.id === a.choiceId)
      return c ? `${c.label}. ${c.content}` : null
    }
    case 'GRAMMAR_IDENTIFY': {
      const tokens = (p.tokens ?? []) as string[]
      return ((a.spans ?? []) as { start: number; end: number; element: string }[])
        .map((s) => `${tokens.slice(s.start, s.end + 1).join(' ')} (${elementName(s.element)})`)
        .join('; ')
    }
    case 'GRAMMAR_SPOT_FIX': {
      const tokens = (p.tokens ?? []) as string[]
      const fix = a.corrections ? (a.corrections as string[]).join(' / ') : a.correction
      return `${tokens[a.position as number] ?? '?'} → ${fix ?? ''}`
    }
    case 'GRAMMAR_BUILD': {
      const blocks = (p.blocks ?? []) as Block[]
      return ((a.order ?? []) as Id[]).map((id) => blocks.find((b) => same(b.id, id))?.text ?? id).join(' ')
    }
    case 'CHOICE_MANY':
      if (!Array.isArray(a.choiceIds)) return null
      return (
        a.choiceIds
          .map((id) => q.choices?.find((x) => x.id === id))
          .filter((c) => c)
          .map((c) => `${c!.label}. ${c!.content}`)
          .join('; ') || null
      )
    case 'TRUE_FALSE': {
      const v = a.value
      return typeof v === 'string' ? tfLabel(v) : null
    }
    default:
      return typeof a.text === 'string' ? a.text : null
  }
}
