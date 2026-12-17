import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'
import type { Bank } from '../practice/types'
import { buildParts, isIeltsBank, navState } from './parts'

const mcq = (id: number, prompt: string, groupId: number) => ({
  id, type: 'CHOICE_ONE', prompt, payload: {}, groupId,
  choices: [{ id: id * 10 + 1, label: 'A', content: `Đúng ${id}` }, { id: id * 10 + 2, label: 'B', content: `Sai ${id}` }],
})
const bank = (extra: Partial<Bank> = {}): Bank => ({
  id: 7, title: 'Reading 1', lessonId: null, isTrial: false, mode: 'PRACTICE', timeLimitSec: 600, skill: 'READING', ielts: true,
  questions: [mcq(1, 'Câu một?', 1), mcq(2, 'Câu hai?', 1), mcq(3, 'Câu ba?', 2)],
  groups: [
    { id: 2, title: 'Passage Hai', instruction: 'Chọn B', passageHtml: '<p>Nội dung hai</p>', sortOrder: 1, hasAudio: false, audioDurationMs: null },
    { id: 1, title: 'Passage Một', instruction: 'Chọn A', passageHtml: '<p>Nội dung một</p>', sortOrder: 0, hasAudio: false, audioDurationMs: null },
  ],
  ...extra,
})
const result = {
  id: 9, bankId: 7, score: 2, maxScore: 3,
  results: [
    { questionId: 1, isCorrect: true, correctAnswer: { choiceId: 11 }, explanation: 'Vì đoạn A.' },
    { questionId: 2, isCorrect: false, correctAnswer: { choiceId: 21 }, explanation: 'Xem đoạn B.' },
    { questionId: 3, isCorrect: true, correctAnswer: { choiceId: 31 } },
  ],
  bands: { skills: { READING: { correct: 2, total: 3, percent: 66.66, band: 6.5 } }, overall: 6.5, gradingPending: false },
}
const hints = [{ questionId: 1, hints: [{ id: 1, content: 'Tìm từ khóa', detail: 'Chi tiết dài' }] }]

function wire(mode: 'PRACTICE' | 'EXAM', over: Record<string, (b: unknown) => Response> = {}, b = bank()) {
  return mockApi({
    '/api/auth/refresh': () => json(200, auth),
    '/api/banks/7': () => json(200, b),
    '/api/me/attempts?bankId=7&open=true&limit=1': () => json(200, { data: [] }),
    '/api/banks/7/attempts': () => json(201, { id: 9, bankId: 7, startedAt: 'x', timeLimitSec: 600, mode }),
    '/api/attempts/9/progress': () => json(200, { attemptId: 9, paused: false, remainingSec: 600, mode }),
    '/api/attempts/9/hints': () => json(200, hints),
    '/api/attempts/9/draft': () => json(200, { attemptId: 9, paused: false, mode }),
    '/api/attempts/9/submit': () => json(200, { id: 9, bankId: 7 }),
    '/api/attempts/9': () => json(200, result),
    ...over,
  })
}

describe('parts', () => {
  test('chia theo nhóm đúng thứ tự sortOrder, câu lẻ thành phần cuối', () => {
    const { parts, ordered } = buildParts(bank({ questions: [...bank().questions, { id: 4, type: 'CHOICE_ONE', prompt: 'Lẻ', payload: {} }] }))
    expect(parts.map((p) => [p.key, p.first, p.questions.length])).toEqual([['g1', 0, 2], ['g2', 2, 1], ['rest', 3, 1]])
    expect(ordered.map((q) => q.id)).toEqual([1, 2, 3, 4])
  })
  test('Phần: nhóm con gom vào Phần theo sortOrder, câu trực tiếp trước; partId lạc thành cấp trên (D-182)', () => {
    const g = (id: number, sortOrder: number, partId?: number) => ({ id, title: null, instruction: null, passageHtml: null, sortOrder, hasAudio: false, audioDurationMs: null, partId })
    const { parts, ordered } = buildParts(bank({
      questions: [mcq(1, 'a', 11), mcq(2, 'b', 10), mcq(3, 'c', 12), mcq(4, 'd', 13)],
      groups: [g(11, 2, 10), g(10, 0), g(12, 1, 10), g(13, 3, 99)],
    }))
    expect(parts.map((p) => [p.key, p.first, p.sections.map((s) => [s.group?.id, s.first, s.questions.length])])).toEqual([
      ['g10', 0, [[10, 0, 1], [12, 1, 1], [11, 2, 1]]],
      ['g13', 3, [[13, 3, 1]]],
    ])
    expect(ordered.map((q) => q.id)).toEqual([2, 3, 1, 4])
  })
  test('khung IELTS chỉ cho bộ thuộc khóa IELTS (D-161) có skill đọc/nghe/viết/nói', () => {
    for (const skill of ['READING', 'LISTENING', 'WRITING', 'SPEAKING'] as const) expect(isIeltsBank({ skill, ielts: true })).toBe(true)
    expect(isIeltsBank({ skill: 'READING' })).toBe(false) // khóa không có cờ
    expect(isIeltsBank({ skill: 'READING', ielts: false })).toBe(false)
    expect(isIeltsBank({ skill: 'GRAMMAR_VOCAB', ielts: true })).toBe(false)
    expect(isIeltsBank({ ielts: true })).toBe(false)
  })
  test('đánh dấu xem lại ưu tiên hơn đã trả lời', () => {
    expect(navState(true, true)).toBe('flagged')
    expect(navState(true, false)).toBe('answered')
    expect(navState(false, false)).toBe('empty')
  })
})

