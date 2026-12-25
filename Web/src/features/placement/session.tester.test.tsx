import { act, fireEvent, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { json, mockApi, renderAt } from '../../testUtils'
import { buildSkillParts } from './sections'
import { saveLocal, saveResultRef } from './store'
import type { Saved, Started } from './types'

// Tester D-261: điểm ghép API thật ↔ màn làm bài, luồng lỗi, tiếp cận. JSON dưới giữ đúng dạng máy chủ trả (khóa vắng, không null).
const pick = (id: number, skill: string, groupId?: number) => ({ id, skill, ...(groupId ? { groupId } : {}), type: 'CHOICE_ONE', prompt: `Đề ${id}`, choices: [{ id: id * 10, label: 'A', content: 'Alpha' }, { id: id * 10 + 1, label: 'B', content: 'Beta' }] })
const gap = (id: number, slot: string, groupId: number) => ({ id, skill: 'READING', groupId, type: 'GAP_FILL', variant: 'TABLE', prompt: 'p', payload: { slot, mode: 'TYPE' }, choices: [] })
const started = {
  attemptId: 7, guestToken: 'tok', title: 'Đề mẫu', startedAt: 'x', deadlineAt: 'y', timeLimitSec: 900, remainingSec: 900,
  questions: [pick(1, 'READING', 11), gap(2, 'q1', 12), pick(3, 'GRAMMAR'), pick(4, 'READING')],
  groups: [
    { id: 10, title: 'Part', passageHtml: '<p>Bài đọc chung</p>', sortOrder: 0, hasAudio: false },
    { id: 11, title: 'Text 1', sortOrder: 1, hasAudio: false, partId: 10, layout: { kind: 'CARD', style: 'AD', title: '<img src=x onerror=alert(1)>', html: '<p>For sale {q1}</p>' } },
    // Câu của {q2} đã lưu trữ nên không có trong questions.
    { id: 12, title: 'Bảng', sortOrder: 2, hasAudio: false, partId: 10, layout: { kind: 'TABLE', header: ['A', 'B'], rows: [['- <b>x</b>\n- y {q1}', 'còn {q2} đây']] } },
    { id: 13, title: 'Rỗng', sortOrder: 3, hasAudio: false },
  ],
} as unknown as Started
const saved = (over: Partial<Saved> = {}): Saved => ({ attemptId: 7, guestToken: 'tok', submitted: false, started, answers: {}, deadlineMs: Date.now() + 900_000, ...over })
const SUBMIT = '/api/placement/attempts/7/submit'
const result = { attemptId: 7, testId: 1, testTitle: 'Đề mẫu', kind: 'IELTS', submittedAt: 'x', overallBand: 4.5, overallLevel: null, skills: {}, recommendedCourse: null }
const done = () => json(200, { submitted: true, result })
const DONE = 'Bạn đã hoàn thành bài kiểm tra!'
const handlers = { '/api/placement/attempts/7/draft': () => json(200, { remainingSec: 800 }), [SUBMIT]: done }

async function resume(u: ReturnType<typeof userEvent.setup>) {
  renderAt('/kiem-tra-dau-vao')
  await u.click(await screen.findByRole('button', { name: 'Tiếp tục bài đang làm' }))
}

beforeEach(() => {
  setAccessToken(null)
  localStorage.clear()
  sessionStorage.clear()
})
afterEach(() => {
  vi.useRealTimers()
  vi.restoreAllMocks()
})

describe('điểm ghép', () => {
  test('Part cha có bài đọc, con CARD và TABLE; nhóm rỗng, câu lưu trữ, câu không nhóm: mỗi câu đúng một lần', async () => {
    const parts = buildSkillParts(started)
    expect(parts.map((p) => [p.skill, p.no, p.first, p.questions.map((q) => q.id)])).toEqual([['READING', 1, 0, [1, 2]], ['READING', 2, 2, [4]], ['GRAMMAR', 1, 3, [3]]])
    const u = userEvent.setup()
    saveLocal(saved())
    mockApi(handlers)
    await resume(u)
    expect(screen.getByRole('region', { name: 'Bài đọc' })).toHaveTextContent('Bài đọc chung')
    expect(screen.getByRole('article', { name: 'Câu 1' })).toHaveTextContent('Đề 1')
    expect(screen.getAllByRole('textbox', { name: 'Câu 2' })).toHaveLength(1)
    // CARD không có chỗ trống: {q1} là chữ, tiêu đề và ô bảng không thành HTML.
    const card = screen.getByRole('region', { name: '<img src=x onerror=alert(1)>' })
    expect(card).toHaveTextContent('For sale {q1}')
    expect(card.querySelector('img')).toBeNull()
    expect(screen.getByRole('table')).toHaveTextContent('<b>x</b>')
  })

  test('localStorage có started nhưng không có câu nào: không trắng trang', async () => {
    const u = userEvent.setup()
    vi.spyOn(console, 'error').mockImplementation(() => {})
    saveLocal(saved({ started: { ...started, questions: [], groups: [] } }))
    mockApi(handlers)
    await resume(u)
    expect(document.body.textContent).not.toBe('')
    expect(screen.queryByText(/Unexpected Application Error/)).not.toBeInTheDocument()
  })

  test('khóa giao diện sai kiểu dữ liệu, Part không còn tồn tại: về Part đầu', async () => {
    const u = userEvent.setup()
    saveLocal(saved())
    localStorage.setItem('pps.placement.7.ui', JSON.stringify({ partKey: 'g999:X', flags: { a: 1 }, introSeen: 'READING' }))
    mockApi(handlers)
    await resume(u)
    expect(screen.getByRole('heading', { name: 'Reading Part 1' })).toBeInTheDocument()
  })
})

describe('luồng lỗi', () => {
  test('hết giờ khi hộp rời bài đang mở vẫn tự nộp đúng một lần', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    const u = userEvent.setup({ advanceTimers: vi.advanceTimersByTime })
    saveLocal(saved({ deadlineMs: Date.now() + 60_000 }))
    const submit = vi.fn(handlers[SUBMIT])
    mockApi({ ...handlers, [SUBMIT]: submit })
    await resume(u)
    await u.click(screen.getByRole('button', { name: /Rời bài kiểm tra/ }))
    await act(() => vi.advanceTimersByTimeAsync(61_000))
    expect(await screen.findByRole('heading', { name: DONE })).toBeInTheDocument()
    expect(submit).toHaveBeenCalledTimes(1)
  })

  test('mất mạng lúc nộp từ bảng xem lại: bảng báo chờ, có mạng thì nộp đủ câu trả lời', async () => {
    const u = userEvent.setup()
    saveLocal(saved({ answers: { 1: { choiceId: 11 } } }))
    let down = true
    const submit = vi.fn(() => {
      if (down) throw new TypeError('Failed to fetch')
      return done()
    })
    mockApi({ ...handlers, [SUBMIT]: submit })
    await resume(u)
    await u.click(screen.getByRole('button', { name: 'Nộp bài' }))
    await u.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Vẫn nộp' }))
    expect(await within(screen.getByRole('alertdialog')).findByRole('status')).toHaveTextContent('Mất mạng')
    await u.keyboard('{Escape}') // đang nộp thì không đóng được
    expect(screen.getByRole('alertdialog')).toBeInTheDocument()
    down = false
    fireEvent(window, new Event('online'))
    expect(await screen.findByRole('heading', { name: DONE })).toBeInTheDocument()
    expect(submit).toHaveBeenCalledTimes(2)
  })

  test('đã nộp ở tab khác: nháp bị từ chối thì sang bước lấy kết quả, dọn khóa giao diện', async () => {
    const u = userEvent.setup()
    saveLocal(saved())
    const closed = () => json(409, { error: { code: 'attempt_already_submitted', message: 'x' } })
    mockApi({ '/api/placement/attempts/7/draft': closed, [SUBMIT]: closed, '/api/placement/attempts/7': () => json(200, { status: 'SUBMITTED', remainingSec: 0, result }) })
    await resume(u)
    await u.click(screen.getByRole('button', { name: 'Đánh dấu' }))
    await u.click(screen.getByRole('radio', { name: /Beta/ }))
    expect(await screen.findByRole('heading', { name: DONE }, { timeout: 4000 })).toBeInTheDocument()
    expect(localStorage.getItem('pps.placement.7.ui')).toBeNull()
  })

  test('máy chủ báo lỗi khi nộp: hiện lỗi trong bảng, nộp lại được', async () => {
    const u = userEvent.setup()
    saveLocal(saved())
    let n = 0
    mockApi({ ...handlers, [SUBMIT]: () => (n++ ? done() : json(500, { error: { code: 'internal', message: 'x' } })) })
    await resume(u)
    await u.click(screen.getByRole('button', { name: 'Nộp bài' }))
    const box = within(screen.getByRole('alertdialog'))
    await u.click(box.getByRole('button', { name: 'Vẫn nộp' }))
    expect(await box.findByRole('alert')).toBeInTheDocument()
    await u.click(box.getByRole('button', { name: 'Vẫn nộp' }))
    expect(await screen.findByRole('heading', { name: DONE })).toBeInTheDocument()
  })
})

