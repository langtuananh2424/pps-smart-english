import { act, fireEvent, render, screen } from '@testing-library/react'
import { useState } from 'react'
import { afterEach, expect, test, vi } from 'vitest'
import { GroupPassage } from './GroupPassage'
import { eraseMarks, NO_MARKS, parseMarks, toggleMark, type Marks } from './marks'

const HTML = '<p>A. Bees <strong>live</strong> in hives.</p><p>B. They make honey.</p>'
let saved: Marks = NO_MARKS
function Host({ initial = NO_MARKS, html = HTML }: { initial?: Marks; html?: string }) {
  const [marks, setMarks] = useState(initial)
  const [n, setN] = useState(0)
  saved = marks
  return (
    <>
      <button onClick={() => setN(n + 1)}>vẽ lại {n}</button>
      <GroupPassage variant="ielts" group={{ title: 'Bees', passageHtml: html }} marks={marks} onMarks={setMarks} />
    </>
  )
}
const marked = () => [...document.querySelectorAll('mark')].map((m) => m.textContent)
const node = (text: string) => {
  const w = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT)
  for (let n = w.nextNode(); n; n = w.nextNode()) if (n.textContent!.includes(text)) return n
  throw new Error(text)
}
function select(from: string, to: string) {
  const range = document.createRange()
  const [a, b] = [node(from), node(to)]
  range.setStart(a, a.textContent!.indexOf(from))
  range.setEnd(b, b.textContent!.indexOf(to) + to.length)
  const sel = window.getSelection()!
  sel.removeAllRanges()
  sel.addRange(range)
  return a.parentElement!
}
const press = (name: string) => fireEvent.click(screen.getByRole('button', { name }))
const touch = () => vi.stubGlobal('matchMedia', (q: string) => ({ matches: q.includes('coarse'), addEventListener: () => {}, removeEventListener: () => {} }))
afterEach(() => {
  window.getSelection()?.removeAllRanges()
  vi.unstubAllGlobals()
  vi.useRealTimers()
})

test('chuột phải vào chữ đã bôi: tô vàng qua nhiều thẻ, còn nguyên khi vẽ lại, chữ không đổi', () => {
  render(<Host />)
  const before = document.querySelector('section')!.textContent
  const el = select('Bees ', 'live')
  expect(screen.queryByRole('toolbar')).not.toBeInTheDocument()
  expect(fireEvent.contextMenu(el, { clientX: 50, clientY: 90 })).toBe(false) // thay menu của trình duyệt
  press('Tô vàng')
  expect(marked()).toEqual(['Bees ', 'live'])
  expect(document.querySelector('strong mark')).toHaveTextContent('live')
  expect(screen.queryByRole('toolbar')).not.toBeInTheDocument()
  press('vẽ lại 0')
  expect(marked()).toEqual(['Bees ', 'live'])
  expect(document.querySelector('section')!.textContent).toBe(`${before!.slice(0, before!.indexOf('dấu.') + 4)}Xóa hết${before!.slice(before!.indexOf('dấu.') + 4)}`)
})

test('gạch chân chồng lên tô vàng, bỏ một phần, xóa hết', () => {
  render(<Host />)
  fireEvent.contextMenu(select('They', 'honey'))
  press('Tô vàng')
  fireEvent.contextMenu(select('make', 'make'))
  press('Gạch chân')
  expect(marked()).toEqual(['They ', 'make', ' honey'])
  fireEvent.contextMenu(select('They', 'They'))
  press('Bỏ đánh dấu')
  expect(marked()).toEqual([' ', 'make', ' honey'].filter((x) => x.trim()))
  press('Xóa hết')
  expect(marked()).toEqual([])
  expect(saved).toEqual(NO_MARKS)
})

test('không bôi gì thì giữ menu của trình duyệt; bấm vào chỗ đánh dấu thì bỏ được', () => {
  render(<Host initial={{ hl: [[0, 4]], ul: [] }} />)
  window.getSelection()?.removeAllRanges()
  expect(fireEvent.contextMenu(screen.getByText('They make honey.'))).toBe(true)
  fireEvent.click(screen.getByText('Bees', { selector: 'mark' }))
  press('Bỏ đánh dấu')
  expect(marked()).toEqual([])
})

test('màn chạm: bôi xong là hiện thanh, nhấn giữ không bị chặn; Esc đóng', () => {
  touch()
  vi.useFakeTimers()
  render(<Host />)
  const el = select('hives', 'hives')
  expect(fireEvent.contextMenu(el)).toBe(true)
  fireEvent(document, new Event('selectionchange'))
  act(() => { vi.advanceTimersByTime(300) })
  expect(screen.getByRole('toolbar', { name: 'Đánh dấu bài đọc' })).toBeInTheDocument()
  fireEvent.keyDown(document, { key: 'Escape' })
  expect(screen.queryByRole('toolbar')).not.toBeInTheDocument()
})

test('bảng: không chèn thẻ vào khoảng trắng giữa các ô', () => {
  render(<Host html={'<table>\n<tbody>\n<tr>\n<td>one</td>\n<td>two</td>\n</tr>\n</tbody>\n</table>'} />)
  fireEvent.contextMenu(select('one', 'two'))
  press('Tô vàng')
  expect(marked()).toEqual(['one', 'two'])
  expect(document.querySelector('tr > mark')).toBeNull()
})

test('không có onMarks thì không có đánh dấu (xem trước trong CMS)', () => {
  render(<GroupPassage variant="ielts" group={{ title: 'x', passageHtml: HTML }} />)
  expect(screen.queryByText(/để đánh dấu/)).not.toBeInTheDocument()
})

test('dữ liệu hỏng trong bộ nhớ bị bỏ; gộp và cắt đúng', () => {
  expect(parseMarks({ hl: [[5, 2], 'x', [1, 3], [2, 6]], ul: null })).toEqual({ hl: [[1, 6]], ul: [] })
  const m = toggleMark({ hl: [[0, 10]], ul: [[2, 4]] }, 'hl', [3, 5])
  expect(m).toEqual({ hl: [[0, 3], [5, 10]], ul: [[2, 4]] })
  expect(eraseMarks(m, [0, 20])).toEqual(NO_MARKS)
})