describe('khung thi IELTS', () => {
  beforeEach(() => setAccessToken('t'))

  test('PracticePage chuyển bộ IELTS sang /ielts, vào là làm ngay, không hộp chọn chế độ và không gửi mode (D-155)', async () => {
    const calls = wire('EXAM')
    let body: unknown
    mockApiBody((b) => { body = b })
    const router = renderAt('/bai-tap/7')
    await userEvent.click(await screen.findByRole('button', { name: 'Bắt đầu' }))
    expect(await screen.findByRole('article', { name: 'Câu 1' })).toBeInTheDocument()
    expect(router.state.location.pathname).toBe('/ielts/7')
    expect(screen.queryByRole('radiogroup', { name: 'Chế độ làm bài' })).not.toBeInTheDocument()
    expect(body).toEqual({})
    expect(calls).toContain('/api/banks/7/attempts')
  })

  test('mở trang không có lượt dở: hiện màn bắt đầu, chưa tạo lượt', async () => {
    const calls = wire('EXAM')
    renderAt('/ielts/7')
    expect(await screen.findByRole('button', { name: 'Bắt đầu' })).toBeInTheDocument()
    expect(calls).not.toContain('/api/banks/7/attempts')
  })

  test('Luyện tập: tạm dừng, Cam gợi ý theo câu, popup gợi ý dài, thu gọn', async () => {
    wire('PRACTICE')
    renderAt('/ielts/7')
    await userEvent.click(await screen.findByRole('button', { name: 'Bắt đầu' }))
    await screen.findByRole('article', { name: 'Câu 1' })
    expect(screen.queryByText('Tìm từ khóa')).not.toBeInTheDocument() // D-163: Cam không tự mở
    expect(screen.getByRole('button', { name: 'Tạm dừng' })).toBeInTheDocument()
    await userEvent.click(await screen.findByRole('button', { name: 'Hỏi Cam' }))
    expect(screen.getByText('Tìm từ khóa')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Xem chi tiết' }))
    expect(within(screen.getByRole('alertdialog')).getByText('Chi tiết dài')).toBeInTheDocument()
    await userEvent.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Đóng' }))
    await userEvent.click(screen.getByRole('button', { name: 'Thu gọn Cam' }))
    expect(screen.queryByText('Tìm từ khóa')).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Phần sau' })) // sang câu 3, không có gợi ý
    expect(screen.queryByRole('complementary', { name: 'Cam gợi ý' })).not.toBeInTheDocument()
  })

  test('bố cục ngang điện thoại: hai cột cuộn riêng, thanh gọn, không có tab và nút Xem bài đọc (US-508)', async () => {
    wire('PRACTICE')
    renderAt('/ielts/7')
    await userEvent.click(await screen.findByRole('button', { name: 'Bắt đầu' }))
    const q = await screen.findByRole('article', { name: 'Câu 1' })
    expect(screen.queryByRole('button', { name: 'Xem bài đọc' })).not.toBeInTheDocument()
    expect(screen.getByRole('tablist', { name: 'Bài đọc và câu hỏi' })).toHaveClass('land:hidden')
    expect(q.closest('div[class*="land:overflow-y-auto"]')).not.toBeNull()
    expect(q.closest('.grid')).toHaveClass('land:grid-cols-2')
    expect(screen.getByRole('navigation', { name: 'Điều hướng câu' })).toHaveClass('land:static')
    expect(screen.getByRole('banner')).toHaveClass('land:h-12')
  })

  test('mobile dọc: hai tab Bài đọc | Câu hỏi đổi cột hiện, không còn nút Xem bài đọc (Figma 283:931)', async () => {
    wire('PRACTICE')
    renderAt('/ielts/7')
    await userEvent.click(await screen.findByRole('button', { name: 'Bắt đầu' }))
    const questions = (await screen.findByRole('article', { name: 'Câu 1' })).closest('#ielts-panel-questions')!
    const passage = screen.getByText('Nội dung một').closest('#ielts-panel-passage')!
    expect(screen.queryByRole('button', { name: 'Xem bài đọc' })).not.toBeInTheDocument()
    expect(screen.getByRole('tab', { name: 'Câu hỏi' })).toHaveAttribute('aria-selected', 'true')
    expect(passage).toHaveClass('hidden')
    await userEvent.click(screen.getByRole('tab', { name: 'Bài đọc' }))
    expect(passage).not.toHaveClass('hidden')
    expect(questions).toHaveClass('hidden')
    expect(screen.getByRole('heading', { name: 'Trắc nghiệm một đáp án' })).toBeInTheDocument()
  })

  test('điện thoại ngang: Xem lại trước khi nộp là popup Làm tiếp / Nộp bài (Figma 283:5899)', async () => {
    vi.stubGlobal('matchMedia', (q: string) => ({ matches: q.includes('max-height: 500px'), addEventListener() {}, removeEventListener() {} }))
    wire('PRACTICE')
    renderAt('/ielts/7')
    await userEvent.click(await screen.findByRole('button', { name: 'Bắt đầu' }))
    await userEvent.click(await screen.findByRole('button', { name: 'Xem lại' }))
    const dlg = await screen.findByRole('dialog', { name: 'Xem lại trước khi nộp' })
    await userEvent.click(within(dlg).getByRole('button', { name: 'Làm tiếp' }))
    expect(await screen.findByRole('article', { name: 'Câu 1' })).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Xem lại' }))
    await userEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Nộp bài' }))
    expect(await screen.findByRole('alertdialog')).toBeInTheDocument()
    vi.unstubAllGlobals()
  })

  test('Xem lại toàn trang đưa focus vào tiêu đề; popup ngang giữ Tab trong hộp, Esc đóng và trả focus', async () => {
    wire('PRACTICE')
    renderAt('/ielts/7')
    await userEvent.click(await screen.findByRole('button', { name: 'Bắt đầu' }))
    await userEvent.click(await screen.findByRole('button', { name: 'Nộp bài' }))
    expect(await screen.findByRole('heading', { name: 'Xem lại trước khi nộp' })).toHaveFocus()
    await userEvent.click(screen.getByRole('button', { name: '‹ Quay lại bài' }))
    vi.stubGlobal('matchMedia', (q: string) => ({ matches: q.includes('max-height: 500px'), addEventListener() {}, removeEventListener() {} }))
    await userEvent.click(await screen.findByRole('button', { name: /Nộp bài|Xem lại/ }))
    const dlg = await screen.findByRole('dialog', { name: 'Xem lại trước khi nộp' })
    expect(within(dlg).getByRole('button', { name: 'Đóng' })).toHaveFocus()
    await userEvent.tab({ shift: true })
    expect(within(dlg).getByRole('button', { name: 'Nộp bài' })).toHaveFocus() // vòng về cuối, không thoát hộp
    await userEvent.tab()
    expect(within(dlg).getByRole('button', { name: 'Đóng' })).toHaveFocus()
    await userEvent.keyboard('{Escape}')
    await waitFor(() => expect(screen.getByRole('button', { name: 'Xem lại' })).toHaveFocus())
    vi.unstubAllGlobals()
  })

  test('Mô phỏng thi: không tạm dừng, không gọi gợi ý', async () => {
    const calls = wire('EXAM')
    renderAt('/ielts/7')
    await userEvent.click(await screen.findByRole('button', { name: 'Bắt đầu' }))
    await screen.findByRole('article', { name: 'Câu 1' })
    expect(screen.queryByRole('button', { name: 'Tạm dừng' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Hỏi Cam' })).not.toBeInTheDocument()
    expect(screen.getByRole('timer')).toHaveTextContent('10:00')
    expect(calls).not.toContain('/api/attempts/9/hints')
  })

  test('Luyện tập có thử lại: kiểm tra sai từ lần 2 mở Cam với gợi ý câu, Mô phỏng thi không có nút Kiểm tra (D-150)', async () => {
    const calls: unknown[] = []
    wire('PRACTICE', {
      '/api/attempts/9/progress': () => json(200, { attemptId: 9, paused: false, remainingSec: 600, mode: 'PRACTICE', retry: { maxRetries: 2, hintAfterWrong: 2, checks: [] } }),
      '/api/attempts/9/questions/1/check': (b) => { calls.push(b); return json(200, { questionId: 1, correct: false, checksLeft: 1, wrongCount: 2 }) },
    })
    renderAt('/ielts/7')
    await userEvent.click(await screen.findByRole('button', { name: 'Bắt đầu' }))
    const q1 = await screen.findByRole('article', { name: 'Câu 1' })
    await userEvent.click(within(q1).getByRole('radio', { name: /Sai 1/ }))
    await userEvent.click(within(q1).getByRole('button', { name: 'Kiểm tra' }))
    expect(calls).toEqual([{ answer: { choiceId: 12 } }])
    expect(await screen.findByRole('region', { name: 'Gợi ý của Cam' })).toHaveTextContent('Cần sửa, thử lại nhé')
    expect(screen.getByText('Tìm từ khóa')).toBeInTheDocument()
  })

  test('Mô phỏng thi không có nút Kiểm tra dù bộ là PRACTICE', async () => {
    wire('EXAM')
    renderAt('/ielts/7')
    await userEvent.click(await screen.findByRole('button', { name: 'Bắt đầu' }))
    await screen.findByRole('article', { name: 'Câu 1' })
    expect(screen.queryByRole('button', { name: 'Kiểm tra' })).not.toBeInTheDocument()
  })

  test('điều hướng câu đổi phần, đánh dấu, xem lại, xác nhận rồi nộp và xem band', async () => {
    const calls = wire('PRACTICE')
    renderAt('/ielts/7')
    await userEvent.click(await screen.findByRole('button', { name: 'Bắt đầu' }))
    expect(await screen.findByText('Nội dung một')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('radio', { name: /Đúng 1/ }))
    expect(screen.queryByRole('button', { name: 'Câu 3' })).not.toBeInTheDocument() // thanh chỉ có số câu của Passage đang làm
    await userEvent.click(screen.getByRole('button', { name: 'Phần sau' }))
    expect(await screen.findByText('Nội dung hai')).toBeInTheDocument() // sang Passage 2
    expect(screen.getByRole('article', { name: 'Câu 3' })).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Câu đã đánh dấu' }))
    await userEvent.click(screen.getByRole('button', { name: 'Đánh dấu câu 3' }))
    expect(screen.getByRole('button', { name: 'Bỏ đánh dấu câu 3' })).toHaveAttribute('aria-pressed', 'true')
    expect(screen.getByRole('button', { name: 'Đến câu 3' })).toBeInTheDocument()
    await userEvent.keyboard('{Escape}')
    expect(screen.queryByRole('group', { name: 'Danh sách câu đã đánh dấu' })).not.toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Nộp bài' }))
    expect(await screen.findByRole('heading', { name: 'Xem lại trước khi nộp' })).toBeInTheDocument()
    expect(screen.getByText('1 Đã trả lời · 1 Xem lại · 1 Chưa trả lời')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Câu 2' })) // quay lại bài làm ở câu 2
    expect(await screen.findByRole('article', { name: 'Câu 2' })).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Nộp bài' }))
    await userEvent.click(await screen.findByRole('button', { name: 'Xác nhận nộp' }))
    await userEvent.click(within(await screen.findByRole('alertdialog')).getByRole('button', { name: 'Làm tiếp' }))
    expect(calls).not.toContain('/api/attempts/9/submit') // chưa xác nhận thì chưa nộp
    await userEvent.click(screen.getByRole('button', { name: 'Xác nhận nộp' }))
    await userEvent.click(within(await screen.findByRole('alertdialog')).getByRole('button', { name: 'Xác nhận' }))

    expect(await screen.findByText('2/3 câu đúng')).toBeInTheDocument()
    expect(screen.getByLabelText('Band')).toHaveTextContent('6.5')
    expect(screen.getByText('Vì đoạn A.')).toBeInTheDocument()
    expect(screen.getByText('Đáp án: A. Đúng 1')).toBeInTheDocument()
  })

  test('có lượt dở thì làm tiếp với nháp, không tạo lượt mới', async () => {
    const calls = wire('PRACTICE', {
      '/api/me/attempts?bankId=7&open=true&limit=1': () => json(200, { data: [{ id: 9, bankId: 7, startedAt: 'x' }] }),
      '/api/attempts/9/progress': () => json(200, { attemptId: 9, paused: false, remainingSec: 300, mode: 'PRACTICE', answers: [{ questionId: 1, answer: { choiceId: 11 } }] }),
    })
    renderAt('/ielts/7')
    expect(await screen.findByRole('radio', { name: /Đúng 1/ })).toHaveAttribute('aria-checked', 'true')
    expect(calls).not.toContain('/api/banks/7/attempts')
  })

  test('lỗi tải bộ bài có nút thử lại', async () => {
    mockApi({ '/api/auth/refresh': () => json(200, auth), '/api/banks/7': () => json(500, { error: { code: 'X', message: 'Lỗi máy chủ' } }) })
    renderAt('/ielts/7')
    expect(await screen.findByRole('button', { name: /Thử lại/ })).toBeInTheDocument()
  })

  test('bộ ngoài phạm vi IELTS quay về màn luyện tập cũ', async () => {
    wire('PRACTICE', {}, bank({ skill: 'GRAMMAR_VOCAB' }))
    const router = renderAt('/ielts/7')
    await screen.findByRole('button', { name: 'Bắt đầu' })
    expect(router.state.location.pathname).toBe('/bai-tap/7')
  })

  test('bộ Luyện ép: nộp xong hiện kết quả Luyện ép (không band), nhấn vào phần để làm lại gửi partIds', async () => {
    const parts = [
      { groupId: 1, title: 'Passage Một', correct: 0, total: 2, passPct: 70, passed: false, inAttempt: true },
      { groupId: 2, title: 'Passage Hai', correct: 1, total: 1, passPct: 70, passed: true, inAttempt: true },
    ]
    const bodies: unknown[] = []
    const calls = wire('PRACTICE', {
      '/api/attempts/9': () => json(200, { id: 9, bankId: 7, submittedAt: 'x', forced: { correctCount: 1, totalCount: 3, percent: 33, passed: false, parts, attemptNo: 1, hintEveryN: 3 } }),
      '/api/banks/7/attempts': (body) => {
        bodies.push(body)
        return json(201, { id: 9, bankId: 7, startedAt: 'x', timeLimitSec: 600, mode: 'PRACTICE' })
      },
    })
    renderAt('/ielts/7')
    await userEvent.click(await screen.findByRole('button', { name: 'Bắt đầu' }))
    await userEvent.click(await screen.findByRole('button', { name: 'Nộp bài' }))
    await userEvent.click(await screen.findByRole('button', { name: 'Xác nhận nộp' }))
    await userEvent.click(within(await screen.findByRole('alertdialog')).getByRole('button', { name: 'Xác nhận' }))
    expect(await screen.findByText('Chưa đạt yêu cầu')).toBeInTheDocument()
    expect(screen.queryByLabelText('Band')).toBeNull()
    await userEvent.click(screen.getByRole('button', { name: /Passage Một/ }))
    expect(await screen.findByRole('article', { name: 'Câu 1' })).toBeInTheDocument()
    expect(bodies).toEqual([{}, { partIds: [1] }])
    expect(calls.filter((c) => c === '/api/banks/7').length).toBeGreaterThanOrEqual(3) // tải lại sau mỗi lượt mở
  })
})

// Bắt thân request POST bắt đầu lượt (mockApi chỉ giữ đường dẫn).
function mockApiBody(onBody: (b: unknown) => void) {
  const inner = globalThis.fetch
  vi.stubGlobal('fetch', async (url: string, init?: RequestInit) => {
    if (url === '/api/banks/7/attempts') onBody(init?.body ? JSON.parse(String(init.body)) : undefined)
    return inner(url, init)
  })
}
