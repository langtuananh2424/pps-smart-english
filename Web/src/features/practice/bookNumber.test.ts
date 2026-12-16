import { bookNumbers } from './bookNumber'

const g = (id: number, title: string | null, partId: number | null = null) => ({ id, title, partId })
const q = (id: number, groupId: number | null) => ({ id, groupId })
const ns = (qs: ReturnType<typeof q>[], gs: ReturnType<typeof g>[]) => [...bookNumbers(qs, gs).values()].map((x) => `${x.label ?? '-'}:${x.n}`)

test('Ex. đếm lại từ 1, nhãn bỏ phần tên phía sau', () => {
  expect(ns([q(1, 1), q(2, 1), q(3, 2), q(4, 2)], [g(1, 'Ex. 1'), g(2, 'Ex. 3A: Determiners')])).toEqual(['Ex. 1:1', 'Ex. 1:2', 'Ex. 3A:1', 'Ex. 3A:2'])
})
test('Questions 11–17 bắt đầu từ 11', () => {
  expect(ns([q(1, 1), q(2, 1), q(3, 2)], [g(1, 'Questions 11–17'), g(2, 'Câu 18-20')])).toEqual(['Questions 11–17:11', 'Questions 11–17:12', 'Câu 18-20:18'])
})
test('tên bài đọc, không tên, không nhóm: giữ số liền cả bộ', () => {
  expect(ns([q(1, 1), q(2, 2), q(3, null), q(4, 3)], [g(1, 'The tool library'), g(2, null), g(3, 'Bài đọc về mèo')])).toEqual(['-:1', '-:2', '-:3', '-:4'])
})
test('nhóm con theo Phần, đếm nối tiếp; nhóm con có tên riêng thì theo tên riêng', () => {
  const gs = [g(1, 'Ex. 2'), g(2, 'Phần nhỏ', 1), g(3, 'Questions 5–6', 1)]
  expect(ns([q(1, 1), q(2, 2), q(3, 3)], gs)).toEqual(['Ex. 2:1', 'Ex. 2:2', 'Questions 5–6:5'])
})
