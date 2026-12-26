import { fireEvent, render, screen } from '@testing-library/react'
import { useRef } from 'react'
import { useQuizKeys } from './useQuizKeys'

function Harness({ onGo, onPick, onEnter, onSpace, enabled = true }: { onGo: (i: number) => void; onPick: (i: number) => void; onEnter: () => void; onSpace: () => void; enabled?: boolean }) {
  const article = useRef<HTMLElement>(null)
  useQuizKeys({ article, enabled, index: 1, count: 3, onGo })
  return (
    <>
      <article ref={article}>
        <div role="radiogroup">
          {['A', 'B', 'C'].map((l, i) => <button key={l} type="button" role="radio" aria-checked={false} onClick={() => onPick(i)}>{l}</button>)}
        </div>
      </article>
      <input aria-label="ô gõ" />
      <input aria-label="ô đáp án" data-enter-submit />
      <button type="button" data-key-enter onClick={onEnter}>Kiểm tra</button>
      <button type="button" data-key-space onClick={onSpace}>Phát</button>
    </>
  )
}

const setup = (enabled = true) => {
  const fns = { onGo: vi.fn(), onPick: vi.fn(), onEnter: vi.fn(), onSpace: vi.fn() }
  render(<Harness {...fns} enabled={enabled} />)
  return fns
}

test('A–D, 1–4 chọn đáp án; Enter, Space bấm nút gắn data-key; mũi tên đổi câu', () => {
  const f = setup()
  fireEvent.keyDown(window, { key: 'b' })
  fireEvent.keyDown(window, { key: '3' })
  fireEvent.keyDown(window, { key: 'd' }) // ngoài số đáp án: bỏ qua
  expect(f.onPick.mock.calls).toEqual([[1], [2]])
  fireEvent.keyDown(window, { key: 'Enter' })
  fireEvent.keyDown(window, { key: ' ' })
  expect(f.onEnter).toHaveBeenCalledOnce()
  expect(f.onSpace).toHaveBeenCalledOnce()
  fireEvent.keyDown(window, { key: 'ArrowLeft' })
  fireEvent.keyDown(window, { key: 'ArrowRight' })
  expect(f.onGo.mock.calls).toEqual([[0], [2]])
})

test('đang gõ trong ô nhập: không bắt phím', () => {
  const f = setup()
  fireEvent.keyDown(screen.getByLabelText('ô gõ'), { key: 'a' })
  fireEvent.keyDown(screen.getByLabelText('ô gõ'), { key: 'Enter' })
  expect(f.onPick).not.toHaveBeenCalled()
  expect(f.onEnter).not.toHaveBeenCalled()
})

test('enabled=false (tạm dừng, đang gửi, hộp xác nhận): không bắt phím', () => {
  const f = setup(false)
  fireEvent.keyDown(window, { key: 'a' })
  fireEvent.keyDown(window, { key: 'ArrowRight' })
  expect(f.onPick).not.toHaveBeenCalled()
  expect(f.onGo).not.toHaveBeenCalled()
})

test('ô đánh dấu data-enter-submit: Enter bấm nút chính, chữ cái vẫn để gõ; đang gõ dấu (IME) thì bỏ qua', () => {
  const f = setup()
  const box = screen.getByLabelText('ô đáp án')
  fireEvent.keyDown(box, { key: 'a' })
  fireEvent.keyDown(box, { key: 'Enter', isComposing: true })
  expect(f.onPick).not.toHaveBeenCalled()
  expect(f.onEnter).not.toHaveBeenCalled()
  fireEvent.keyDown(box, { key: 'Enter' })
  expect(f.onEnter).toHaveBeenCalledOnce()
})
