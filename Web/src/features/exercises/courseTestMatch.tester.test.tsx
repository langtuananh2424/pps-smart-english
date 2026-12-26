import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router'
import { vi } from 'vitest'
import { CourseTestResult } from './CourseTestResult'

// Tester D-202 (quyết định 11): kết quả bài kiểm tra khóa hiện chữ của MATCH Cách A (qua payload), Cách B (qua bố cục nhóm) và MAP.
const bank = {
  id: 9, title: 'Đề', lessonId: null, isTrial: false, mode: 'EXAM', timeLimitSec: null,
  groups: [
    { id: 3, title: 'Headings', layout: { kind: 'OPTIONS', options: [{ id: 'i', text: 'Origins' }, { id: 'ii', text: 'Decline' }] } },
    { id: 4, title: 'Map', layout: { kind: 'MAP', assetId: 1, points: [{ id: 'A', x: 1, y: 2 }, { id: 'B', x: 3, y: 4 }] } },
  ],
  questions: [
    { id: 11, type: 'MATCH', variant: 'MATCH_HEADINGS', prompt: 'P', groupId: 3, payload: { item: 'Paragraph B' } },
    { id: 12, type: 'MATCH', prompt: 'P', payload: { items: [{ id: 'i1', text: 'Rain' }], options: [{ id: 'r1', text: 'so we stayed in' }, { id: 'r2', text: 'but' }] } },
    { id: 13, type: 'MATCH', variant: 'MAP', prompt: 'P', groupId: 4, payload: { item: 'Café' } },
  ],
}

vi.mock('../practice/api', async (orig) => ({ ...(await orig<object>()), fetchBank: vi.fn(async () => bank) }))
vi.mock('./api', async (orig) => ({
  ...(await orig<object>()),
  useAttemptDetail: () => ({
    isError: false, isPending: false, refetch: vi.fn(),
    data: {
      id: 5, bankId: 9, score: 0, maxScore: 3, breakdown: { correct: 0, wrong: 3, ungraded: 0, bySkill: [] },
      results: [
        { questionId: 11, isCorrect: false, correctAnswer: { option: 'ii' } },
        { questionId: 12, isCorrect: false, correctAnswer: { matches: { i1: 'r1' } } },
        { questionId: 13, isCorrect: false, correctAnswer: { option: 'B' } },
      ],
    },
  }),
  useExamStatus: () => ({ data: undefined }),
  useCourseTests: () => ({ data: [] }),
}))

test('đáp án đúng của MATCH hiện bằng chữ', async () => {
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <MemoryRouter initialEntries={['/bai-tap/khoa/1/kiem-tra/5']}>
        <Routes>
          <Route path="/bai-tap/khoa/:courseId/kiem-tra/:attemptId" element={<CourseTestResult />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
  expect(await screen.findByText('Đáp án đúng: ii. Decline')).toBeInTheDocument()
  expect(screen.getByText('Đáp án đúng: Rain → A. so we stayed in')).toBeInTheDocument()
  expect(screen.getByText('Đáp án đúng: B')).toBeInTheDocument() // điểm trên bản đồ chỉ có nhãn
  expect(screen.queryByText(/r1/)).toBeNull()
})
