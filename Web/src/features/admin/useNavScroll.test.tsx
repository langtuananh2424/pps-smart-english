import { fireEvent, render } from '@testing-library/react'
import { useRef } from 'react'
import { useNavScrollMemory } from './useNavScroll'

// #193: menu ngắn hơn làm trình duyệt kẹp scrollTop; vị trí đã nhớ của menu dài không được bị ghi đè.
function Nav({ max }: { max: number }) {
  const ref = useRef<HTMLElement | null>(null)
  useNavScrollMemory(ref, '/x', max)
  return (
    <nav
      aria-label="n"
      ref={(el) => {
        ref.current = el
        if (el && !Object.getOwnPropertyDescriptor(el, 'scrollTop')) {
          let v = 0
          Object.defineProperty(el, 'scrollTop', { get: () => v, set: (n: number) => void (v = Math.min(Math.max(0, n), max)), configurable: true })
        }
      }}
    />
  )
}

test('khôi phục bị kẹp không ghi đè vị trí nhớ; người dùng cuộn thì ghi lại', () => {
  const a = render(<Nav max={1000} />)
  const navA = a.getByRole('navigation')
  navA.scrollTop = 300
  fireEvent.scroll(navA)
  a.unmount()

  const b = render(<Nav max={100} />)
  const navB = b.getByRole('navigation')
  expect(navB.scrollTop).toBe(100) // bị kẹp
  fireEvent.scroll(navB) // sự kiện do khôi phục gây ra
  b.unmount()

  const c = render(<Nav max={1000} />)
  expect(c.getByRole('navigation').scrollTop).toBe(300)
  c.unmount()

  const d = render(<Nav max={100} />)
  const navD = d.getByRole('navigation')
  fireEvent.scroll(navD) // sự kiện của khôi phục
  navD.scrollTop = 40 // người dùng cuộn thật
  fireEvent.scroll(navD)
  d.unmount()
  const e = render(<Nav max={1000} />)
  expect(e.getByRole('navigation').scrollTop).toBe(40)
})
