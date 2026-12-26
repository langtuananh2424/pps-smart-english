import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { json, mockApi, renderAt } from '../../testUtils'
import { saveLive, saveResultRef, saveStepDraft } from './store'

// Tester, D-262 đợt 2: máy dùng chung, đề bị sửa lúc đang thi, lối vào bằng mã (đặc tả mục 12, 15.5).
const PATH = '/kiem-tra-dau-vao'
const ATT = '/api/placement/attempts/7'
const live = { stage: 'RUNNING', code: 'ABCD2345', steps: [{ skill: 'WRITING', status: 'CURRENT', timeLimitSec: 3600 }], remainingSec: 3600, canDefer: false, speaking: null, serverNow: '2026-12-26T00:00:00Z', refreshSec: 10 }
const state = () => json(200, { status: 'IN_PROGRESS', remainingSec: 0, live })
const question = { id: 21, skill: 'WRITING', type: 'WRITING', instruction: 'Write at least 150 words.', prompt: 'Describe the chart', payload: { task: 'Report', requiredWords: 150 } }
const START = `${ATT}/steps/WRITING/start`
const start = (over = {}) => () => json(200, { skill: 'WRITING', deadlineAt: 'x', remainingSec: 3600, timeLimitSec: 3600, groups: [], questions: [question], draft: [{ questionId: 21, text: 'bài của người trước' }], ...over })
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
  mockApi({ [ATT]: state, [START]: open })
  renderAt(PATH)
  expect(await screen.findByRole('button', { name: 'Không phải bài của tôi' })).toBeInTheDocument()
  expect(open).not.toHaveBeenCalled()
  await u.click(screen.getByRole('button', { name: 'Làm tiếp' }))
  expect(await screen.findByRole('textbox')).toHaveValue('bài của người trước')
})

test('máy dùng chung: người sau bắt đầu bằng link khác thì chữ Viết của người trước không còn trên máy', async () => {
  const u = userEvent.setup()
  saveStepDraft(7, 'WRITING', { 21: 'BÀI RIÊNG' }, false)
  mockApi({
    '/api/placement/links/resolve': () => json(200, { testId: 1, title: 'x', kind: 'IELTS', sessionName: 'Ca', steps: [{ skill: 'READING', questionCount: 2, timeLimitSec: 900 }] }),
    '/api/placement/attempts': () => json(201, { attemptId: 8, guestToken: 'tok8', live: true }),
    '/api/placement/attempts/8': () => json(200, { status: 'IN_PROGRESS', remainingSec: 0, live: { ...live, stage: 'READY', steps: [{ skill: 'READING', status: 'CURRENT', timeLimitSec: 900 }] } }),
  })
  renderAt(`${PATH}?link=L`)
  await u.type(await screen.findByLabelText('Họ và tên'), 'Người Sau')
  await u.type(screen.getByLabelText('Số điện thoại'), '0912345678')
  await u.click(screen.getByRole('button', { name: 'Bắt đầu' }))
  await screen.findByRole('heading', { name: 'Phần Đọc' })
  expect(JSON.stringify({ ...localStorage })).not.toContain('BÀI RIÊNG')
})

test('đề Viết không còn câu nào (quản trị vừa xóa) thì báo, không sập màn', async () => {
  saveResultRef({ attemptId: 7, guestToken: 'tok' })
  vi.spyOn(console, 'error').mockImplementation(() => {})
  mockApi({ [ATT]: state, [START]: start({ questions: [], draft: [] }) })
  renderAt(PATH)
  await waitFor(() => expect(screen.queryByText('Đang mở phần Viết…') ?? screen.queryByText('Đang tải…')).not.toBeInTheDocument())
  await new Promise((r) => setTimeout(r, 100))
  expect(screen.queryByText('Đã có lỗi xảy ra')).not.toBeInTheDocument()
  expect(screen.getByRole('heading', { name: 'Đề Viết chưa sẵn sàng' })).toBeInTheDocument()
})

test('ô "Hướng dẫn (hiện phía trên câu)" của câu Viết hiện cho người làm', async () => {
  saveResultRef({ attemptId: 7, guestToken: 'tok' })
  mockApi({ [ATT]: state, [START]: start() })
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

// D-263: máy chủ thật luôn gửi trường live, đường mặc định và lượt kiểu cũ là live: false kèm đề.
const whole = {
  attemptId: 9, title: 'Đề 1', startedAt: '2026-12-26T00:00:00Z', deadlineAt: '2026-12-26T00:30:00Z', timeLimitSec: 1800, remainingSec: 1800, groups: [], live: false,
  questions: [{ id: 11, skill: 'READING', type: 'CHOICE_ONE', prompt: 'Câu của đường mặc định', payload: null, choices: [{ id: 1, label: 'A', content: 'Alpha' }, { id: 2, label: 'B', content: 'Beta' }] }],
}
const enter = async (u: ReturnType<typeof userEvent.setup>) => {
  await u.type(await screen.findByLabelText('Họ và tên'), 'Người Thử')
  await u.type(screen.getByLabelText('Số điện thoại'), '0912345678')
  await u.click(screen.getByRole('button', { name: 'Bắt đầu' }))
}

test('đường mặc định: máy chủ trả live: false thì vào làm bài ngay', async () => {
  const u = userEvent.setup()
  localStorage.clear()
  mockApi({
    '/api/placement/tests': () => json(200, [test1]),
    '/api/placement/attempts': () => json(201, { ...whole, guestToken: 'tok9' }),
    '/api/placement/attempts/9': () => json(200, { status: 'IN_PROGRESS', remainingSec: 1800 }),
  })
  renderAt(PATH)
  await enter(u)
  expect(await screen.findByText('Câu của đường mặc định')).toBeInTheDocument()
  expect(screen.queryByRole('heading', { name: 'Bài đang làm dở' })).not.toBeInTheDocument()
})

test('mở lại link khi lượt là kiểu cũ (live: false): làm tiếp được đề kèm theo', async () => {
  const u = userEvent.setup()
  localStorage.clear()
  mockApi({
    '/api/placement/links/resolve': () => json(200, { testId: 1, title: 'x', kind: 'IELTS', sessionName: null, steps: [{ skill: 'READING', questionCount: 1, timeLimitSec: 900 }] }),
    '/api/placement/attempts': () => json(201, { ...whole, guestToken: 'tok9' }),
    '/api/placement/attempts/9': () => json(200, { status: 'IN_PROGRESS', remainingSec: 1800 }),
  })
  renderAt(`${PATH}?link=L`)
  await enter(u)
  expect(await screen.findByText('Câu của đường mặc định')).toBeInTheDocument()
})
