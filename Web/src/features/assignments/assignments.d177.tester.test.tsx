import { screen } from '@testing-library/react'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'
import type { Assignment, MyResult } from './types'

// Tester D-177: bài giao có Video nộp mà chưa đạt (NOT_PASSED) là việc đã làm, không có nút bắt đầu lại, nằm ở tab đã làm.
// Sau quyết định cho làm lại (D-177 mục 5): các khẳng định dưới đây vẫn đúng khi KHÔNG còn lần làm lại (không có myRetriesLeft); trường hợp còn lần làm lại xem assignments.retry.test.tsx.
const inH = (h: number) => new Date(Date.now() + h * 3600_000).toISOString()
const asg = (extra: Partial<Assignment> = {}): Assignment => ({
  id: 1, classId: 3, bankId: 41, bankTitle: 'Bộ video', questionId: null, questionType: null, dueAt: inH(72), status: 'OPEN', wholeClass: true, myStatus: 'NOT_PASSED', ...extra,
})
const member = { '/api/auth/refresh': () => json(200, auth), '/api/me': () => json(200, { displayName: 'Lan' }) }
const result = (extra: Partial<MyResult> = {}): MyResult => ({
  assignmentId: 1, status: 'NOT_PASSED', attemptId: 99, submittedAt: inH(-1), aiScore: 0.4, maxScore: 1, finalScore: 0.4, teacherComment: null, ...extra,
})

beforeEach(() => setAccessToken('t'))

test('trang bài giao NOT_PASSED: hiện kết quả "Đã nộp, chưa đạt", không có nút bắt đầu làm bài', async () => {
  mockApi({ ...member, '/api/me/assignments/1': () => json(200, asg()), '/api/classes/3/assignments/1/mine': () => json(200, result()) })
  renderAt('/lop/3/bai-giao/1')
  expect(await screen.findByText('Đã nộp, chưa đạt')).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Bắt đầu làm bài' })).not.toBeInTheDocument()
  expect(document.body.textContent).not.toMatch(/\bAI\b/)
})

test('danh sách bài giao: NOT_PASSED không nằm ở tab cần làm', async () => {
  mockApi({ ...member, '/api/me/assignments': () => json(200, [asg(), asg({ id: 2, bankTitle: 'Bộ chưa làm', myStatus: 'NOT_SUBMITTED' })]) })
  renderAt('/bai-giao')
  expect(await screen.findByText('Bộ chưa làm')).toBeInTheDocument()
  expect(screen.queryByText('Bộ video')).not.toBeInTheDocument()
})
