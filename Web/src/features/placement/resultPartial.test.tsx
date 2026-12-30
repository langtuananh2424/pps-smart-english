import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { ResultCard } from './ResultCard'
import type { PlacementResult } from './types'

// FR-TEST-02, D-269: ca chỉ thi một số kỹ năng.
const course = { courseId: 3, slug: 'pre-ielts', title: 'Pre IELTS' }
const ielts: PlacementResult = {
  attemptId: 1, testId: 1, testTitle: 'IELTS 1', kind: 'IELTS', submittedAt: 'x', overallBand: null, overallLevel: null, recommendedCourse: course, partial: true,
  skills: { READING: { correct: 3, total: 4, percent: 75, band: 5, level: null } }, pendingSkills: [],
}
const cefr: PlacementResult = { ...ielts, kind: 'CEFR', skills: { READING: { correct: 2, total: 2, percent: 100, band: null, level: 'B2' } } }
const show = (result: PlacementResult) =>
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <MemoryRouter><ResultCard result={result} /></MemoryRouter>
    </QueryClientProvider>,
  )

beforeEach(() => vi.stubGlobal('fetch', async () => new Response('[]', { headers: { 'Content-Type': 'application/json' } })))
afterEach(() => vi.unstubAllGlobals())

test.each([
  ['IELTS', ielts, 'Band 5.0', 'band tạm tính'],
  ['CEFR', cefr, 'B2', 'trình độ tạm tính'],
])('%s: điểm từng kỹ năng, không điểm chung, khóa tạm tính', (_, result, score, label) => {
  show(result)
  expect(screen.getByText('Kết quả tính riêng từng kỹ năng.')).toBeInTheDocument()
  expect(screen.getByText(score)).toBeInTheDocument()
  expect(screen.queryByLabelText(/Band tổng|Trình độ CEFR/)).not.toBeInTheDocument()
  expect(screen.queryByText(/có khi đủ điểm|sẽ được bổ sung/)).not.toBeInTheDocument()
  expect(screen.getByText('Tạm tính')).toBeInTheDocument()
  expect(screen.getByText(`Phù hợp với ${label} của bạn.`)).toBeInTheDocument()
})

test.each([ielts, cefr])('$kind không có khóa thì không hiện khối gợi ý', (result) => {
  show({ ...result, recommendedCourse: null })
  expect(screen.queryByText('KHÓA GỢI Ý')).not.toBeInTheDocument()
})

test('còn chờ chấm vẫn không hứa band tổng', () => {
  show({ ...ielts, pendingSkills: ['WRITING'] })
  expect(screen.getByText('Kết quả tính riêng từng kỹ năng.')).toBeInTheDocument()
  expect(screen.queryByText(/có khi đủ điểm/)).not.toBeInTheDocument()
})
