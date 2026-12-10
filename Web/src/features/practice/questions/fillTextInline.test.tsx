import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import type { Question } from '../types'
import { hasInlineBlank } from './FillText'
import { GapFill } from './GapFill'

const q = (prompt: string) => ({ id: 1, type: 'GAP_FILL', prompt, payload: { gaps: [{ id: '1', mode: 'TYPE', maxWords: 1 }] } }) as unknown as Question

test('hasInlineBlank: đúng một chỗ trống, đề chữ thường', () => {
  expect(hasInlineBlank(q('I sleep in my ___.'))).toBe(true)
  expect(hasInlineBlank(q('Write the first name.'))).toBe(false)
  expect(hasInlineBlank(q('A ___ and B ___.'))).toBe(false)
  expect(hasInlineBlank({ prompt: 'x ___', promptHtml: '<p>x ___</p>' })).toBe(false)
})

test('inlinePrompt: ô gõ nằm trong câu thay cho ___, giữ chip đoạn và gợi ý số từ', async () => {
  const onChange = vi.fn()
  render(<GapFill question={q('Đoạn A · Điền từ. I sleep in my ___.')} value={undefined} onChange={onChange} inlinePrompt />)
  expect(screen.getByText('Đoạn A')).toBeInTheDocument()
  expect(screen.queryByText(/___/)).not.toBeInTheDocument()
  expect(screen.queryByText('Câu trả lời của bạn')).not.toBeInTheDocument()
  expect(screen.getByText('Tối đa 1 từ')).toBeInTheDocument()
  await userEvent.type(screen.getByRole('textbox', { name: 'Chỗ trống' }), 'b')
  expect(onChange).toHaveBeenLastCalledWith({ gaps: { 1: 'b' } })
})

test('không có inlinePrompt (màn khác tự in đề): giữ ô nhập riêng', () => {
  render(<GapFill question={q('I sleep in my ___.')} value={undefined} onChange={vi.fn()} />)
  expect(screen.getByText('Câu trả lời của bạn')).toBeInTheDocument()
})
