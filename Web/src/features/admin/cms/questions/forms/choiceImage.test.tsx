import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { ChoiceEditor } from './choiceForms'
import { joinChoiceHtml, splitChoiceHtml } from './choiceImg'
import type { Draft } from '../types'
import * as upload from '../upload'

const ch = (label: string, contentHtml = '') => ({ uid: label, label, contentHtml, isCorrect: false, explanation: '' })

function Harness({ initial, errors = {} }: { initial: string; errors?: Record<string, string> }) {
  const [draft, setDraft] = useState({ type: 'CHOICE_ONE', payload: {}, answerKey: {}, choices: [ch('A', initial), ch('B')] } as unknown as Draft)
  return (
    <>
      <ChoiceEditor draft={draft} patch={(p) => setDraft({ ...draft, ...p })} errors={errors} elements={[]} layout={null} />
      <output data-testid="html">{draft.choices[0].contentHtml}</output>
    </>
  )
}
const html = () => screen.getByTestId('html').textContent ?? ''
const file = new File(['x'], 'a.png', { type: 'image/png' })
const mockUpload = (id: number) => vi.spyOn(upload, 'uploadImage').mockResolvedValue({ id, url: `http://s/${id}`, width: 4, height: 3 })

afterEach(() => vi.restoreAllMocks())

test('tách và ghép html lựa chọn giữ chữ và thuộc tính ảnh', () => {
  const h = '<img src="u" data-asset-id="7" alt="mèo" data-size="LG" data-pos="top"><p>Cat</p>'
  const { text, img } = splitChoiceHtml(h)
  expect(text).toBe('<p>Cat</p>')
  expect(img).toEqual({ assetId: '7', src: 'u', alt: 'mèo', size: 'LG', pos: 'top' })
  expect(joinChoiceHtml(text, img)).toContain('data-pos="top"')
  expect(splitChoiceHtml('<p>x</p>').img).toBeNull()
})

test('thêm ảnh gọi uploadImage, ghi data-asset-id, cỡ Vừa, căn Giữa', async () => {
  const up = mockUpload(9)
  render(<Harness initial="" />)
  await userEvent.click(screen.getAllByRole('button', { name: '⋯ Thêm' })[0])
  await userEvent.click(screen.getAllByRole('button', { name: 'Thêm ảnh' })[0])
  await userEvent.upload(screen.getByLabelText('Tệp ảnh lựa chọn 1'), file)
  expect(up).toHaveBeenCalledWith(file)
  expect(html()).toContain('data-asset-id="9"')
  expect(html()).toContain('data-size="MD"')
  expect(html()).toContain('data-pos="center"')
})

test('thiếu mô tả hiện lỗi tại ô; nhập mô tả thì hết', async () => {
  render(<Harness initial='<img src="u" data-asset-id="7" alt="" data-size="MD" data-pos="center">' />)
  expect(screen.getByText('Ảnh cần mô tả')).toBeInTheDocument()
  await userEvent.type(screen.getByLabelText('Mô tả ảnh lựa chọn 1'), 'mèo')
  expect(screen.queryByText('Ảnh cần mô tả')).not.toBeInTheDocument()
  expect(html()).toContain('alt="mèo"')
})

test('đổi cỡ và căn', async () => {
  render(<Harness initial='<img src="u" data-asset-id="7" alt="a" data-size="MD" data-pos="center">' />)
  await userEvent.selectOptions(screen.getByLabelText('Cỡ ảnh lựa chọn 1'), 'LG')
  await userEvent.selectOptions(screen.getByLabelText('Căn ảnh lựa chọn 1'), 'bottom')
  expect(html()).toContain('data-size="LG"')
  expect(html()).toContain('data-pos="bottom"')
})

test('thay ảnh giữ mô tả, cỡ, vị trí; xóa ảnh bỏ img', async () => {
  mockUpload(10)
  render(<Harness initial='<img src="u" data-asset-id="7" alt="mèo" data-size="SM" data-pos="left">' />)
  await userEvent.upload(screen.getByLabelText('Tệp ảnh lựa chọn 1'), file)
  expect(html()).toContain('data-asset-id="10"')
  expect(html()).toContain('alt="mèo"')
  expect(html()).toContain('data-size="SM"')
  expect(html()).toContain('data-pos="left"')
  await userEvent.click(screen.getByRole('button', { name: 'Xóa ảnh' }))
  expect(html()).not.toContain('<img')
})

test('Cắt ảnh mở hộp thoại, Esc đóng', async () => {
  render(<Harness initial='<img src="u" data-asset-id="7" alt="a" data-size="MD" data-pos="center">' />)
  await userEvent.click(screen.getByRole('button', { name: 'Cắt ảnh' }))
  expect(screen.getByRole('dialog', { name: 'Cắt ảnh' })).toBeInTheDocument()
  await userEvent.keyboard('{Escape}')
  expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
})

test('⋯ Thêm: ẩn ảnh và giải thích riêng, tự mở khi lựa chọn đã có ảnh hoặc giải thích', async () => {
  const { unmount } = render(<Harness initial="" />)
  expect(screen.queryByLabelText('Giải thích lựa chọn 1')).toBeNull()
  const more = screen.getAllByRole('button', { name: '⋯ Thêm' })[0]
  expect(more).toHaveAttribute('aria-expanded', 'false')
  await userEvent.click(more)
  expect(screen.getByLabelText('Giải thích lựa chọn 1')).toBeInTheDocument()
  unmount()
  render(<Harness initial='<img src="u" data-asset-id="7" alt="mèo" data-size="MD" data-pos="center">' />)
  expect(screen.getByLabelText('Giải thích lựa chọn 1')).toBeInTheDocument()
  expect(screen.queryByLabelText('Giải thích lựa chọn 2')).toBeNull()
})
