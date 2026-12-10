import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router'
import { vi } from 'vitest'
import { CourseTestResult } from './CourseTestResult'

// Tester D-202 (quyết định 9): màn kết quả bài kiểm tra khóa phải hiện chữ của đáp án chọn từ hộp / danh sách, không hiện id.
const bank = {
  id: 9, title: 'Đề', lessonId: null, isTrial: false, mode: 'EXAM', timeLimitSec: null,
  groups: [{ id: 3, title: 'Passage', layout: { kind: 'TEXT', html: '<p>A {s1} day</p>', bank: { words: [{ id: 'w1', text: 'rainy' }, { id: 'w2', text: 'sunny' }] } } }],
  questions: [
    { id: 11, type: 'GAP_FILL', variant: 'SUMMARY', prompt: 'P', groupId: 3, payload: { slot: 's1', mode: 'BANK' } },
    { id: 12, type: 'GAP_FILL', prompt: 'P', payload: { text: 'I {1} it', gaps: [{ id: '1', mode: 'SELECT', options: [{ id: 'a', text: 'like' }, { id: 'b', text: 'hate' }] }] } },
  ],
}

vi.mock('../practice/api', async (orig) => ({ ...(await orig<object>()), fetchBank: vi.fn(async () => bank) }))
vi.mock('./api', async (orig) => ({
  ...(await orig<object>()),
  useAttemptDetail: () => ({
    isError: false, isPending: false, refetch: vi.fn(),
    data: {
      id: 5, bankId: 9, score: 0, maxScore: 2, breakdown: { correct: 0, wrong: 2, ungraded: 0, bySkill: [] },
      results: [
        { questionId: 11, isCorrect: false, correctAnswer: { option: 'w2' } },
        { questionId: 12, isCorrect: false, correctAnswer: { gaps: { 1: { option: 'b' } } } },
      ],
    },
  }),
  useExamStatus: () => ({ data: undefined }),
  useCourseTests: () => ({ data: [] }),
}))

test('đáp án đúng của câu chọn từ hộp và chọn trong danh sách hiện bằng chữ', async () => {
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <MemoryRouter initialEntries={['/bai-tap/khoa/1/kiem-tra/5']}>
        <Routes>
          <Route path="/bai-tap/khoa/:courseId/kiem-tra/:attemptId" element={<CourseTestResult />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
  expect(await screen.findByText(/Đáp án đúng: .*hate/)).toBeInTheDocument()
  expect(screen.getByText(/Đáp án đúng: sunny/)).toBeInTheDocument()
  expect(screen.queryByText(/Đáp án đúng: w2/)).toBeNull()
})
