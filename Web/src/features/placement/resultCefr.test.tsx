import { render, screen } from '@testing-library/react'
import { ResultCard } from './ResultCard'
import type { PlacementResult } from './types'

// FR-TEST-02, D-268: Viết, Nói của đề CEFR hiện trình độ và %.
const base: PlacementResult = {
  attemptId: 1, testId: 1, testTitle: 'CEFR 1', kind: 'CEFR', submittedAt: 'x', overallBand: null, overallLevel: null, recommendedCourse: null,
  skills: { READING: { correct: 2, total: 2, percent: 100, band: null, level: 'B2' } },
}

test('đã chấm: trình độ và %, chưa có bảng thì chỉ %; không hiện band', () => {
  render(<ResultCard guest result={{ ...base, manualSkills: { WRITING: { band: null, percent: 72, level: 'B1', comment: null }, SPEAKING: { band: null, percent: 0, level: null, comment: null } } }} />)
  for (const text of ['B2', 'B1', '72%', '0%']) expect(screen.getByText(text)).toBeInTheDocument()
  expect(screen.queryByText(/band/i)).not.toBeInTheDocument()
})

test('đang chờ chấm: giữ trình độ phần tự chấm', () => {
  render(<ResultCard guest writingSent result={{ ...base, pendingSkills: ['WRITING'] }} />)
  expect(screen.getByText('B2')).toBeInTheDocument()
  expect(screen.getByText('Giáo viên đang chấm bài')).toBeInTheDocument()
  expect(screen.getByText('Trình độ chung có khi đủ điểm mọi kỹ năng.')).toBeInTheDocument()
})
