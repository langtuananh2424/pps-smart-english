import { act, render, screen } from '@testing-library/react'
import { ExamClock } from './ExamClock'

// Nhắc giờ khi làm bài có giới hạn thời gian: đổi màu và báo một lần ở mốc 5 phút, 1 phút.
describe('đồng hồ làm bài', () => {
  test('qua mốc 5 phút thì báo "Còn 5 phút" và đổi sang màu nhắc', () => {
    const { rerender } = render(<ExamClock secondsLeft={301} />)
    expect(screen.getByRole('timer')).toHaveTextContent('05:01')
    expect(screen.queryByText('Còn 5 phút', { selector: '[aria-hidden]' })).not.toBeInTheDocument()
    rerender(<ExamClock secondsLeft={300} />)
    expect(screen.getByText('Còn 5 phút', { selector: '[aria-hidden]' })).toBeInTheDocument()
    expect(screen.getByRole('timer')).toHaveClass('bg-reward-bg')
  })

  test('qua mốc 1 phút thì báo "Còn 1 phút" và đổi sang màu đỏ', () => {
    const { rerender } = render(<ExamClock secondsLeft={61} />)
    rerender(<ExamClock secondsLeft={60} />)
    expect(screen.getByText('Còn 1 phút', { selector: '[aria-hidden]' })).toBeInTheDocument()
    expect(screen.getByRole('timer')).toHaveClass('bg-danger-bg')
  })

  test('mở bài khi đã dưới mốc thì không báo, chỉ đổi màu', () => {
    render(<ExamClock secondsLeft={200} />)
    expect(screen.queryByText(/Còn \d phút/, { selector: '[aria-hidden]' })).not.toBeInTheDocument()
    expect(screen.getByRole('timer')).toHaveClass('bg-reward-bg')
  })

  test('lời nhắc tự ẩn sau vài giây', () => {
    vi.useFakeTimers()
    try {
      const { rerender } = render(<ExamClock secondsLeft={301} />)
      rerender(<ExamClock secondsLeft={300} />)
      rerender(<ExamClock secondsLeft={299} />) // đồng hồ vẫn chạy mỗi giây
      act(() => vi.advanceTimersByTime(5100))
      expect(screen.queryByText('Còn 5 phút', { selector: '[aria-hidden]' })).not.toBeInTheDocument()
    } finally {
      vi.useRealTimers()
    }
  })
})
