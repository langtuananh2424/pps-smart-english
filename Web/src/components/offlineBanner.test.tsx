import { act, render, screen } from '@testing-library/react'
import { OfflineBanner } from './OfflineBanner'

const setOnline = (v: boolean) => {
  vi.spyOn(navigator, 'onLine', 'get').mockReturnValue(v)
  act(() => window.dispatchEvent(new Event(v ? 'online' : 'offline')))
}

afterEach(() => vi.restoreAllMocks())

test('hiện khi mất mạng và tự ẩn khi có mạng lại', () => {
  render(<OfflineBanner />)
  expect(screen.getByRole('status')).toBeEmptyDOMElement()
  setOnline(false)
  expect(screen.getByRole('status')).toHaveTextContent('Đang mất kết nối mạng')
  setOnline(true)
  expect(screen.getByRole('status')).toBeEmptyDOMElement()
})
