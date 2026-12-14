import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describeAnswer } from '../describe'
import type { Answer, Question } from '../types'
import { isAnswered, rendererOf } from './registry'

// Tester D-202: một câu Cách A có cả ô gõ, ô chọn trong danh sách và ô chọn từ hộp; đáp án lưu id, màn kết quả hiện chữ.
const q: Question = {
  id: 1, type: 'GAP_FILL', prompt: 'P',
  payload: {
    text: 'I {1} the {2} and the {3}.',
    gaps: [
      { id: '1', mode: 'TYPE', label: 'Động từ' },
      { id: '2', mode: 'SELECT', options: [{ id: 'a', text: 'cat' }, { id: 'b', text: 'dog' }] },
      { id: '3', mode: 'BANK' },
    ],
    bank: { words: [{ id: 'w1', text: 'mouse' }, { id: 'w2', text: 'bird' }], reuse: false },
  },
}

function mount(question: Question) {
  const out: (Answer | undefined)[] = []
  const { Component } = rendererOf(question.type)
  let value: Answer | undefined
  const ui = () => <Component question={question} value={value} onChange={(v) => { value = v; out.push(v); view.rerender(ui()) }} />
  const view = render(ui())
  return out
}

test('gõ, chọn trong danh sách và chọn từ hộp cùng một câu: đáp án là chữ gõ hoặc id', async () => {
  const out = mount(q)
  await userEvent.type(screen.getByLabelText('Động từ'), 'saw')
  await userEvent.selectOptions(screen.getByLabelText('Chỗ trống 2'), 'b')
  await userEvent.click(within(screen.getByRole('region', { name: 'Hộp từ' })).getByRole('button', { name: 'bird' }))
  expect(out.at(-1)).toEqual({ gaps: { 1: 'saw', 2: 'b', 3: 'w2' } })
  expect(isAnswered('GAP_FILL', out.at(-1))).toBe(true)
  // reuse=false: từ đã dùng bị khóa
  expect(within(screen.getByRole('region', { name: 'Hộp từ' })).getByRole('button', { name: 'bird' })).toBeDisabled()
  expect(screen.getByRole('button', { name: /Bỏ từ bird/ })).toBeInTheDocument()
})

test('màn kết quả đổi id thành chữ cho cả câu trả lời và đáp án đúng; id so khớp nguyên văn (D-202)', () => {
  const mine = describeAnswer(q, { gaps: { 1: 'saw', 2: 'b', 3: 'w1' } })
  expect(mine).toBe('1: saw; 2: dog; 3: mouse')
  // id khác hoa thường không còn khớp: hiện nguyên id thay vì đoán
  expect(describeAnswer(q, { gaps: { 2: 'B', 3: 'W1' } })).toBe('2: B; 3: W1')
  const right = describeAnswer(q, { gaps: { 1: { accepted: ['saw', 'see'] }, 2: { option: 'a' }, 3: { option: 'w2' } } })
  expect(right).toBe('1: saw / see; 2: cat; 3: bird')
  // câu trả lời sai hình dạng (bản cũ chưa đổi) không làm vỡ màn kết quả
  expect(() => describeAnswer(q, { blanks: { 1: 'x' } } as Answer)).not.toThrow()
  expect(() => describeAnswer(q, { gaps: 'x' } as unknown as Answer)).not.toThrow()
})
