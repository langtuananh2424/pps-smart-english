import type { RoadmapSection, SectionItem } from '../home/types'

// Nguồn dữ liệu của một unit: roadmap (có bộ bài tập) hoặc catalog khách (chỉ bài giảng).
export interface UnitSource {
  lessons: { id: number }[]
  banks?: { id: number }[]
  flashcards?: { id: number }[]
  sections?: RoadmapSection[]
}

export type UnitGroup = RoadmapSection

export const isSectioned = (t: UnitSource) => (t.sections?.length ?? 0) > 0

// Unit không chia phần: một nhóm không tên, bài giảng rồi bài tập (đúng thứ tự màn cũ).
// Có phần: theo máy chủ, bỏ mục trỏ tới id không có trong lessons/banks và phần rỗng.
export function unitGroups(t: UnitSource): UnitGroup[] {
  if (!isSectioned(t)) {
    const items: SectionItem[] = [
      ...t.lessons.map((l) => ({ kind: 'LESSON' as const, id: l.id })),
      ...(t.banks ?? []).map((b) => ({ kind: 'BANK' as const, id: b.id })),
    ]
    return items.length ? [{ id: null, title: null, skill: null, items }] : []
  }
  const known = new Set([
    ...t.lessons.map((l) => `LESSON:${l.id}`),
    ...(t.banks ?? []).map((b) => `BANK:${b.id}`),
    ...(t.flashcards ?? []).map((f) => `FLASHCARD:${f.id}`),
  ])
  return (t.sections ?? [])
    .map((s) => ({ ...s, items: s.items.filter((i) => known.has(`${i.kind}:${i.id}`)) }))
    .filter((s) => s.items.length > 0)
}

export const flashcardHref = (setId: number, courseId: number, topicId: number) => `/the-tu/${setId}?khoa=${courseId}&unit=${topicId}`

export const unitItems = (t: UnitSource): SectionItem[] => unitGroups(t).flatMap((g) => g.items)

// Mục đứng ngay sau `cur` trong dãy phẳng; null khi là mục cuối hoặc không thuộc unit.
export function nextItem(items: SectionItem[], cur: SectionItem): SectionItem | null {
  const i = items.findIndex((x) => x.kind === cur.kind && x.id === cur.id)
  return i >= 0 ? (items[i + 1] ?? null) : null
}

// Bộ bài tập mở trong màn bài giảng gần nhất đứng trước nó (không có thì bài đầu unit);
// unit không có bài giảng thì mở màn /bai-tap kèm ngữ cảnh unit để còn nút sang mục kế tiếp.
export function itemHref(t: UnitSource, item: SectionItem, courseId: number, topicId: number): string {
  if (item.kind === 'LESSON') return `/bai-giang/${item.id}`
  if (item.kind === 'FLASHCARD') return flashcardHref(item.id, courseId, topicId)
  const items = unitItems(t)
  const at = items.findIndex((x) => x.kind === 'BANK' && x.id === item.id)
  const before = items.slice(0, Math.max(at, 0)).reverse().find((x) => x.kind === 'LESSON')
  const lesson = before?.id ?? t.lessons[0]?.id
  return lesson != null ? `/bai-giang/${lesson}?baiTap=${item.id}` : `/bai-tap/${item.id}?khoa=${courseId}&unit=${topicId}`
}
