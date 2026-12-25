import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { json, mockApi, renderAt } from '../../testUtils'
import { saveLive, saveResultRef, saveWritingLocal } from './store'

// Tester, D-262 đợt 2: máy dùng chung, đề bị sửa lúc đang thi, lối vào bằng mã (đặc tả mục 12, 15.5).
const PATH = '/kiem-tra-dau-vao'
const ATT = '/api/placement/attempts/7'
const live = { stage: 'WRITING', code: 'ABCD2345', session: null, sessionIssue: null, writingRemainingSec: 3600, writingTimeLimitSec: 3600, serverNow: '2026-12-26T00:00:00Z', refreshSec: 10 }
const result = { attemptId: 7, testId: 1, testTitle: 'x', kind: 'IELTS', submittedAt: 'x', overallBand: null, overallLevel: null, recommendedCourse: null, skills: {}, pendingSkills: ['WRITING'], manualSkills: {} }
const state = () => json(200, { status: 'SUBMITTED', remainingSec: 0, result, live })
const question = { id: 21, skill: 'WRITING', type: 'WRITING', instruction: 'Write at least 150 words.', prompt: 'Describe the chart', payload: { task: 'Report', requiredWords: 150 } }
const start = (over = {}) => () => json(200, { deadlineAt: 'x', remainingSec: 3600, timeLimitSec: 3600, groups: [], questions: [question], draft: [{ questionId: 21, text: 'bài của người trước' }], ...over })
const test1 = { id: 1, kind: 'IELTS', title: 'Đề 1', questionCount: 2, timeLimitSec: 1800, questionsBySkill: { READING: 2 } }

beforeEach(() => {
  setAccessToken(null)
  localStorage.clear()
  sessionStorage.clear()
  saveLive({ attemptId: 7, guestToken: 'tok' })
})
afterEach(() => { vi.restoreAllMocks(); vi.unstubAllGlobals() })

test('máy dùng chung: mở lại ở tab khác thì hỏi trước, chưa hiện bài của người trước', async () => {
  const u = userEvent.setup()
  const open = vi.fn(start())
  mockApi({ [ATT]: state, [`${ATT}/writing/start`]: open })
  renderAt(PATH)
  expect(await screen.findByRole('button', { name: 'Không phải bài của tôi' })).toBeInTheDocument()
  expect(open).not.toHaveBeenCalled()
  await u.click(screen.getByRole('button', { name: 'Viết tiếp' }))
  expect(await screen.findByRole('textbox')).toHaveValue('bài của người trước')
})

test('máy dùng chung: người sau bắt đầu bằng link khác thì chữ Viết của người trước không còn trên máy', async () => {
  const u = userEvent.setup()
  saveWritingLocal(7, { 21: 'BÀI RIÊNG' }, false)
  mockApi({
    '/api/placement/links/resolve': () => json(200, { ...test1, testId: 1, questionsBySkill: { READING: 2, WRITING: 1 }, writingTimeLimitSec: 3600 }),
    '/api/placement/attempts': () => json(201, { attemptId: 8, guestToken: 'tok8', title: 'x', startedAt: 'x', deadlineAt: 'y', timeLimitSec: 900, remainingSec: 900, live: true, questions: [{ id: 11, skill: 'READING', type: 'CHOICE_ONE', prompt: 'Chọn', payload: null, choices: [{ id: 1, label: 'A', content: 'Alpha' }] }] }),
  })
  renderAt(`${PATH}?link=L`)
  await u.type(await screen.findByLabelText('Họ và tên'), 'Người Sau')
  await u.type(screen.getByLabelText('Số điện thoại'), '0912345678')
  await u.click(screen.getByRole('button', { name: 'Bắt đầu' }))
  await screen.findByRole('heading', { name: 'Reading Part 1' })
  expect(JSON.stringify({ ...localStorage })).not.toContain('BÀI RIÊNG')
})

test('đề Viết không còn câu nào (quản trị vừa xóa) thì báo, không sập màn', async () => {
  saveResultRef({ attemptId: 7, guestToken: 'tok' })
  vi.spyOn(console, 'error').mockImplementation(() => {})
  mockApi({ [ATT]: state, [`${ATT}/writing/start`]: start({ questions: [], draft: [] }) })
  renderAt(PATH)
  await waitFor(() => expect(screen.queryByText('Đang mở đề Viết…') ?? screen.queryByText('Đang tải…')).not.toBeInTheDocument())
  await new Promise((r) => setTimeout(r, 100))
  expect(screen.queryByText('Đã có lỗi xảy ra')).not.toBeInTheDocument()
  expect(screen.getByRole('heading', { name: 'Đề Viết chưa sẵn sàng' })).toBeInTheDocument()
})

test('ô "Hướng dẫn (hiện phía trên câu)" của câu Viết hiện cho người làm', async () => {
  saveResultRef({ attemptId: 7, guestToken: 'tok' })
  mockApi({ [ATT]: state, [`${ATT}/writing/start`]: start() })
  renderAt(PATH)
  await screen.findByRole('textbox')
  expect(screen.getByText('Write at least 150 words.')).toBeInTheDocument()
})

test.each([['không có đề nào đang mở', []], ['từ hai đề trở lên', [test1, { ...test1, id: 2, title: 'Đề 2' }]]])('%s: khách trên máy khác vẫn thấy lối "Đã có mã dự thi?"', async (_, tests) => {
  localStorage.clear()
  mockApi({ '/api/placement/tests': () => json(200, tests) })
  renderAt(PATH)
  await screen.findByRole('heading', { level: 1 })
  expect(screen.getByRole('link', { name: 'Đã có mã dự thi?' })).toBeInTheDocument()
})
