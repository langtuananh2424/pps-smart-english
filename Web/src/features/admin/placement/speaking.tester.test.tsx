import { render, screen } from '@testing-library/react'
import { ResultCard } from '../../placement/ResultCard'
import type { PlacementResult } from '../../placement/types'
import { QuestionContent } from './QuestionContent'

// Tester, D-262 đợt 3: đề Nói soạn bằng màn CMS (luôn có promptHtml) và thứ tự kỹ năng ở kết quả.
test('đề Nói trùng "Đề bài" và "Đề nói" chỉ hiện một lần cho giáo viên, kể cả khi có promptHtml', () => {
  render(<QuestionContent q={{ id: 1, prompt: 'Describe a place.', promptHtml: '<p>Describe a place.</p>', media: [], payload: { part: 2, prompt: 'Describe a place.', cueCard: ['where it is'] } }} />)
  expect(screen.getAllByText('Describe a place.')).toHaveLength(1)
})

test('kết quả xếp Viết trước Nói, không theo thứ tự khóa máy chủ trả', () => {
  const result = {
    attemptId: 7, testId: 1, testTitle: 'x', kind: 'IELTS', submittedAt: 'x', overallBand: 6, overallLevel: null, recommendedCourse: null, pendingSkills: [],
    skills: { READING: { correct: 2, total: 2, percent: 100, band: 6, level: null } },
    manualSkills: { SPEAKING: { band: 6, percent: null, level: null, comment: null }, WRITING: { band: 6, percent: null, level: null, comment: null } },
  } as PlacementResult
  render(<ResultCard result={result} guest />)
  const text = document.body.textContent ?? ''
  expect(text.indexOf('Viết')).toBeLessThan(text.indexOf('Nói'))
})
