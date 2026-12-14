import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'
import type { Assignment, MyResult } from './types'
import { canRetry, statusOf } from './view'

// D-177: bài giao có Video nộp chưa đạt thì làm lại được trong hạn, tối đa số lần cấu hình.
const inH = (h: number) => new Date(Date.now() + h * 3600_000).toISOString()
const asg = (extra: Partial<Assignment> = {}): Assignment => ({
  id: 1, classId: 3, bankId: 41, bankTitle: 'Bộ video', questionId: null, questionType: null, dueAt: inH(72), status: 'OPEN', wholeClass: true, myStatus: 'NOT_PASSED', myRetriesLeft: 2, ...extra,
})
const result = (extra: Partial<MyResult> = {}): MyResult => ({
  assignmentId: 1, status: 'NOT_PASSED', attemptId: 99, submittedAt: inH(-1), aiScore: 0.4, maxScore: 1, finalScore: 0.4, teacherComment: null, retriesLeft: 2, ...extra,
})
const member = { '/api/auth/refresh': () => json(200, auth), '/api/me': () => json(200, { displayName: 'Lan' }) }

beforeEach(() => setAccessToken('t'))

test('trang kết quả chưa đạt: nút Làm lại kèm số lần còn lại, bấm thì gọi start', async () => {
  let started = 0
  mockApi({ ...member, '/api/me/assignments/1': () => json(200, asg()), '/api/classes/3/assignments/1/mine': () => json(200, result()),
    '/api/classes/3/assignments/1/start': () => ((started += 1), json(200, { id: 77, bankId: 41, startedAt: inH(0), timeLimitSec: null })) })
  renderAt('/lop/3/bai-giao/1')
  const btn = await screen.findByRole('button', { name: 'Làm lại (còn 2 lần)' })
  await userEvent.click(btn)
  await vi.waitFor(() => expect(started).toBe(1))
})

test('hết lần làm lại hoặc hết hạn: không có nút Làm lại; nộp trễ giữ nhãn "Nộp trễ, chưa đạt"', async () => {
  mockApi({ ...member, '/api/me/assignments/1': () => json(200, asg({ myStatus: 'LATE_NOT_PASSED', myRetriesLeft: 0 })),
    '/api/classes/3/assignments/1/mine': () => json(200, result({ status: 'LATE_NOT_PASSED', retriesLeft: 0 })) })
  renderAt('/lop/3/bai-giao/1')
  expect(await screen.findByText('Nộp trễ, chưa đạt')).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: /Làm lại/ })).not.toBeInTheDocument()
})

test('ô trạng thái chưa đạt dùng màu cảnh báo, không dùng màu thành công', async () => {
  mockApi({ ...member, '/api/me/assignments/1': () => json(200, asg()), '/api/classes/3/assignments/1/mine': () => json(200, result()) })
  renderAt('/lop/3/bai-giao/1')
  const card = (await screen.findByText('Đã nộp, chưa đạt')).closest('section')!
  expect(card.className).toContain('bg-amber-100')
  expect(card.className).not.toContain('bg-success-bg')
})

test('danh sách: chưa đạt còn lần làm lại nằm ở tab cần làm, hết lần thì không', async () => {
  mockApi({ ...member, '/api/me/assignments': () => json(200, [asg(), asg({ id: 2, bankTitle: 'Bộ hết lần', myRetriesLeft: 0 })]) })
  renderAt('/bai-giao')
  expect(await screen.findByText('Bộ video')).toBeInTheDocument()
  expect(screen.queryByText('Bộ hết lần')).not.toBeInTheDocument()
})

test('nhãn trạng thái và canRetry', () => {
  expect(statusOf(asg({ myStatus: 'LATE_NOT_PASSED' })).label).toBe('Nộp trễ, chưa đạt')
  expect(canRetry(asg())).toBe(true)
  expect(canRetry(asg({ myRetriesLeft: 0 }))).toBe(false)
  expect(canRetry(asg({ myStatus: 'SUBMITTED' }))).toBe(false)
})
