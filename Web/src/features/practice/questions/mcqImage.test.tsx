import { render, screen } from '@testing-library/react'
import { Mcq } from './Mcq'

test('lựa chọn chỉ có ảnh render img có alt, cỡ và vị trí', () => {
  const contentHtml = '<img src="u" alt="con mèo" data-size="LG" data-pos="top">'
  render(<Mcq question={{ id: 1, type: 'CHOICE_ONE', prompt: 'P', payload: null, choices: [{ id: 1, label: 'A', content: 'con mèo', contentHtml }] }} value={undefined} onChange={() => {}} />)
  const img = screen.getByRole('img', { name: 'con mèo' })
  expect(img).toHaveAttribute('data-size', 'LG')
  expect(img).toHaveAttribute('data-pos', 'top')
})

test('chỉ xếp ngang khi mọi lựa chọn đều có hình', () => {
  const choice = (id: number, contentHtml: string | null) => ({ id, label: 'ABC'[id - 1], content: `c${id}`, contentHtml })
  const show = (last: string | null) => (
    <Mcq question={{ id: 1, type: 'CHOICE_ONE', prompt: 'P', payload: null, choices: [choice(1, '<img src="u" alt="a">'), choice(2, '<img src="u" alt="b">'), choice(3, last)] }} value={undefined} onChange={() => {}} />
  )
  const { rerender } = render(show('<img src="u" alt="c">'))
  expect(screen.getByRole('radiogroup')).toHaveClass('choice-images')
  rerender(show(null))
  expect(screen.getByRole('radiogroup')).not.toHaveClass('choice-images')
})
