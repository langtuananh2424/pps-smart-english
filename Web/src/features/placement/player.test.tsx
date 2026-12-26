import { act, cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { json, mockApi, renderAt } from '../../testUtils'
import { saveLocal } from './store'
import type { Saved, Started } from './types'

const gap = (id: number, skill: string, slot: string, groupId: number) => ({ id, skill, groupId, type: 'GAP_FILL', prompt: '', payload: { slot }, choices: [] })
const choice = { id: 30, skill: 'READING', type: 'CHOICE_ONE', prompt: 'Chọn một', payload: null, choices: [{ id: 1, label: 'A', content: 'Alpha' }, { id: 2, label: 'B', content: 'Beta' }] }
const group = (id: number, layout: object) => ({ id, title: null, instruction: null, passageHtml: null, sortOrder: id, hasAudio: false, audioDurationMs: null, layout })
const started: Started = {
  attemptId: 7, guestToken: 'tok', title: 'Đề mẫu', startedAt: 'x', deadlineAt: 'y', timeLimitSec: 900, remainingSec: 900,
  questions: [gap(1, 'LISTENING', 'a', 1), gap(2, 'LISTENING', 'b', 1), gap(3, 'LISTENING', 'c', 2), choice],
  groups: [
    group(1, { kind: 'FORM', rows: [{ label: 'Name', slot: 'a' }, { label: 'Phone', value: 'so {b}' }] }),
    group(2, { kind: 'TABLE', header: ['Class', 'Note'], rows: [['Pottery', '- Bring {c}']] }),
  ] as Started['groups'],
}
const saved = (over: Partial<Saved> = {}): Saved => ({ attemptId: 7, guestToken: 'tok', submitted: false, started, answers: {}, deadlineMs: Date.now() + 900_000, ...over })
const handlers = {
  '/api/placement/attempts/7/draft': () => json(200, { remainingSec: 800 }),
  '/api/placement/attempts/7/submit': () => json(200, { submitted: true, result: { attemptId: 7, testId: 1, testTitle: 'Đề mẫu', kind: 'IELTS', submittedAt: 'x', overallBand: 4.5, overallLevel: null, skills: {}, recommendedCourse: null } }),
}

async function resume(u: ReturnType<typeof userEvent.setup>) {
  renderAt('/kiem-tra-dau-vao')
  await u.click(await screen.findByRole('button', { name: 'Tiếp tục bài đang làm' }))
}

beforeEach(() => {
  setAccessToken(null)
  localStorage.clear()
})
afterEach(() => vi.restoreAllMocks())

test('lượt lưu trước bản cập nhật (không layout, không groups, không khóa giao diện hoặc khóa hỏng) vẫn mở được', async () => {
  const u = userEvent.setup()
  saveLocal(saved({ started: { ...started, questions: [choice], groups: undefined }, answers: { 30: { choiceId: 2 } } }))
  localStorage.setItem('pps.placement.7.ui', '{hỏng')
  mockApi(handlers)
  await resume(u)
  expect(screen.getByRole('heading', { name: 'Reading Part 1' })).toBeInTheDocument()
  expect(screen.getByRole('radio', { name: /Beta/ })).toHaveAttribute('aria-checked', 'true')
})

test('Enter sang ô kế, ô cuối tới nút sang Part; gõ dấu (IME) thì không nhảy', async () => {
  const u = userEvent.setup()
  saveLocal(saved())
  mockApi(handlers)
  await resume(u)
  const first = screen.getByRole('textbox', { name: 'Câu 1' })
  first.focus()
  fireEvent.keyDown(first, { key: 'Enter', isComposing: true })
  expect(first).toHaveFocus()
  await u.keyboard('{Enter}')
  expect(screen.getByRole('textbox', { name: 'Câu 2' })).toHaveFocus()
  await u.keyboard('{Enter}')
  expect(screen.getByRole('button', { name: 'Sang Listening Part 2' })).toHaveFocus()
})

test('giới thiệu kỹ năng mới một lần; bảng xem lại về đúng câu; đánh dấu còn sau khi tải lại', async () => {
  const u = userEvent.setup()
  saveLocal(saved())
  mockApi(handlers)
  await resume(u)
  await u.type(screen.getByRole('textbox', { name: 'Câu 1' }), 'Anna')
  await u.click(screen.getByRole('button', { name: 'Đánh dấu' }))
  await u.click(screen.getByRole('button', { name: 'Reading 1' }))
  const intro = screen.getByRole('dialog')
  expect(intro).toHaveTextContent('1 part, 1 câu. Bạn vẫn quay lại Listening được.')
  await u.keyboard('{Escape}')
  expect(screen.getByRole('heading', { name: 'Listening Part 1' })).toBeInTheDocument()
  await u.click(screen.getByRole('button', { name: 'Reading 1' }))
  await u.keyboard('{Enter}') // Enter ở thẻ giới thiệu là "Bắt đầu"
  expect(screen.getByRole('heading', { name: 'Reading Part 1' })).toBeInTheDocument()

  await u.click(screen.getByRole('button', { name: 'Nộp bài' }))
  const review = within(screen.getByRole('alertdialog'))
  expect(review.getByRole('heading', { name: 'Còn 3 câu chưa làm' })).toBeInTheDocument()
  expect(review.getByText(/1 câu đang đánh dấu/)).toBeInTheDocument()
  expect(review.getByRole('button', { name: 'Làm câu 2' })).toBeInTheDocument()
  await u.click(review.getByRole('button', { name: 'Câu 1, đã đánh dấu' }))
  expect(screen.getByRole('textbox', { name: 'Câu 1' })).toHaveFocus()
  await u.click(screen.getByRole('button', { name: 'Reading 1' }))
  expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  await u.click(screen.getByRole('button', { name: 'Listening 1' }))

  cleanup()
  await resume(u)
  expect(screen.getByRole('button', { name: 'Câu 1, đã trả lời, đã đánh dấu' })).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Bỏ dấu' })).toHaveAttribute('aria-pressed', 'true')
})

test('màn hẹp: bảng là thẻ, đổi qua lại không mất chữ đang gõ', async () => {
  vi.stubGlobal('matchMedia', (query: string) => ({ matches: query === '(max-width: 767px)', addEventListener() {}, removeEventListener() {} }))
  const u = userEvent.setup()
  saveLocal(saved())
  mockApi(handlers)
  await resume(u)
  await u.click(screen.getByRole('button', { name: 'Listening 2' }))
  expect(screen.queryByRole('table')).not.toBeInTheDocument()
  await u.type(screen.getByRole('textbox', { name: 'Câu 3' }), 'apron')
  await u.click(screen.getByRole('button', { name: 'Xem dạng bảng' }))
  expect(screen.getByRole('table')).toBeInTheDocument()
  expect(screen.getByRole('textbox', { name: 'Câu 3' })).toHaveValue('apron')
  await u.click(screen.getByRole('button', { name: 'Xem dạng thẻ' }))
  expect(screen.getByRole('textbox', { name: 'Câu 3' })).toHaveValue('apron')
  vi.unstubAllGlobals()
})

test.each([
  ['bảng xem lại', 'Nộp bài'],
  ['thẻ chuyển kỹ năng', 'Reading 1'],
])('hết giờ khi %s đang mở vẫn tự nộp và xóa sạch máy', async (_name, opener) => {
  vi.useFakeTimers({ shouldAdvanceTime: true })
  const u = userEvent.setup({ advanceTimers: vi.advanceTimersByTime })
  saveLocal(saved({ deadlineMs: Date.now() + 60_000 }))
  const submit = vi.fn(handlers['/api/placement/attempts/7/submit'])
  mockApi({ ...handlers, '/api/placement/attempts/7/submit': submit })
  await resume(u)
  await u.click(screen.getByRole('button', { name: 'Đánh dấu' }))
  await u.click(screen.getByRole('button', { name: opener }))
  expect(screen.getByRole(opener === 'Nộp bài' ? 'alertdialog' : 'dialog')).toBeInTheDocument()
  await act(() => vi.advanceTimersByTimeAsync(61_000))
  await waitFor(() => expect(submit).toHaveBeenCalledTimes(1))
  expect(await screen.findByRole('heading', { name: 'Bạn đã hoàn thành bài kiểm tra!' })).toBeInTheDocument()
  expect(localStorage.getItem('pps.placement.7.ui')).toBeNull()
  vi.useRealTimers()
})
