import type { GroupView, QuestionDetail } from './types'

// Học viên làm bài theo sortOrder của câu, trùng thì theo id. Câu mới có id lớn nhất nên mang cùng sortOrder với câu
// đứng trước là nằm ngay sau câu đó, khỏi dời các câu còn lại.
type Q = Pick<QuestionDetail, 'id' | 'sortOrder' | 'groupId'>

const bySort = (a: { id: number; sortOrder: number }, b: { id: number; sortOrder: number }) => a.sortOrder - b.sortOrder || a.id - b.id
const endOf = (xs: { sortOrder: number }[]) => xs.reduce((m, x) => Math.max(m, x.sortOrder + 1), 0)

// Vị trí câu mới của một nhóm: sau câu cuối của nhóm, nhóm trống thì sau câu cuối của nhóm đứng trước.
// shift: các câu phải lùi một bậc khi câu mới đứng đầu bộ (không có câu nào trước để bám theo).
export function newQuestionSlot(questions: Q[], groups: GroupView[], groupId: number | null): { sortOrder: number; shift: Q[] } {
  const shown = groups.filter((g) => g.partId == null).flatMap((g) => [g, ...groups.filter((c) => c.partId === g.id)])
  const at = shown.findIndex((g) => g.id === groupId)
  if (at < 0) return { sortOrder: endOf(questions), shift: [] }
  for (let i = at; i >= 0; i--) {
    const last = questions.filter((q) => q.groupId === shown[i].id).sort(bySort).at(-1)
    if (last) return { sortOrder: last.sortOrder, shift: [] }
  }
  // Lùi từ cuối lên để giữa chừng lỗi mạng thì thứ tự cũ vẫn giữ.
  return { sortOrder: 0, shift: questions.some((q) => q.sortOrder === 0) ? [...questions].sort(bySort).reverse() : [] }
}

export const newGroupSort = (groups: GroupView[]) => endOf(groups)

// Đổi chỗ hai câu: trả các câu cần ghi. Có số trùng thì đánh số lại theo vị trí, không thì chỉ hoán đổi hai số.
export function swapSort(ordered: Q[], a: Q, b: Q): { id: number; sortOrder: number }[] {
  if (new Set(ordered.map((q) => q.sortOrder)).size === ordered.length) {
    return [{ id: a.id, sortOrder: b.sortOrder }, { id: b.id, sortOrder: a.sortOrder }]
  }
  return ordered
    .map((q) => (q.id === a.id ? b : q.id === b.id ? a : q))
    .map((q, i) => ({ id: q.id, sortOrder: i, old: q.sortOrder }))
    .filter((q) => q.old !== q.sortOrder)
    .map(({ id, sortOrder }) => ({ id, sortOrder }))
}
