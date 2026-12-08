import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import type { Question } from '../types'
import { FillText, hasInlineBlank } from './FillText'

const q = (prompt: string) => ({ id: 1, type: 'FILL_TEXT', prompt, payload: { maxWords: 1 } }) as unknown as Question

test('hasInlineBlank: đúng một chỗ trống, đề chữ thường', () => {
  expect(hasInlineBlank(q('I sleep in my ___.'))).toBe(true)
  expect(hasInlineBlank(q('Write the first name.'))).toBe(false)
  expect(hasInlineBlank(q('A ___ and B ___.'))).toBe(false)
  expect(hasInlineBlank({ prompt: 'x ___', promptHtml: '<p>x ___</p>' })).toBe(false)
})

test('inlinePrompt: ô gõ nằm trong câu thay cho ___, giữ chip đoạn và gợi ý số từ', async () => {
  const onChange = vi.fn()
  render(<FillText question={q('Đoạn A · Điền từ. I sleep in my ___.')} value={undefined} onChange={onChange} inlinePrompt />)
  expect(screen.getByText('Đoạn A')).toBeInTheDocument()
  expect(screen.queryByText(/___/)).not.toBeInTheDocument()
  expect(screen.queryByText('Câu trả lời của bạn')).not.toBeInTheDocument()
  expect(screen.getByText('Tối đa 1 từ')).toBeInTheDocument()
  await userEvent.type(screen.getByRole('textbox', { name: 'Chỗ trống' }), 'b')
  expect(onChange).toHaveBeenLastCalledWith({ text: 'b' })
})

test('không có inlinePrompt (màn khác tự in đề): giữ ô nhập riêng', () => {
  render(<FillText question={q('I sleep in my ___.')} value={undefined} onChange={vi.fn()} />)
  expect(screen.getByText('Câu trả lời của bạn')).toBeInTheDocument()
})
