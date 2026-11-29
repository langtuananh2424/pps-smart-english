import { render, screen } from '@testing-library/react'
import { ReflexResultDetails, reflexVerdict, type ReflexOutcome } from './ReflexResultDetails'

const criteria = [
  { code: 'GV', name: 'Ngữ pháp và Từ vựng', percent: 80 },
  { code: 'DM', name: 'Quản lý diễn ngôn', percent: 70 },
  { code: 'P', name: 'Phát âm', percent: 90 },
]
const outcome = (o: Partial<ReflexOutcome> = {}): ReflexOutcome => ({ scorePercent: 80, passed: true, exhausted: false, criteria, ...o })

test('hiện Đạt, điểm câu và điểm từng tiêu chí bằng tên tiếng Việt', () => {
  render(<ReflexResultDetails outcome={outcome()} />)
  expect(screen.getByText('Đạt')).toBeInTheDocument()
  expect(screen.getByText('80%', { selector: 'span.text-sm' })).toBeInTheDocument()
  expect(screen.getByText('GV · Ngữ pháp và Từ vựng')).toBeInTheDocument()
  expect(screen.getByText('DM · Quản lý diễn ngôn')).toBeInTheDocument()
  expect(screen.getByText('P · Phát âm')).toBeInTheDocument()
  expect(screen.getAllByRole('listitem')).toHaveLength(3)
  expect(document.body.textContent).not.toMatch(/\bAI\b/)
})

test('chưa đạt còn lượt ghi: "Chưa đạt"; hết lượt ghi: "Chưa đạt, hết lượt"', () => {
  expect(reflexVerdict(outcome({ passed: false }))).toBe('Chưa đạt')
  expect(reflexVerdict(outcome({ passed: false, exhausted: true }))).toBe('Chưa đạt, hết lượt')
})

test('câu chưa có bản ghi nào chấm được: không điểm, không danh sách tiêu chí', () => {
  render(<ReflexResultDetails outcome={outcome({ scorePercent: null, passed: false, exhausted: true, criteria: [] })} />)
  expect(screen.getByText('Chưa đạt, hết lượt')).toBeInTheDocument()
  expect(screen.queryByRole('list')).not.toBeInTheDocument()
  expect(screen.queryByText(/%/)).not.toBeInTheDocument()
})
