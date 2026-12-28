import { render, screen } from '@testing-library/react'
import type { Bank, Breakdown, Metric } from './types'
import { ResultBreakdown } from './ResultBreakdown'

const m = (key: string): Metric => ({ key, label: key, answered: 1, correct: 1, credit: 1, accuracy: 100, ungraded: 0, aiGraded: 0, aiAverageScore: null })

test('kỹ năng và dạng câu hiện tên tiếng Việt thay vì mã; mã lạ giữ label', () => {
  const b: Breakdown = { correct: 1, wrong: 0, ungraded: 0, bySkill: [m('READING'), m('GRAMMAR_VOCAB'), m('XYZ'), m('UNSPECIFIED')], byType: [m('CHOICE_ONE')], byGrammar: [], wrongQuestions: [] }
  render(<ResultBreakdown breakdown={b} bank={{ questions: [] } as unknown as Bank} elementName={(c) => c} />)
  expect(screen.getByText('Đọc')).toBeInTheDocument()
  expect(screen.getByText('Ngữ pháp & Từ vựng')).toBeInTheDocument()
  expect(screen.getByText('Trắc nghiệm một đáp án')).toBeInTheDocument()
  expect(screen.getByText('XYZ')).toBeInTheDocument()
  expect(screen.queryByText('UNSPECIFIED')).not.toBeInTheDocument()
})

test('chỉ có UNSPECIFIED: ẩn cả tiêu đề Theo kỹ năng', () => {
  const b: Breakdown = { correct: 1, wrong: 0, ungraded: 0, bySkill: [m('UNSPECIFIED')], byType: [m('CHOICE_ONE')], byGrammar: [], wrongQuestions: [] }
  render(<ResultBreakdown breakdown={b} bank={{ questions: [] } as unknown as Bank} elementName={(c) => c} />)
  expect(screen.queryByText('Theo kỹ năng')).not.toBeInTheDocument()
  expect(screen.getByText('Theo dạng câu')).toBeInTheDocument()
})
