import { act, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { onTestFinished } from 'vitest'
import { setAccessToken } from '../../lib/api'
import { apiError, auth, json, mockApi, renderAt } from '../../testUtils'
import type { Bank, CheckState, Progress } from './types'

// D-150, D-163 (FR-EX-04): thử lại; Cam chỉ tự mở từ lần sai thứ 2, hết lượt thì hiện đáp án và giải thích.
const bank = (mode: 'PRACTICE' | 'EXAM' = 'PRACTICE', hints = true): Bank => ({
  id: 7, title: 'Bộ 1', lessonId: 1, isTrial: false, mode, timeLimitSec: null,
  questions: [{
    id: 1, type: 'CHOICE_ONE', prompt: 'Chọn', payload: {},
    choices: [{ id: 5, label: 'A', content: 'So' }, { id: 6, label: 'B', content: 'But' }],
    hints: hints ? [{ id: 1, content: 'Nghĩ về quan hệ nguyên nhân', detail: null }] : [],
  }],
})
const retry = (checks: CheckState[] = []): Progress => ({ attemptId: 9, paused: false, retry: { maxRetries: 2, hintAfterWrong: 2, checks } })

function observeMotion(reduced: boolean) {
  const animate = vi.fn(() => ({ cancel: vi.fn() }))
  const existing = Object.getOwnPropertyDescriptor(Element.prototype, 'animate')
  Object.defineProperty(Element.prototype, 'animate', { value: animate, configurable: true })
  const hidden = vi.spyOn(document, 'hidden', 'get').mockReturnValue(false)
  vi.stubGlobal('matchMedia', (query: string) => ({ matches: reduced && query.includes('prefers-reduced-motion') }))
  onTestFinished(() => {
    if (existing) Object.defineProperty(Element.prototype, 'animate', existing)
    else Reflect.deleteProperty(Element.prototype, 'animate')
    hidden.mockRestore()
    vi.unstubAllGlobals()
  })
  return animate
}

describe('thử lại kèm gợi ý', () => {
  beforeEach(() => setAccessToken('t'))
  const wire = (progress: Progress, check: CheckState | Response | ((call: number) => CheckState), b = bank()) => {
    const calls: unknown[] = []
    mockApi({
      '/api/auth/refresh': () => json(200, auth),
      '/api/banks/7': () => json(200, b),
      '/api/me/attempts?bankId=7&open=true&limit=1': () => json(200, { data: [{ id: 9, bankId: 7, startedAt: 'x' }] }),
      '/api/attempts/9/progress': () => json(200, progress),
      '/api/attempts/9/questions/1/check': (body) => {
        calls.push(body)
        return check instanceof Response ? check : json(200, typeof check === 'function' ? check(calls.length) : check)
      },
    })
    return calls
  }

  test('thanh số câu chỉ đổi màu theo kết quả kiểm tra, kể cả khi sửa từ sai thành đúng', async () => {
    const calls = wire(retry(), (call) => ({ questionId: 1, correct: call === 2, checksLeft: 2, wrongCount: 1 }))
    renderAt('/bai-tap/7')
    await userEvent.click(await screen.findByRole('radio', { name: /But/ }))
    const navigation = within(screen.getByRole('navigation', { name: 'Điều hướng câu hỏi' }))
    const number = navigation.getByRole('button', { name: /^Câu 1\b/ })
    const numberFace = within(number).getByText('1')
    expect(number).toHaveAccessibleName('Câu 1, đã làm')
    expect(numberFace).not.toHaveClass('bg-success-bg')
    expect(numberFace).not.toHaveClass('bg-danger-bg')
    await userEvent.click(screen.getByRole('button', { name: 'Kiểm tra' }))
    const question = screen.getByRole('article', { name: 'Câu 1' })
    expect(await within(question).findByText('Cần sửa, thử lại nhé')).toHaveClass('sr-only')
    expect(question).toHaveAttribute('data-check-result', 'incorrect')
    expect(number).toHaveAccessibleName('Câu 1, sai')
    expect(numberFace).toHaveClass('bg-danger-bg')
    expect(within(question).queryByText(/^[×✕]$/)).not.toBeInTheDocument()
    expect(calls).toEqual([{ answer: { choiceId: 6 } }])
    expect(screen.queryByRole('region', { name: 'Gợi ý của Cam' })).not.toBeInTheDocument()
    expect(screen.queryByText('Đáp án đúng:')).not.toBeInTheDocument()
    expect(screen.getByRole('radio', { name: /So/ })).toBeEnabled()
    await userEvent.click(screen.getByRole('radio', { name: /So/ }))
    await userEvent.click(screen.getByRole('button', { name: 'Kiểm tra' }))
    expect(await within(question).findByText('Đúng rồi!')).toHaveClass('sr-only')
    expect(question).toHaveAttribute('data-check-result', 'correct')
    expect(number).toHaveAccessibleName('Câu 1, đúng')
    expect(numberFace).toHaveClass('bg-success-bg')
    expect(numberFace).not.toHaveClass('bg-danger-bg')
    expect(calls).toEqual([{ answer: { choiceId: 6 } }, { answer: { choiceId: 5 } }])
  })

  test('sai lần thứ 2 còn lượt: Cam tự mở với gợi ý', async () => {
    const calls = wire(retry(), { questionId: 1, correct: false, checksLeft: 1, wrongCount: 2 })
    renderAt('/bai-tap/7')
    await screen.findByRole('radio', { name: /But/ })
    expect(screen.queryByRole('button', { name: 'Kiểm tra' })).not.toBeInTheDocument() // chưa chọn đáp án: chỉ có Bỏ qua/Nộp bài
    await userEvent.click(screen.getByRole('radio', { name: /But/ }))
    await userEvent.click(screen.getByRole('button', { name: 'Kiểm tra' }))
    expect(calls).toEqual([{ answer: { choiceId: 6 } }])
    const cam = await screen.findByRole('region', { name: 'Gợi ý của Cam' })
    expect(cam).toHaveTextContent('Chưa đúng, thử lại nhé (còn 1 lượt).')
    expect(cam).toHaveTextContent('Nghĩ về quan hệ nguyên nhân')
    expect(screen.getByRole('radio', { name: /So/ })).toBeEnabled() // còn lượt: sửa được
  })

  // D-190: một nút chính ở thanh dưới đổi theo trạng thái; không còn nút Kiểm tra trong thẻ câu hay "Câu trước".
  test('nút chính: Kiểm tra → (sai còn lượt vẫn Kiểm tra) → Câu tiếp khi đúng → Nộp bài ở câu cuối', async () => {
    const two = bank()
    two.questions.push({ ...two.questions[0], id: 2, prompt: 'Chọn tiếp', hints: [] })
    wire(retry(), (call) => ({ questionId: 1, correct: call === 2, checksLeft: 2, wrongCount: 1 }), two)
    renderAt('/bai-tap/7')
    await userEvent.click(await screen.findByRole('radio', { name: /But/ }))
    expect(screen.queryByRole('button', { name: 'Câu trước' })).not.toBeInTheDocument()
    expect(within(screen.getByRole('article', { name: 'Câu 1' })).queryByRole('button', { name: 'Kiểm tra' })).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Kiểm tra' }))
    await screen.findByText('Cần sửa, thử lại nhé')
    expect(screen.getByRole('button', { name: 'Kiểm tra' })).toBeEnabled() // sai còn lượt: sửa rồi kiểm tra lại
    expect(screen.queryByRole('button', { name: 'Câu tiếp' })).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('radio', { name: /So/ }))
    await userEvent.click(screen.getByRole('button', { name: 'Kiểm tra' }))
    await screen.findByText('Đúng rồi!')
    await userEvent.click(screen.getByRole('button', { name: 'Câu tiếp' }))
    expect(await screen.findByRole('article', { name: 'Câu 2' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Kiểm tra' })).not.toBeInTheDocument() // câu 2 chưa chọn
    expect(screen.getByRole('button', { name: 'Nộp bài' })).toBeEnabled() // bỏ trống câu cuối vẫn nộp được
  })

  test('nút chính: sai hết lượt thì thành Câu tiếp; câu cuối đã đúng thì thành Nộp bài', async () => {
    const two = bank()
    two.questions.push({ ...two.questions[0], id: 2, prompt: 'Chọn tiếp', hints: [] })
    wire(retry([{ questionId: 2, correct: true, checksLeft: 1, wrongCount: 1 }]), { questionId: 1, correct: false, checksLeft: 0, wrongCount: 3, correctAnswer: { choiceId: 5 } }, two)
    renderAt('/bai-tap/7')
    await userEvent.click(await screen.findByRole('radio', { name: /But/ }))
    await userEvent.click(screen.getByRole('button', { name: 'Kiểm tra' }))
    await userEvent.click(await screen.findByRole('button', { name: 'Câu tiếp' }))
    expect(await screen.findByRole('button', { name: 'Nộp bài' })).toBeEnabled()
    expect(screen.queryByRole('button', { name: 'Kiểm tra' })).not.toBeInTheDocument()
  })

  test('hết lượt mà vẫn sai: khóa câu, hiện đáp án đúng và giải thích ở Cam (không làm resize card)', async () => {
    wire(retry(), { questionId: 1, correct: false, checksLeft: 0, wrongCount: 3, correctAnswer: { choiceId: 5 }, explanation: 'Vì quan hệ nhân quả' })
    renderAt('/bai-tap/7')
    await userEvent.click(await screen.findByRole('radio', { name: /But/ }))
    await userEvent.click(screen.getByRole('button', { name: 'Kiểm tra' }))
    const cam = await screen.findByRole('region', { name: 'Gợi ý của Cam' })
    expect(within(cam).getByText('Đáp án đúng:')).toBeInTheDocument()
    expect(within(cam).getByText('A. So')).toBeInTheDocument()
    expect(within(cam).getByText('Vì quan hệ nhân quả')).toBeInTheDocument()
    expect(within(screen.getByRole('article', { name: 'Câu 1' })).queryByText('Đáp án đúng:')).not.toBeInTheDocument()
    expect(screen.queryByText(/màn kết quả/)).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Kiểm tra' })).not.toBeInTheDocument()
    expect(screen.getByRole('radio', { name: /So/ })).toBeDisabled()
  })

  test('MATCH Cách A: giữ lựa chọn khi còn lượt, hiện đáp án đúng bằng chữ khi hết lượt', async () => {
    const answer = { matches: { l1: 'r3', l2: 'r2', l3: 'r1' } }
    const correctAnswer = { matches: { l1: 'r1', l2: 'r2', l3: 'r3' } }
    const b: Bank = {
      ...bank(),
      questions: [{
        id: 1, type: 'MATCH', prompt: 'Ghép mỗi từ với nghĩa phù hợp trong bài.',
        payload: {
          items: [{ id: 'l1', text: 'name' }, { id: 'l2', text: 'student' }, { id: 'l3', text: 'meet' }],
          options: [{ id: 'r3', text: 'gặp gỡ' }, { id: 'r1', text: 'tên' }, { id: 'r2', text: 'học sinh, sinh viên' }],
        },
      }],
    }
    const calls = wire({ ...retry(), answers: [{ questionId: 1, answer }] }, (call) => ({
      questionId: 1, correct: false, wrongCount: call, checksLeft: 3 - call,
      ...(call === 3 ? { correctAnswer } : {}),
    }), b)
    renderAt('/bai-tap/7')
    const article = await screen.findByRole('article', { name: 'Câu 1' })
    const question = within(article)
    const check = screen.getByRole('button', { name: 'Kiểm tra' })
    await userEvent.click(check)

    const nav = within(screen.getByRole('navigation', { name: 'Điều hướng câu hỏi' }))
    expect(within(await nav.findByRole('button', { name: 'Câu 1, sai' })).getByText('1')).toHaveClass('bg-danger-bg')
    expect(question.queryByText('Đáp án đúng:')).not.toBeInTheDocument()

    await userEvent.click(check)
    await screen.findByRole('region', { name: 'Gợi ý của Cam' })
    await userEvent.click(check)
    const cam = await screen.findByRole('region', { name: 'Gợi ý của Cam' })
    expect(within(cam).getByText('Đáp án đúng:')).toBeInTheDocument()
    expect(within(cam).getByText(/name → B\. tên/)).toBeInTheDocument()
    expect(question.getAllByRole('radio').every((r) => (r as HTMLButtonElement).disabled)).toBe(true)
    expect(calls).toEqual([{ answer }, { answer }, { answer }])
  })

  test('MATCH LINES: giữ cặp trung tính khi còn lượt, phân biệt từng cặp sau khi lộ đáp án', async () => {
    const answer = { matches: { l1: 'r3', l2: 'r2', l3: 'r1' } }
    const correctAnswer = { matches: { l1: 'r1', l2: 'r2', l3: 'r3' } }
    const b: Bank = {
      ...bank(),
      questions: [{
        id: 1, type: 'MATCH', prompt: 'Ghép mỗi từ với nghĩa phù hợp trong bài.',
        payload: {
          display: 'LINES',
          items: [{ id: 'l1', text: 'name' }, { id: 'l2', text: 'student' }, { id: 'l3', text: 'meet' }],
          options: [{ id: 'r3', text: 'gặp gỡ' }, { id: 'r1', text: 'tên' }, { id: 'r2', text: 'học sinh, sinh viên' }],
        },
      }],
    }
    const calls = wire({ ...retry(), answers: [{ questionId: 1, answer }] }, (call) => ({
      questionId: 1, correct: false, wrongCount: call, checksLeft: 3 - call,
      ...(call === 3 ? { correctAnswer } : {}),
    }), b)
    renderAt('/bai-tap/7')
    const article = await screen.findByRole('article', { name: 'Câu 1' })
    const question = within(article)
    const student = question.getByRole('button', { name: 'student' })
    const check = screen.getByRole('button', { name: 'Kiểm tra' })
    await userEvent.click(check)

    const nav = within(screen.getByRole('navigation', { name: 'Điều hướng câu hỏi' }))
    expect(within(await nav.findByRole('button', { name: 'Câu 1, sai' })).getByText('1')).toHaveClass('bg-danger-bg')
    expect(question.queryByText('Đáp án đúng:')).not.toBeInTheDocument()
    expect(student).toHaveAccessibleDescription(/^Đã nối với học sinh, sinh viên\.?$/)
    expect(article.querySelectorAll('svg path.stroke-brand-strong')).toHaveLength(3)
    expect(article.querySelectorAll('[data-match-dot].bg-brand-strong')).toHaveLength(6)

    await userEvent.click(check)
    await screen.findByRole('region', { name: 'Gợi ý của Cam' })
    await userEvent.click(check)
    const cam = await screen.findByRole('region', { name: 'Gợi ý của Cam' })
    expect(within(cam).getByText('Đáp án đúng:')).toBeInTheDocument()
    expect(question.queryByText('Đáp án đúng:')).not.toBeInTheDocument()
    expect(student).toHaveAccessibleDescription('Đã nối với học sinh, sinh viên. Cặp này đúng.')
    expect(question.getByRole('button', { name: 'học sinh, sinh viên' })).toHaveAccessibleDescription('Đã nối với student. Cặp này đúng.')
    expect(question.getByRole('button', { name: 'name' })).toHaveAccessibleDescription('Đã nối với gặp gỡ. Cặp này sai.')
    expect(question.getByRole('button', { name: 'gặp gỡ' })).toHaveAccessibleDescription('Đã nối với name. Cặp này sai.')
    expect(article.querySelectorAll('svg path.stroke-success-fg')).toHaveLength(1)
    expect(article.querySelectorAll('svg path.stroke-danger-fg')).toHaveLength(2)
    expect(article.querySelector('[data-match-dot="left:l2"]')).toHaveClass('bg-success-fg')
    expect(article.querySelector('[data-match-dot="right:r2"]')).toHaveClass('bg-success-fg')
    expect(article.querySelectorAll('[data-match-dot].bg-danger-fg')).toHaveLength(4)
    expect(student).toBeDisabled()
    expect(calls).toEqual([{ answer }, { answer }, { answer }])
  })

  test('câu không có gợi ý soạn sẵn: Cam vẫn mở và nói chưa đúng', async () => {
    wire(retry(), { questionId: 1, correct: false, checksLeft: 1, wrongCount: 2 }, bank('PRACTICE', false))
    renderAt('/bai-tap/7')
    await userEvent.click(await screen.findByRole('radio', { name: /But/ }))
    await userEvent.click(screen.getByRole('button', { name: 'Kiểm tra' }))
    expect(await screen.findByRole('region', { name: 'Gợi ý của Cam' })).toHaveTextContent('Chưa đúng, thử lại nhé (còn 1 lượt).')
  })

  test('tải lại trang: câu đã khóa sai vẫn thấy đáp án và giải thích khi mở Cam', async () => {
    const animate = observeMotion(false)
    wire(retry([{ questionId: 1, correct: false, checksLeft: 0, wrongCount: 3, correctAnswer: { choiceId: 6 }, explanation: 'Vì nhưng' }]), { questionId: 1, correct: false, checksLeft: 0, wrongCount: 3 })
    renderAt('/bai-tap/7')
    expect(await screen.findByRole('article', { name: 'Câu 1' })).toHaveAttribute('data-check-result', 'incorrect')
    await userEvent.click(screen.getByRole('button', { name: 'Hỏi Cam' }))
    expect(await screen.findByText('B. But')).toBeInTheDocument()
    expect(screen.getByText('Vì nhưng')).toBeInTheDocument()
    await act(async () => {})
    expect(animate).toHaveBeenCalled()
  })

  test('mở lại lượt: câu đã đúng hoặc hết lượt khôi phục trạng thái khóa', async () => {
    wire(retry([{ questionId: 1, correct: true, checksLeft: 1, wrongCount: 1 }]), { questionId: 1, correct: true, checksLeft: 1, wrongCount: 1 })
    renderAt('/bai-tap/7')
    const question = await screen.findByRole('article', { name: 'Câu 1' })
    expect(within(question).getByRole('status')).toHaveTextContent('Đúng rồi!')
    expect(within(question).getByRole('status')).toHaveClass('sr-only')
    expect(question).toHaveAttribute('data-check-result', 'correct')
    expect(screen.queryByRole('button', { name: 'Kiểm tra' })).not.toBeInTheDocument()
    expect(screen.getByRole('radio', { name: /So/ })).toBeDisabled()
  })

  test.each([false, true])('phản hồi sai mới giữ màu khi tùy chọn giảm chuyển động là %s', async (reduced) => {
    const animate = observeMotion(reduced)
    wire(retry(), { questionId: 1, correct: false, checksLeft: 2, wrongCount: 1 })
    renderAt('/bai-tap/7')
    await userEvent.click(await screen.findByRole('radio', { name: /But/ }))
    await userEvent.click(screen.getByRole('button', { name: 'Kiểm tra' }))
    expect(await screen.findByText('Cần sửa, thử lại nhé')).toHaveClass('sr-only')
    expect(screen.getByRole('article', { name: 'Câu 1' })).toHaveAttribute('data-check-result', 'incorrect')
    await act(async () => {})
    if (reduced) expect(animate).not.toHaveBeenCalled()
    else expect(animate).toHaveBeenCalled()
  })

  test('máy chủ báo hết lượt thì khóa câu và hiện lỗi', async () => {
    wire(retry(), apiError(409, 'Câu này đã hết lượt thử'))
    renderAt('/bai-tap/7')
    await userEvent.click(await screen.findByRole('radio', { name: /But/ }))
    await userEvent.click(screen.getByRole('button', { name: 'Kiểm tra' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Câu này đã hết lượt thử')
  })

  test('lượt không áp dụng (không có retry, như bộ EXAM): không có nút Kiểm tra', async () => {
    wire({ attemptId: 9, paused: false }, { questionId: 1, correct: true, checksLeft: 2, wrongCount: 0 }, bank('EXAM'))
    renderAt('/bai-tap/7')
    await screen.findByRole('radio', { name: /So/ })
    expect(screen.queryByRole('button', { name: 'Kiểm tra' })).not.toBeInTheDocument()
  })
})
