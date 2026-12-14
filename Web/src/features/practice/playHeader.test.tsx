import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { PlayHeader, shortTitle } from './PlayHeader'

const header = (title: string) => (
  <MemoryRouter>
    <PlayHeader title={title} secondsLeft={null} draft="idle" canPause={false} paused={false} onPause={() => {}} back={{ to: '/', label: 'Về' }} />
  </MemoryRouter>
)

test('shortTitle bỏ tiền tố trước dấu · đầu tiên, không có thì giữ nguyên', () => {
  expect(shortTitle('Luyện tập · Ngày tháng và lịch hẹn')).toBe('Ngày tháng và lịch hẹn')
  expect(shortTitle('A · B · C')).toBe('B · C')
  expect(shortTitle('Bài nghe')).toBe('Bài nghe')
})

describe('PlayHeader tên bài', () => {
  const mm = (matches: boolean) => vi.stubGlobal('matchMedia', (q: string) => ({ matches, media: q, addEventListener() {}, removeEventListener() {} }))
  afterEach(() => vi.unstubAllGlobals())

  test('mobile bỏ tiền tố, title giữ tên đầy đủ', () => {
    mm(true)
    render(header('Luyện tập · Ngày tháng'))
    const h = screen.getByRole('heading', { level: 1 })
    expect(h).toHaveTextContent(/^Ngày tháng$/)
    expect(h).toHaveAttribute('title', 'Luyện tập · Ngày tháng')
  })
  test('desktop giữ tên đầy đủ', () => {
    mm(false)
    render(header('Luyện tập · Ngày tháng'))
    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent('Luyện tập · Ngày tháng')
  })
})
