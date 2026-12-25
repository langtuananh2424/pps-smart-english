import { fireEvent, render, screen, within } from '@testing-library/react'
import { useState } from 'react'
import { GroupLayoutView, isHeadLayout, isInlineLayout, LayoutHead } from '.'
import { CellText } from './CellText'
import type { Answers, GroupLayout, Question } from '../types'

const q = (id: number, slot: string): Question => ({ id, type: 'GAP_FILL', prompt: '', payload: { slot } })

function View({ layout, slots }: { layout: Exclude<GroupLayout, { kind: 'OPTIONS' | 'MAP' | 'CARD' }>; slots: string[] }) {
  const [answers, setAnswers] = useState<Answers>({})
  const [view, setView] = useState<'table' | 'cards'>('table')
  return (
    <>
      <button onClick={() => setView(view === 'table' ? 'cards' : 'table')}>đổi</button>
      <GroupLayoutView layout={layout} tableView={view} items={slots.map((s, i) => ({ question: q(i + 1, s), n: i + 1 }))} answers={answers} onChange={(id, v) => setAnswers((a) => ({ ...a, [id]: v }))} />
    </>
  )
}

test('CellText: gom các dòng "- " thành danh sách, ô một dòng giữ như cũ', () => {
  const { container, rerender } = render(<CellText text={'Ghi chú\n- một {a}\n- hai\nhết'} cell={(s) => <input aria-label={s} />} />)
  expect(container.querySelectorAll('ul')).toHaveLength(1)
  expect(screen.getAllByRole('listitem')).toHaveLength(2)
  expect(within(screen.getAllByRole('listitem')[0]).getByLabelText('a')).toBeInTheDocument()
  rerender(<CellText text="a - b" cell={() => null} />)
  expect(container.innerHTML).toBe('<span>a - b</span>')
})

test('FORM: hai chỗ trống trong value vẽ đúng một lần, không rơi xuống cuối', () => {
  render(<View layout={{ kind: 'FORM', rows: [{ label: 'Price', value: 'maximum £{p}, including {s}' }] }} slots={['p', 's']} />)
  const dd = screen.getByText('Price').nextElementSibling as HTMLElement
  expect(within(dd).getAllByRole('textbox')).toHaveLength(2)
  expect(screen.getAllByRole('textbox')).toHaveLength(2)
})

test('TABLE: đổi bảng và thẻ không mất chữ, mỗi ô một lần, ô rỗng bỏ', () => {
  render(<View layout={{ kind: 'TABLE', header: ['Class', 'Place', 'Other'], rows: [['Pottery', 'Next to {a}', ''], ['{b}', 'Hall', '- {c}']] }} slots={['a', 'b', 'c']} />)
  fireEvent.change(screen.getByLabelText('Câu 1'), { target: { value: 'bank' } })
  fireEvent.click(screen.getByRole('button', { name: 'đổi' }))
  expect(screen.queryByRole('table')).toBeNull()
  const cards = screen.getAllByRole('article')
  expect(cards).toHaveLength(2)
  expect(within(cards[0]).queryByText('Other')).toBeNull()
  expect(screen.getAllByRole('textbox')).toHaveLength(3)
  expect(screen.getByLabelText('Câu 1')).toHaveValue('bank')
  fireEvent.click(screen.getByRole('button', { name: 'đổi' }))
  expect(screen.getByLabelText('Câu 1')).toHaveValue('bank')
})

test('CARD là bố cục đầu nhóm: có khung theo kiểu, tiêu đề và nội dung', () => {
  const layout: GroupLayout = { kind: 'CARD', style: 'MESSAGE', title: 'Leo', html: '<p>Hi Sam</p>' }
  expect(isHeadLayout(layout)).toBe(true)
  expect(isInlineLayout(layout)).toBe(false)
  if (isHeadLayout(layout)) render(<LayoutHead layout={layout} />)
  const card = screen.getByRole('region', { name: 'Leo' })
  expect(card).toHaveAttribute('data-card-style', 'MESSAGE')
  expect(within(card).getByRole('heading', { name: 'Leo' })).toBeInTheDocument()
  expect(within(card).getByText('Hi Sam')).toBeInTheDocument()
})
