import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { OrderDetail } from './ResultDetails'
import { rendererOf } from './questions/registry'
import type { Answer, Question } from './types'

// Tester PR 5 D-202: Order.tsx (hai chế độ) và OrderDetail (màn kết quả xếp khối).
const q = (payload: unknown): Question => ({ id: 1, type: 'ORDER', prompt: 'P', payload })
const words = q({ join: 'SPACE', units: [{ id: 'x', text: 'fast' }, { id: 'y', text: 'She' }, { id: 'z', text: 'runs' }] })

function mount(question: Question, initial?: Answer, disabled = false) {
  const out: (Answer | undefined)[] = []
  const { Component } = rendererOf(question.type)
  let value = initial
  const ui = () => <Component question={question} value={value} disabled={disabled} onChange={(v) => { value = v; out.push(v); view.rerender(ui()) }} />
  const view = render(ui())
  return out
}

describe('Order xếp từ', () => {
  test('chạm khối ở kho để ghép, chạm khối đã ghép để trả về; bỏ hết thì câu trả lời rỗng', async () => {
    const out = mount(words)
    const bank = screen.getByRole('region', { name: 'Kho khối' })
    await userEvent.click(within(bank).getByRole('button', { name: 'She' }))
    await userEvent.click(within(bank).getByRole('button', { name: 'runs' }))
    expect(out.at(-1)).toEqual({ order: ['y', 'z'] })
    expect(within(bank).queryByRole('button', { name: 'She' })).toBeNull() // khối đã dùng bị ẩn khỏi cây truy cập
    await userEvent.click(screen.getByRole('button', { name: 'Bỏ khối She' }))
    expect(out.at(-1)).toEqual({ order: ['z'] })
    await userEvent.click(screen.getByRole('button', { name: 'Bỏ khối runs' }))
    expect(out.at(-1)).toBeUndefined()
  })

  test('khóa (disabled) thì không đổi được câu trả lời', async () => {
    const out = mount(words, { order: ['y'] }, true)
    await userEvent.click(screen.getByRole('button', { name: 'fast' }))
    await userEvent.click(screen.getByRole('button', { name: 'Bỏ khối She' }))
    expect(out).toHaveLength(0)
  })
})

describe('Order xếp chữ cái', () => {
  test('Backspace gỡ chữ cuối; chạm chữ đã dùng ở kho cũng gỡ', async () => {
    const out = mount(q({ join: 'NONE', units: [{ id: 'a', text: 't' }, { id: 'b', text: 'c' }, { id: 'c', text: 'a' }] }))
    await userEvent.click(screen.getByRole('button', { name: 'Chữ c' }))
    await userEvent.click(screen.getByRole('button', { name: 'Chữ a' }))
    expect(out.at(-1)).toEqual({ order: ['b', 'c'] })
    expect(screen.getByRole('button', { name: 'Chữ c' })).toHaveAttribute('aria-pressed', 'true')
    await userEvent.keyboard('{Backspace}')
    expect(out.at(-1)).toEqual({ order: ['b'] })
    await userEvent.click(screen.getByRole('button', { name: 'Chữ c' }))
    expect(out.at(-1)).toBeUndefined()
    expect(screen.getAllByLabelText(/^Ô trống/)).toHaveLength(3)
  })
})

describe('OrderDetail', () => {
  const units = { join: 'SPACE', units: [{ id: 'b1', text: 'very' }, { id: 'b2', text: 'very' }, { id: 'b3', text: 'good' }] }

  test('hai khối trùng chữ đổi chỗ vẫn tô xanh hết, không báo sai vị trí', () => {
    render(<OrderDetail question={q(units)} mine={{ order: ['b2', 'b1', 'b3'] }} correct={{ accepted: ['very very good'] }} />)
    expect(screen.queryByText(/đang sai vị trí/)).toBeNull()
    expect(screen.getByText('very very good')).toBeInTheDocument()
  })

  test('tô đỏ từ khối lệch đầu tiên và báo đúng số khối', () => {
    render(<OrderDetail question={q(units)} mine={{ order: ['b1', 'b3', 'b2'] }} correct={{ accepted: ['very very good'] }} />)
    expect(screen.getByText('Khối 2 đang sai vị trí.')).toBeInTheDocument()
    const items = within(screen.getByRole('region', { name: 'Bài làm của bạn' })).getAllByRole('listitem')
    expect(items[0].className).toContain('bg-success-bg')
    expect(items[1].className).toContain('bg-danger-bg')
  })

  // LỖI (thấp): máy chủ bỏ dấu câu cuối khi so (TextMatch) nên bài này đúng, nhưng màn kết quả tô đỏ khối cuối và báo sai vị trí.
  test('đáp án có dấu chấm cuối: bài đúng không bị báo sai', () => {
    render(<OrderDetail question={q(words.payload)} mine={{ order: ['y', 'z', 'x'] }} correct={{ accepted: ['She runs fast.'] }} />)
    expect(screen.queryByText(/đang sai vị trí/)).toBeNull()
  })

  test('nhiều đáp án chấp nhận: theo đáp án nào cũng tô xanh', () => {
    render(<OrderDetail question={q(words.payload)} mine={{ order: ['x', 'y', 'z'] }} correct={{ accepted: ['She runs fast', 'fast She runs'] }} />)
    expect(screen.queryByText(/đang sai vị trí/)).toBeNull()
    expect(screen.getByText('She runs fast / fast She runs')).toBeInTheDocument()
  })
})
