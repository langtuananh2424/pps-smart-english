import { pickOptions } from './layout/controls'
import type { Answer, GroupLayout, Id, Question } from './types'
import { phoneIpa, toIpa } from '../pronunciation/ipa'

const same = (a: Id, b: Id) => String(a) === String(b)

// D-154: chữ hiển thị của đáp án (học viên hoặc đáp án đúng) các kiểu mới; undefined = không phải kiểu mới.
export function describeNewType(q: Question, a: Answer, layout?: GroupLayout | null): string | null | undefined {
  switch (q.type) {
    case 'ORDER': {
      if (Array.isArray(a.accepted)) return (a.accepted as string[]).join(' / ') || null // đáp án đúng
      const units = (q.payload?.units ?? []) as { id: Id; text: string }[]
      return ((a.order ?? []) as Id[]).map((id) => units.find((u) => same(u.id, id))?.text ?? '').join(q.payload?.join === 'NONE' ? '' : ' ') || null
    }
    case 'MATCH':
      return describeMatch(q, a, layout)
    case 'GAP_FILL':
      return describeGapFill(q, a, layout)
    case 'PRONOUNCE_WORD':
      return describePronounce(a)
    default:
      return undefined
  }
}

// Mỗi chỗ trống có thể là chữ học viên gõ, id lựa chọn (SELECT/BANK) hoặc đáp án đúng ({accepted} / {option}); id luôn đổi thành chữ.
function gapText(g: { mode?: string; options?: { id: string; text: string }[] } | undefined, v: unknown, q: Question, layout?: GroupLayout | null): string {
  const lookup = (id: string) => {
    const opts = g?.mode === 'SELECT' ? (g.options ?? (q.payload?.options as { id: string; text: string }[] | undefined) ?? []) : g?.mode === 'BANK' ? ((q.payload?.bank?.words as { id: string; text: string }[] | undefined) ?? pickOptions(layout)) : []
    return opts.find((o) => same(o.id, id))?.text ?? id
  }
  if (typeof v === 'string') return g?.mode === 'TYPE' || !g ? v : lookup(v)
  const o = (v ?? {}) as { accepted?: string[]; option?: string }
  if (Array.isArray(o.accepted)) return o.accepted.join(' / ')
  return typeof o.option === 'string' ? lookup(o.option) : ''
}

function describeGapFill(q: Question, a: Answer, layout?: GroupLayout | null): string | null {
  if (typeof q.payload?.slot === 'string') {
    const g = { mode: q.payload.mode as string, options: q.payload.options as { id: string; text: string }[] | undefined }
    return gapText(g, a.value ?? a, q, layout) || null
  }
  const gaps = (q.payload?.gaps ?? []) as { id: string; mode?: string; options?: { id: string; text: string }[] }[]
  const entries = Object.entries((a.gaps ?? {}) as Record<string, unknown>)
  const single = gaps.length === 1 && !q.payload?.text
  const out = entries
    .map(([id, v]) => [id, gapText(gaps.find((g) => g.id === id), v, q, layout)] as const)
    .filter(([, t]) => t)
    .map(([id, t]) => (single ? t : `${id}: ${t}`))
  return out.length ? out.join('; ') : null
}

// D-202: Cách A ({matches}) đổi id thành chữ qua payload; Cách B ({value}) qua bố cục nhóm.
function describeMatch(q: Question, a: Answer, layout?: GroupLayout | null): string | null {
  if (q.payload?.item !== undefined) {
    const id = a.value ?? a.option // {value} của học viên, {option} của đáp án đúng
    return typeof id === 'string' ? (pickOptions(layout).find((o) => o.id === id)?.text ?? id) : null
  }
  const items = (q.payload?.items ?? []) as { id: Id; text: string }[]
  const options = (q.payload?.options ?? []) as { id: Id; text: string }[]
  const opt = (id: Id) => {
    const i = options.findIndex((x) => String(x.id) === String(id))
    return i < 0 ? String(id) : `${String.fromCharCode(65 + i)}. ${options[i].text}`
  }
  return (
    Object.entries((a.matches ?? {}) as Record<string, Id>)
      .map(([i, o]) => `${items.find((x) => String(x.id) === i)?.text ?? i} → ${opt(o)}`)
      .join('; ') || null
  )
}

// D-240: đáp án đúng là chuỗi âm chuẩn {phones, stressedPhones}, hiện bằng IPA (D-241); bài làm là điểm cả từ kèm các âm máy nghe
// thành âm khác.
function describePronounce(a: Answer): string | null {
  if (typeof a.phones === 'string') return `/${toIpa(a.phones, typeof a.stressedPhones === 'string' ? a.stressedPhones : null) ?? a.phones}/`
  if (typeof a.score !== 'number') return null
  const misheard = (Array.isArray(a.phones) ? (a.phones as unknown[]) : [])
    .filter((p): p is { phone: string; heardAs: string } => !!p && typeof p === 'object' && typeof (p as { heardAs?: unknown }).heardAs === 'string' && typeof (p as { phone?: unknown }).phone === 'string')
    .map((p) => `${phoneIpa(p.phone)} thành ${phoneIpa(p.heardAs)}`)
  return `${a.score}/100${misheard.length ? ` · nghe nhầm ${misheard.join(', ')}` : ''}`
}
