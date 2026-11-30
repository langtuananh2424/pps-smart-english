import { QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { setAccessToken } from '../../lib/api'
import { makeQueryClient } from '../../lib/queryClient'
import { json, mockApi } from '../../testUtils'
import { ResultView } from './ResultView'
import type { AttemptResult, Bank } from './types'

// FR-EX-03: bố cục kết quả theo Figma 608-17885 (hai cột, Làm lại cố định, bong bóng Cam).
const mcq: Bank['questions'][number] = { id: 1, type: 'CONNECTIVE_MCQ', prompt: 'Chọn', payload: {}, choices: [{ id: 5, label: 'A', content: 'So' }] }
const writing: Bank['questions'][number] = { id: 2, type: 'WRITING', prompt: 'Viết', payload: {} }
const mk = (questions: Bank['questions']): Bank => ({ id: 7, title: 'Bộ 1', lessonId: 1, isTrial: false, mode: 'PRACTICE', timeLimitSec: null, questions })
const res = (passed: boolean): AttemptResult => ({ id: 9, bankId: 7, score: 1, maxScore: 2, pendingJobs: [], passed, results: [{ questionId: 1, isCorrect: true }, { questionId: 2, isCorrect: null }] })

function show(bank: Bank, r: AttemptResult, onRetry = () => {}) {
  mockApi({
    '/api/grammar-elements': () => json(200, []),
    '/api/attempts/9': () => json(200, r),
    '/api/attempts/9/ai-sessions': () => json(200, { data: [] }),
  })
  render(
    <QueryClientProvider client={makeQueryClient()}>
      <MemoryRouter><ResultView bank={bank} initial={r} onRetry={onRetry} /></MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('bố cục kết quả', () => {
  beforeEach(() => setAccessToken('t'))

  test('có câu Viết/Nói: tóm tắt và Kết quả từng câu cùng một lưới; Làm lại gọi onRetry; bong bóng đóng được', async () => {
    const onRetry = vi.fn()
    show(mk([mcq, writing]), res(false), onRetry)
    const summary = await screen.findByRole('region', { name: 'Điểm' })
    expect(summary.parentElement).toBe(screen.getByRole('region', { name: 'Kết quả từng câu' }).parentElement)
    expect(screen.getByText('Xem lại câu sai rồi thử lại nhé!')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Đóng' }))
    expect(screen.queryByText('Xem lại câu sai rồi thử lại nhé!')).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Làm lại' }))
    expect(onRetry).toHaveBeenCalledTimes(1)
  })

  test('không có câu Viết/Nói: một cột, không có danh sách từng câu; đạt thì Cam hỏi bài tiếp', async () => {
    show(mk([mcq]), { ...res(true), results: [{ questionId: 1, isCorrect: true }] })
    expect(await screen.findByText('Sẵn sàng cho bài tiếp theo chưa?')).toBeInTheDocument()
    expect(screen.queryByRole('region', { name: 'Kết quả từng câu' })).not.toBeInTheDocument()
  })
})
