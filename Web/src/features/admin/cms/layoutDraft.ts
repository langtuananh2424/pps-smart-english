import { skillLabel } from '../../exercises/practiceSets/skills'
import type { LayoutBody, LayoutItem, TopicLayout } from './api'

// Bản nháp bố cục trong trình duyệt: sửa tự do, bấm Lưu mới gửi một lần (PUT). Mọi hàm thuần, không đổi đối số.
export interface DraftSection {
  key: string // khóa ổn định cho React; phần mới chưa có id
  id: number | null
  title: string
  skill: string | null
  items: LayoutItem[]
}
export interface Draft {
  sections: DraftSection[]
  unsectioned: LayoutItem[]
  seq: number // bộ đếm khóa cho phần mới
}

export const TITLE_MAX = 200
export const itemKey = (i: LayoutItem) => `${i.kind}:${i.id}`
const same = (a: LayoutItem, b: LayoutItem) => a.kind === b.kind && a.id === b.id

export const fromLayout = (l?: TopicLayout): Draft => ({
  sections: (l?.sections ?? []).map((s) => ({ key: `s${s.id}`, id: s.id, title: s.title, skill: s.skill, items: [...s.items] })),
  unsectioned: [...(l?.unsectioned ?? [])],
  seq: 0,
})

// Thân PUT: cắt khoảng trắng tên phần, giữ nguyên thứ tự.
export const toBody = (d: Draft, version: number): LayoutBody => ({
  version,
  sections: d.sections.map((s) => ({ id: s.id, title: s.title.trim(), skill: s.skill, items: s.items })),
  unsectioned: d.unsectioned,
})

export const isDirty = (d: Draft, l?: TopicLayout) => JSON.stringify(toBody(d, 0)) !== JSON.stringify(toBody(fromLayout(l), 0))

// Phần nào có tên trống hoặc quá dài (khóa phần → thông báo).
export function titleErrors(d: Draft): Record<string, string> {
  const out: Record<string, string> = {}
  for (const s of d.sections) {
    const t = s.title.trim()
    if (!t) out[s.key] = 'Nhập tên phần.'
    else if (t.length > TITLE_MAX) out[s.key] = `Tên phần tối đa ${TITLE_MAX} ký tự.`
  }
  return out
}

export function addSection(d: Draft, title = '', skill: string | null = null): Draft {
  return { ...d, seq: d.seq + 1, sections: [...d.sections, { key: `n${d.seq}`, id: null, title, skill, items: [] }] }
}

export type Template = 'FULL' | 'BOOK' | 'SKILL'
const FULL_SKILLS = ['VOCABULARY', 'GRAMMAR', 'LISTENING', 'READING', 'WRITING', 'SPEAKING']

// Mẫu chỉ điền bản nháp: mục đang có dồn về "Chưa xếp phần", người soạn tự chuyển vào từng phần.
export function applyTemplate(d: Draft, t: Template, skill = 'LISTENING'): Draft {
  const specs: [string, string | null][] =
    t === 'FULL'
      ? FULL_SKILLS.map((k) => [skillLabel(k), k])
      : t === 'BOOK'
        ? [1, 2, 3, 4].map((n) => [`Lesson ${n}`, null])
        : [...new Set(['VOCABULARY', skill])].map((k) => [skillLabel(k), k])
  const base: Draft = { sections: [], unsectioned: [...d.sections.flatMap((s) => s.items), ...d.unsectioned], seq: d.seq }
  return specs.reduce((acc, [title, k]) => addSection(acc, title, k), base)
}

export const updateSection = (d: Draft, key: string, patch: Partial<Pick<DraftSection, 'title' | 'skill'>>): Draft => ({
  ...d,
  sections: d.sections.map((s) => (s.key === key ? { ...s, ...patch } : s)),
})

// Chỉ xóa được phần đã trống: không để mục rơi mất âm thầm.
export const removeSection = (d: Draft, key: string): Draft =>
  d.sections.find((s) => s.key === key)?.items.length ? d : { ...d, sections: d.sections.filter((s) => s.key !== key) }

function swap<T>(arr: T[], i: number, dir: -1 | 1): T[] {
  const j = i + dir
  if (i < 0 || j < 0 || j >= arr.length) return arr
  const out = [...arr]
  ;[out[i], out[j]] = [out[j], out[i]]
  return out
}

export function shiftSection(d: Draft, key: string, dir: -1 | 1): Draft {
  return { ...d, sections: swap(d.sections, d.sections.findIndex((s) => s.key === key), dir) }
}

// Nơi chứa mục: khóa phần, hoặc null = Chưa xếp phần.
export const locate = (d: Draft, item: LayoutItem): string | null => d.sections.find((s) => s.items.some((x) => same(x, item)))?.key ?? null

export function shiftItem(d: Draft, item: LayoutItem, dir: -1 | 1): Draft {
  const at = locate(d, item)
  const move = (items: LayoutItem[]) => swap(items, items.findIndex((x) => same(x, item)), dir)
  return at == null
    ? { ...d, unsectioned: move(d.unsectioned) }
    : { ...d, sections: d.sections.map((s) => (s.key === at ? { ...s, items: move(s.items) } : s)) }
}

// Chuyển mục sang cuối phần `to` (null = Chưa xếp phần).
export function moveItem(d: Draft, item: LayoutItem, to: string | null): Draft {
  if (locate(d, item) === to) return d
  const without = (items: LayoutItem[]) => items.filter((x) => !same(x, item))
  return {
    ...d,
    sections: d.sections.map((s) => ({ ...s, items: s.key === to ? [...without(s.items), item] : without(s.items) })),
    unsectioned: to == null ? [...without(d.unsectioned), item] : without(d.unsectioned),
  }
}