describe('quá giờ', () => {
  test('tiếp tục bài đã quá giờ thì tự nộp và ra kết quả', async () => {
    const u = userEvent.setup()
    saveLocal(saved({ deadlineMs: Date.now() - 60_000 }))
    saveResultRef({ attemptId: 7, guestToken: 'tok' }) // cùng tab với lúc làm bài
    const submit = vi.fn(done)
    mockApi({ ...handlers, [SUBMIT]: submit })
    await resume(u)
    expect(await screen.findByRole('heading', { name: DONE })).toBeInTheDocument()
    expect(submit).toHaveBeenCalledTimes(1)
  })
})

describe('tiếp cận', () => {
  test('đóng bảng xem lại bằng Escape thì focus về nút đã mở', async () => {
    const u = userEvent.setup()
    saveLocal(saved())
    mockApi(handlers)
    await resume(u)
    const opener = screen.getByRole('button', { name: 'Nộp bài' })
    await u.click(opener)
    await u.keyboard('{Escape}')
    expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument()
    expect(opener).toHaveFocus()
  })

  test('sang Part khác bằng bàn phím: focus không rơi về body', async () => {
    const u = userEvent.setup()
    saveLocal(saved())
    mockApi(handlers)
    await resume(u)
    screen.getByRole('button', { name: 'Sang Reading Part 2' }).focus()
    await u.keyboard('{Enter}')
    expect(screen.getByRole('heading', { name: 'Reading Part 2' })).toBeInTheDocument()
    expect(document.body).not.toHaveFocus()
  })

  test('dưới 1 phút đồng hồ vẫn đổi màu cảnh báo như trước', async () => {
    const u = userEvent.setup()
    saveLocal(saved({ deadlineMs: Date.now() + 40_000 }))
    mockApi(handlers)
    await resume(u)
    const timer = screen.getByRole('timer')
    await waitFor(() => expect(timer).toHaveClass('text-danger-fg'))
    expect(timer.className).not.toMatch(/!text-ink|!bg-transparent/) // lớp ưu tiên đè mất màu cảnh báo
  })
})
