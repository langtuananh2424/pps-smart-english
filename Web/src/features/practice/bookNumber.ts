// D-215: nhóm đặt tên theo sách thì đánh số câu như sách. "Ex. 2", "Bài 3" đếm từ 1; "Questions 11–17", "Câu 11-17" đếm từ 11.
// Nhóm khác (tên bài đọc, không tên) giữ số thứ tự liền trong cả bộ.
export interface BookNumber { n: number; label: string | null }
interface G { id: number; title: string | null; partId?: number | null }

const EXERCISE = /^\s*((?:Ex\.?|Exercise|Bài)\s*\d+[A-Z]?)(?![\p{L}\d])/iu
const RANGE = /^\s*((?:Questions?|Câu)\s*(\d+)(?:\s*[–—-]\s*\d+)?)(?![\p{L}\d])/iu

function parse(title: string | null): { label: string; start: number } | null {
  const r = RANGE.exec(title ?? '')
  if (r) return { label: r[1], start: Number(r[2]) }
  const e = EXERCISE.exec(title ?? '')
  return e && { label: e[1], start: 1 }
}

// questions: đã theo thứ tự trong bộ. Nhóm con không có tên kiểu sách thì theo tên của Phần chứa nó và đếm nối tiếp.
export function bookNumbers(questions: { id: number; groupId?: number | null }[], groups: G[]): Map<number, BookNumber> {
  const byId = new Map(groups.map((g) => [g.id, { g, book: parse(g.title) }]))
  const next = new Map<number, number>()
  return new Map(questions.map((q, i): [number, BookNumber] => {
    let x = q.groupId == null ? undefined : byId.get(q.groupId)
    if (x && !x.book && x.g.partId != null) x = byId.get(x.g.partId)
    if (!x?.book) return [q.id, { n: i + 1, label: null }]
    const n = next.get(x.g.id) ?? x.book.start
    next.set(x.g.id, n + 1)
    return [q.id, { n, label: x.book.label }]
  }))
}
