import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describeAnswer } from '../describe'
import type { Answer, GroupLayout, Question } from '../types'
import { Match } from './Match'
import { canCheckAnswer, rendererOf } from './registry'

// Tester D-202: MATCH Cách A (BUTTONS/LINES), Cách B (OPTIONS/MAP) và chữ hiện ở màn kết quả.
const q = (payload: unknown, variant?: string): Question => ({ id: 1, type: 'MATCH', variant, prompt: 'P', payload })

function mount(question: Question, layout?: GroupLayout, initial?: Answer) {
  const out: (Answer | undefined)[] = []
  const { Component } = rendererOf(question.type)
  let value = initial
  const ui = () => <Component question={question} layout={layout} value={value} onChange={(v) => { value = v; out.push(v); view.rerender(ui()) }} />
  const view = render(ui())
  return out
}

const items = [{ id: 'a', text: 'Rain' }, { id: 'b', text: 'Wind' }, { id: 'c', text: 'Sun' }]
const two = [{ id: 'x', text: 'so' }, { id: 'y', text: 'but' }]

describe('MATCH LINES', () => {
  test('reuse=true: hai mục nối cùng một lựa chọn, đường cũ không bị gỡ', async () => {
    const out = mount(q({ display: 'LINES', reuse: true, items, options: two }))
    const user = userEvent.setup()
    const click = (name: string) => user.click(screen.getByRole('button', { name }))
    await click('Rain')
    await click('so')
    await click('Wind')
    await click('so')
    await click('Sun')
    await click('but')
    expect(out.at(-1)).toEqual({ matches: { a: 'x', b: 'x', c: 'y' } })
    expect(canCheckAnswer(q({ display: 'LINES', reuse: true, items, options: two }), out.at(-1))).toBe(true)
  })

  test('reuse=false, nhiều mục hơn lựa chọn: nối được tối đa rồi vẫn phải kiểm tra được', async () => {
    // Validator cho phép 3 mục / 2 lựa chọn mà không reuse (key lặp không bị chặn); CMS cho chọn LINES với mọi câu Cách A.
    const question = q({ display: 'LINES', items, options: two })
    const out = mount(question)
    const user = userEvent.setup()
    const click = (name: string) => user.click(screen.getByRole('button', { name }))
    await click('Rain')
    await click('so')
    await click('Wind')
    await click('but')
    expect(out.at(-1)).toEqual({ matches: { a: 'x', b: 'y' } })
    // Hiện canCheckAnswer = false mãi mãi: học viên không bấm Kiểm tra được ở chế độ luyện tập.
    expect(canCheckAnswer(question, out.at(-1))).toBe(true)
  })
})

describe('MATCH Cách B', () => {
  const headings: GroupLayout = { kind: 'OPTIONS', options: [{ id: 'i', text: 'Origins' }, { id: 'ii', text: 'Decline' }] }

  test('chọn từ bố cục OPTIONS trả {value} với id nguyên văn', async () => {
    const out = mount(q({ item: 'Paragraph B' }, 'MATCH_HEADINGS'), headings)
    await userEvent.click(within(screen.getByRole('radiogroup', { name: 'Chọn đáp án' })).getByRole('radio', { name: /Decline/ }))
    expect(out.at(-1)).toEqual({ value: 'ii' })
    expect(canCheckAnswer(q({ item: 'Paragraph B' }, 'MATCH_HEADINGS'), { value: 'ii' })).toBe(true)
    expect(canCheckAnswer(q({ item: 'Paragraph B' }, 'MATCH_HEADINGS'), { option: 'ii' })).toBe(false) // dạng cũ không còn được coi là đã trả lời
  })

  test('MAP lấy lựa chọn từ points', async () => {
    const out = mount(q({ item: 'Café' }, 'MAP'), { kind: 'MAP', points: [{ id: 'A', x: 1, y: 2 }, { id: 'B', x: 3, y: 4 }] })
    await userEvent.click(screen.getByRole('radio', { name: 'B' }))
    expect(out.at(-1)).toEqual({ value: 'B' })
  })

  test('không có bố cục thì báo thiếu danh sách, không vỡ màn', () => {
    mount(q({ item: 'x' }, 'MATCH_INFO'))
    expect(screen.getByText('Thiếu danh sách lựa chọn của nhóm.')).toBeInTheDocument()
  })
})

describe('MATCH ở màn kết quả hiện chữ, không hiện id', () => {
  const caseIds = [{ id: 'a', text: 'lower' }, { id: 'A', text: 'upper' }]

  test('Cách A: câu trả lời và đáp án đúng {matches}', () => {
    const question = q({ items, options: caseIds })
    expect(describeAnswer(question, { matches: { a: 'A', b: 'a' } })).toBe('Rain → B. upper; Wind → A. lower')
    expect(describeAnswer(question, { matches: { a: 'zz' } })).toBe('Rain → zz')
    expect(describeAnswer(question, { matches: {} })).toBeNull()
  })

  test('Cách B: {value} của học viên và {option} của đáp án đúng, qua bố cục nhóm, id so nguyên văn', () => {
    const layout: GroupLayout = { kind: 'OPTIONS', options: [{ id: 'ii', text: 'Decline' }, { id: 'iii', text: 'Growth' }] }
    const question = q({ item: 'Paragraph B' }, 'MATCH_HEADINGS')
    expect(describeAnswer(question, { value: 'iii' }, undefined, layout)).toBe('iii. Growth')
    expect(describeAnswer(question, { option: 'ii' }, undefined, layout)).toBe('ii. Decline')
    expect(describeAnswer(question, { value: 'II' }, undefined, layout)).toBe('II') // không gộp hoa thường như trước D-202
    expect(describeAnswer(q({ item: 'x' }), { option: 'ii' }, undefined, layout)).toBe('ii. Decline') // không biến thể
  })
})

it('danh sách chung từ 5 lựa chọn: nút chỉ hiện mã, chọn xong hiện nội dung đã chọn', async () => {
  const layout = { kind: 'OPTIONS', options: ['i', 'ii', 'iii', 'iv', 'v'].map((id) => ({ id, text: `Heading ${id}` })) } as never
  const question = { id: 1, type: 'MATCH', variant: 'MATCH_HEADINGS', prompt: 'Paragraph A', payload: { item: 'Paragraph A' } } as never
  const onChange = vi.fn()
  const { rerender } = render(<Match question={question} layout={layout} value={undefined} onChange={onChange} />)
  const btn = screen.getByRole('radio', { name: 'ii. Heading ii' })
  expect(btn).toHaveTextContent(/^ii$/)
  await userEvent.click(btn)
  expect(onChange).toHaveBeenCalledWith({ value: 'ii' })
  rerender(<Match question={question} layout={layout} value={{ value: 'ii' }} onChange={onChange} />)
  expect(screen.getByText('ii. Heading ii')).toBeInTheDocument()
})
