import { fireEvent, render, screen } from '@testing-library/react'
import { SplitHandle } from './SplitHandle'

const show = () => render(<div data-testid="box"><p>Bài đọc</p><SplitHandle /><p>Câu hỏi</p></div>)
const split = () => screen.getByTestId('box').style.getPropertyValue('--split')
beforeEach(() => localStorage.clear())

test('mũi tên đổi độ rộng trong giới hạn, nhớ cho lần sau; nhấp đúp chia đều', () => {
  const { unmount } = show()
  const bar = screen.getByRole('separator', { name: 'Đổi độ rộng bài đọc' })
  expect(split()).toBe('50%')
  fireEvent.keyDown(bar, { key: 'ArrowLeft' })
  expect(split()).toBe('45%')
  for (let i = 0; i < 9; i++) fireEvent.keyDown(bar, { key: 'ArrowLeft' })
  expect(split()).toBe('25%')
  expect(bar).toHaveAttribute('aria-valuenow', '25')
  unmount()
  show()
  expect(split()).toBe('25%')
  fireEvent.doubleClick(screen.getByRole('separator'))
  expect(split()).toBe('50%')
})

test('giá trị lưu hỏng thì chia đều', () => {
  localStorage.setItem('pps-split', 'abc')
  show()
  expect(split()).toBe('50%')
})
