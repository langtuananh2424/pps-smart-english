import { nextPartTitle, previewPages } from './groupPreviewModel'
import { newQuestionSlot, swapSort } from './ordering'
import type { GroupView, QuestionDetail } from './types'

const g = (id: number, sortOrder: number, title: string, partId: number | null = null) => ({ id, sortOrder, title, partId }) as GroupView
const q = (id: number, sortOrder: number, groupId: number | null) => ({ id, sortOrder, groupId }) as QuestionDetail
const sorted = <T extends { id: number; sortOrder: number }>(xs: T[]) => [...xs].sort((a, b) => a.sortOrder - b.sortOrder || a.id - b.id).map((x) => x.id)

// D-219: thứ tự học viên thấy là sortOrder rồi id.
describe('xếp câu mới', () => {
  const groups = [g(1, 0, 'Ex. 1'), g(2, 1, 'Ex. 2'), g(3, 2, 'Ex. 3')]
  const add = (qs: QuestionDetail[], groupId: number | null) => {
    const { sortOrder, shift } = newQuestionSlot(qs, groups, groupId)
    const moved = qs.map((x) => (shift.some((s) => s.id === x.id) ? { ...x, sortOrder: x.sortOrder + 1 } : x))
    return sorted([...moved, q(99, sortOrder, groupId)])
  }
  const qs = [q(11, 0, 1), q(12, 1, 1), q(31, 2, 3)]
  test('thêm vào bài ở giữa thì đứng sau câu cuối của bài đó', () => expect(add(qs, 1)).toEqual([11, 12, 99, 31]))
  test('bài trống thì đứng sau câu của bài trước', () => expect(add(qs, 2)).toEqual([11, 12, 99, 31]))
  test('bài đầu còn trống thì đứng đầu bộ', () => expect(add([q(21, 0, 2), q(31, 1, 3)], 1)).toEqual([99, 21, 31]))
  test('câu không thuộc bài nào xuống cuối', () => expect(add(qs, null)).toEqual([11, 12, 31, 99]))
  test('thêm liền hai câu vẫn đúng', () => {
    const one = [...qs, q(50, newQuestionSlot(qs, groups, 1).sortOrder, 1)]
    expect(add(one, 1)).toEqual([11, 12, 50, 99, 31])
  })
})

test('đổi chỗ khi có số trùng: chỉ hai câu đổi vị trí', () => {
  const qs = [q(11, 0, 1), q(12, 1, 1), q(50, 1, 1), q(31, 2, 3)]
  const writes = new Map(swapSort(qs, qs[2], qs[1]).map((w) => [w.id, w.sortOrder]))
  expect(sorted(qs.map((x) => ({ ...x, sortOrder: writes.get(x.id) ?? x.sortOrder })))).toEqual([11, 50, 12, 31])
})

describe('phần A, B trong bài', () => {
  test('tên kế tiếp: A, rồi B; tên thiếu dấu chấm vẫn nhận', () => {
    const ex6 = g(1, 0, 'Ex. 6')
    const a = g(2, 1, 'Ex. 6A: Đọc', 1)
    expect(nextPartTitle([ex6], ex6)).toBe('Ex. 6A')
    expect(nextPartTitle([ex6, a], ex6)).toBe('Ex. 6B')
    expect(nextPartTitle([ex6, a, g(3, 2, 'Ex 6B', 1)], ex6)).toBe('Ex. 6C')
    expect(nextPartTitle([ex6, a], a)).toBeNull()
  })
  test('tên không theo kiểu sách thì để trống; Ex. 3A đứng riêng thì không thêm phần', () => {
    const p = g(1, 0, 'Passage 1')
    const old = g(2, 1, 'Ex. 3A: Cấu trúc')
    expect(nextPartTitle([p, old], p)).toBe('')
    expect(nextPartTitle([p, old], old)).toBeNull()
  })
  test('Ex. 4 rồi Ex. 4B vẫn mở chung; hai Ex. 4 trùng tên thì không', () => {
    const qs = [q(11, 0, 1), q(12, 1, 2)]
    expect(previewPages([g(1, 0, 'Ex. 4'), g(2, 1, 'Ex. 4B')], qs)).toMatchObject([{ title: 'Ex. 4' }])
    expect(previewPages([g(1, 0, 'Ex. 4'), g(2, 1, 'Ex. 4')], qs)).toHaveLength(2)
  })
})
