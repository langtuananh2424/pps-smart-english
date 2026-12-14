import { render, screen } from '@testing-library/react'
import { Mcq } from './Mcq'

test('lựa chọn chỉ có ảnh render img có alt, cỡ và vị trí', () => {
  const contentHtml = '<img src="u" alt="con mèo" data-size="LG" data-pos="top">'
  render(<Mcq question={{ id: 1, type: 'CHOICE_ONE', prompt: 'P', payload: null, choices: [{ id: 1, label: 'A', content: 'con mèo', contentHtml }] }} value={undefined} onChange={() => {}} />)
  const img = screen.getByRole('img', { name: 'con mèo' })
  expect(img).toHaveAttribute('data-size', 'LG')
  expect(img).toHaveAttribute('data-pos', 'top')
})
