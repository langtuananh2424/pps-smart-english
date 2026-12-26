import { cleanup, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { json, mockApi, renderAt } from '../../testUtils'
import { saveLive, saveLocal, saveResultRef } from './store'
import type { Started } from './types'

// Tester D-262: máy dùng chung giữa hai khách. Đặc tả mục 12: "đóng tab là hết, để người dùng sau trên máy chung không thấy kết quả của người trước".
const PATH = '/kiem-tra-dau-vao'
const question = { id: 11, skill: 'READING', type: 'CHOICE_ONE', prompt: 'Chọn đáp án đúng', payload: null, choices: [{ id: 1, label: 'A', content: 'Alpha' }] }
const started = { attemptId: 7, guestToken: 'tok-a', title: 'IELTS 1', startedAt: 'x', deadlineAt: 'y', timeLimitSec: 900, remainingSec: 900, questions: [question] } as Started
const result = { attemptId: 7, testId: 1, testTitle: 'IELTS 1', kind: 'IELTS', submittedAt: 'x', overallBand: 6.5, overallLevel: null, recommendedCourse: null, skills: { READING: { correct: 1, total: 1, percent: 100, band: 6.5, level: null } } }
const handlers = {
  '/api/auth/refresh': () => json(401),
  '/api/placement/tests': () => json(200, [{ id: 1, kind: 'IELTS', title: 'IELTS 1', questionCount: 1, timeLimitSec: 900, questionsBySkill: { READING: 1 } }]),
  '/api/placement/attempts/7': () => json(200, { status: 'SUBMITTED', remainingSec: 0, result }),
  '/api/placement/attempts/7/submit': () => json(409, { error: { code: 'attempt_already_submitted', message: 'x' } }),
}

beforeEach(() => {
  setAccessToken(null)
  localStorage.clear()
  sessionStorage.clear()
})
afterEach(() => vi.unstubAllGlobals())

test('khách trước bỏ dở, hết giờ, đã đóng tab: khách sau mở tab mới không thấy kết quả của người trước', async () => {
  const u = userEvent.setup()
  saveLocal({ attemptId: 7, guestToken: 'tok-a', submitted: false, started, answers: { 11: { choiceId: 1 } }, deadlineMs: Date.now() - 60_000 })
  mockApi(handlers)
  renderAt(PATH)
  await waitFor(() => expect(screen.queryByRole('button', { name: /Tiếp tục|Bắt đầu/ }) ?? screen.queryByLabelText('Band tổng')).not.toBeNull())
  const resume = screen.queryByRole('button', { name: 'Tiếp tục bài đang làm' })
  if (resume) {
    await u.click(resume)
    await waitFor(() => expect(screen.queryByText('Đang lấy kết quả…')).toBeNull())
    await new Promise((r) => setTimeout(r, 50))
  }
  expect(screen.queryByLabelText('Band tổng')).toBeNull()
})

test('khách trước đã xem kết quả: cùng tab bấm Làm lại thì form trống; tab mới không có kết quả', async () => {
  const u = userEvent.setup()
  saveResultRef({ attemptId: 7, guestToken: 'tok-a' })
  mockApi(handlers)
  renderAt(PATH)
  await screen.findByLabelText('Band tổng')
  await u.click(await screen.findByRole('link', { name: 'Làm lại' }))
  expect(await screen.findByLabelText('Họ và tên')).toHaveValue('')
  expect(screen.getByLabelText('Số điện thoại')).toHaveValue('')
  expect(sessionStorage.length + localStorage.length).toBe(0)
  cleanup()
  renderAt(PATH)
  expect(await screen.findByLabelText('Họ và tên')).toHaveValue('')
  expect(screen.queryByLabelText('Band tổng')).toBeNull()
})

test('khách trước còn giờ: khách sau chọn Làm bài mới thì về form trống, xóa bản lưu', async () => {
  const u = userEvent.setup()
  saveLocal({ attemptId: 7, guestToken: 'tok-a', submitted: false, started, answers: {}, deadlineMs: Date.now() + 600_000 })
  mockApi(handlers)
  renderAt(PATH)
  await u.click(await screen.findByRole('button', { name: 'Làm bài mới' }))
  expect(await screen.findByLabelText('Họ và tên')).toHaveValue('')
  expect(sessionStorage.length + localStorage.length).toBe(0)
})

test('hết giờ nhưng vẫn cùng tab (tải lại trang): chính người đó xem được kết quả', async () => {
  const u = userEvent.setup()
  saveLocal({ attemptId: 7, guestToken: 'tok-a', submitted: false, started, answers: {}, deadlineMs: Date.now() - 60_000 })
  saveResultRef({ attemptId: 7, guestToken: 'tok-a' })
  mockApi(handlers)
  renderAt(PATH)
  await u.click(await screen.findByRole('button', { name: 'Tiếp tục bài đang làm' }))
  expect(await screen.findByLabelText('Band tổng')).toHaveTextContent('6.5')
})

test('học viên trước đã đăng xuất: người sau không mở được bài dở, vào thẳng form', async () => {
  saveLocal({ attemptId: 7, userId: 1, submitted: false, started, answers: { 11: { choiceId: 1 } }, deadlineMs: Date.now() + 600_000 })
  mockApi(handlers)
  renderAt(PATH)
  expect(await screen.findByLabelText('Họ và tên')).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Tiếp tục bài đang làm' })).not.toBeInTheDocument()
})

// D-263: quy tắc máy dùng chung áp cho mọi phần của lượt làm bằng link.
test.each([['RUNNING', 'LISTENING', 'Phần Nghe đang làm dở'], ['RUNNING', 'WRITING', 'Phần Viết đang làm dở'], ['SPEAKING', 'SPEAKING', 'Phần Nói đang làm dở']])('mở ở tab khác lúc %s %s: hỏi trước, chưa gọi đề', async (stage, skill, heading) => {
  saveLive({ attemptId: 7, guestToken: 'tok-a' })
  const live = { stage, code: 'ABCD2345', steps: [{ skill, status: 'CURRENT', timeLimitSec: null }], remainingSec: null, canDefer: false, speaking: { roomUrl: null }, serverNow: 'x', refreshSec: 60 }
  const calls = mockApi({ ...handlers, '/api/placement/attempts/7': () => json(200, { status: 'IN_PROGRESS', remainingSec: 0, live }) })
  renderAt(PATH)
  expect(await screen.findByRole('heading', { name: heading })).toHaveFocus()
  expect(screen.getByRole('button', { name: 'Không phải bài của tôi' })).toBeInTheDocument()
  expect(screen.queryByText('ABCD2345')).toBeNull()
  expect(calls.filter((c) => c.includes('/steps/') || c.endsWith('/speaking'))).toEqual([])
})
