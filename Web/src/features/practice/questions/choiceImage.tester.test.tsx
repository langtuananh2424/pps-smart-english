import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { ChoiceMulti } from './ChoiceMulti'
import { Mcq } from './Mcq'

// Tester D-196: học viên chọn được lựa chọn chỉ có ảnh; tên truy cập của lựa chọn lấy từ mô tả ảnh.
const imgHtml = (alt: string, extra = '') => `<img src="http://s/1.webp" alt="${alt}" data-size="SM" data-pos="left" width="40" height="30"${extra}>`
const choices = [
  { id: 1, label: 'A', content: 'con mèo', contentHtml: imgHtml('con mèo') },
  { id: 2, label: 'B', content: 'Cat', contentHtml: `<p>Cat</p>${imgHtml('con mèo đen')}` },
  { id: 3, label: 'C', content: 'Dog', contentHtml: null },
]

test('CHOICE_ONE: bấm vào lựa chọn ảnh chọn đúng id, tên radio có mô tả ảnh', async () => {
  const onChange = vi.fn()
  render(<Mcq question={{ id: 1, type: 'CHOICE_ONE', prompt: 'P', payload: null, choices }} value={undefined} onChange={onChange} />)
  const radio = screen.getByRole('radio', { name: 'A con mèo' })
  await userEvent.click(screen.getByRole('img', { name: 'con mèo' }))
  expect(onChange).toHaveBeenCalledWith({ choiceId: 1 })
  expect(radio).toBeInTheDocument()
  expect(screen.getByRole('radio', { name: /B\s*Cat\s*con mèo đen/ })).toBeInTheDocument()
})

test('CHOICE_MANY: lựa chọn ảnh là checkbox có tên từ mô tả và chọn được', async () => {
  const onChange = vi.fn()
  render(<ChoiceMulti question={{ id: 1, type: 'CHOICE_MANY', prompt: 'P', payload: null, choices }} value={undefined} onChange={onChange} />)
  const box = screen.getByRole('checkbox', { name: 'A con mèo' })
  await userEvent.click(box)
  expect(onChange).toHaveBeenCalled()
  expect(JSON.stringify(onChange.mock.calls.at(-1)?.[0])).toContain('1')
})

test('ảnh lựa chọn có cỡ và vị trí qua data-*, không có chữ AI', () => {
  const { container } = render(<Mcq question={{ id: 1, type: 'CHOICE_ONE', prompt: 'P', payload: null, choices }} value={undefined} onChange={() => {}} />)
  const img = screen.getByRole('img', { name: 'con mèo' })
  expect(img).toHaveAttribute('data-size', 'SM')
  expect(img).toHaveAttribute('data-pos', 'left')
  expect(img.parentElement?.className).toContain('[&_img[data-size=SM]]:w-1/3')
  expect(container.textContent).not.toMatch(/\bAI\b/)
})
