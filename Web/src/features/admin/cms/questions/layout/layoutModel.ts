import type { IdText } from '../fields'
import type { Obj } from '../types'
import { stripImgSrc } from '../util'

export const LAYOUT_KINDS = [
  ['OPTIONS', 'Danh sách lựa chọn (heading, đoạn A-H...)'],
  ['TEXT', 'Đoạn văn có chỗ trống (có thể kèm hộp từ)'],
  ['NOTE', 'Ghi chú (note)'],
  ['TABLE', 'Bảng'],
  ['FLOW', 'Các bước (flow-chart)'],
  ['FORM', 'Phiếu thông tin'],
  ['CARD', 'Đoạn ngắn'],
  ['DIAGRAM', 'Sơ đồ trên ảnh'],
  ['MAP', 'Bản đồ / mặt bằng'],
] as const
export type LayoutKind = (typeof LAYOUT_KINDS)[number][0]

// Trần phía giao diện bằng mặc định app.exercise-layout.*; server vẫn là nơi kiểm cuối.
export const LIMITS = { rows: 50, cols: 10, options: 30, points: 30 }

export function emptyLayout(kind: LayoutKind): Obj {
  switch (kind) {
    case 'OPTIONS':
      return { kind, options: [{ id: 'o1', text: '' }, { id: 'o2', text: '' }], reuse: false, display: 'LIST' }
    case 'TEXT':
      return { kind, html: '' }
    case 'NOTE':
      return { kind, lines: [{ html: '' }] }
    case 'TABLE':
      return { kind, header: ['', ''], rows: [['', '']] }
    case 'FLOW':
      return { kind, steps: [] }
    case 'FORM':
      return { kind, rows: [{ label: '' }] }
    case 'CARD':
      return { kind, style: 'PLAIN', html: '' }
    case 'DIAGRAM':
      return { kind, assetId: null, image: null, points: [] }
    case 'MAP':
      return { kind, assetId: null, image: null, points: ['A', 'B', 'C', 'D'].map((id) => ({ id })) }
  }
}

// D-218: 'A–I', '1-8' là khoảng; còn lại tách theo dấu phẩy, chấm phẩy hoặc khoảng trắng. Bỏ mục trùng.
export function parseLabels(s: string): string[] {
  const r = /^\s*(?:([A-Z])\s*[-–—]\s*([A-Z])|(\d{1,2})\s*[-–—]\s*(\d{1,2}))\s*$/i.exec(s)
  if (r?.[1]) {
    const [a, b] = [r[1].toUpperCase().charCodeAt(0), r[2].toUpperCase().charCodeAt(0)]
    return Array.from({ length: Math.max(0, b - a + 1) }, (_, i) => String.fromCharCode(a + i))
  }
  if (r) return Array.from({ length: Math.max(0, Number(r[4]) - Number(r[3]) + 1) }, (_, i) => String(Number(r[3]) + i))
  return [...new Set(s.split(/[\s,;]+/).filter(Boolean))]
}

// Ngược lại với parseLabels: dãy chữ cái liền nhau viết gọn 'A–I'.
export function formatLabels(ids: string[]): string {
  const range = ids.length > 2 ? `${ids[0]}–${ids[ids.length - 1]}` : ''
  return range && parseLabels(range).join() === ids.join() ? range : ids.join(', ')
}

const SLOT = /\{([A-Za-z0-9_-]{1,40})\}/g
const scan = (s: string) => [...s.matchAll(SLOT)].map((m) => m[1])

// Cùng luật với LayoutIndex ở backend: các chỗ trống mà câu có thể gắn vào.
export function layoutSlots(l: Obj | null | undefined): string[] {
  if (!l) return []
  const raw: string[] =
    l.kind === 'TEXT'
      ? scan(l.html ?? '')
      : l.kind === 'NOTE'
        ? (l.lines ?? []).flatMap((x: Obj) => scan(x.html ?? ''))
        : l.kind === 'TABLE'
          ? (l.rows ?? []).flat().flatMap(scan)
          : l.kind === 'FLOW'
            ? (l.steps ?? []).flatMap(scan)
            : l.kind === 'FORM'
              ? (l.rows ?? []).flatMap((r: Obj) => (r.slot !== undefined ? [r.slot] : scan(r.value ?? '')))
              : l.kind === 'DIAGRAM'
                ? (l.points ?? []).map((p: Obj) => p.slot)
                : []
  return [...new Set(raw.filter(Boolean))]
}

// 'words' là hộp từ của bố cục TEXT (bank.words).
export const layoutChoices = (l: Obj | null | undefined, name: 'options' | 'words' | 'points'): Partial<IdText>[] =>
  ((name === 'words' ? l?.bank?.words : name === 'points' ? l?.points : l?.options) as Partial<IdText>[] | undefined) ?? []

// Bản gửi lên: bỏ image (server tự thêm khi trả), bỏ src ảnh ký sẵn trong HTML, bỏ tiêu đề rỗng.
export function toLayoutBody(l: Obj | null): Obj | null {
  if (!l) return null
  const out: Obj = { ...l }
  delete out.image
  if (!out.title?.trim()) delete out.title
  if (!out.bank) delete out.bank
  if (typeof out.html === 'string') out.html = stripImgSrc(out.html)
  if (out.lines) out.lines = out.lines.map((x: Obj) => ({ html: stripImgSrc(x.html ?? '') }))
  return out
}
