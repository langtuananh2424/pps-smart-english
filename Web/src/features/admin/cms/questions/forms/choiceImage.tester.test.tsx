import { act, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import type { Draft } from '../types'
import * as upload from '../upload'
import { ChoiceEditor } from './choiceForms'
import { joinChoiceHtml, splitChoiceHtml } from './choiceImg'

// Tester D-196: tách/ghép HTML ở biên, thay ảnh khi đang sửa, lỗi tải, a11y hộp thoại cắt.
const ch = (label: string, contentHtml = '') => ({ uid: label, label, contentHtml, isCorrect: false, explanation: '' })

// Giống QuestionForm: patch cập nhật theo hàm (setDraft((d) => ...)).
function Harness({ initial }: { initial: string }) {
  const [draft, setDraft] = useState({ type: 'CHOICE_ONE', payload: {}, answerKey: {}, choices: [ch('A', initial), ch('B')] } as unknown as Draft)
  return (
    <>
      <ChoiceEditor draft={draft} patch={(p) => setDraft((d) => ({ ...d, ...p }))} errors={{}} elements={[]} layout={null} />
      <output data-testid="html">{draft.choices[0].contentHtml}</output>
    </>
  )
}
const html = () => screen.getByTestId('html').textContent ?? ''
const file = new File(['x'], 'a.png', { type: 'image/png' })
const IMG = '<img src="u" data-asset-id="7" alt="mèo" data-size="SM" data-pos="left">'

afterEach(() => vi.restoreAllMocks())

describe('choiceImg: tách/ghép ở biên', () => {
  test('HTML rỗng', () => {
    expect(splitChoiceHtml('')).toEqual({ text: '', img: null })
    expect(joinChoiceHtml('', null)).toBe('')
  })

  test('ảnh giữa chữ: chữ còn đủ, ghép lại vẫn một ảnh', () => {
    const { text, img } = splitChoiceHtml('<p>Con <img data-asset-id="7" alt="mèo"> đen</p>')
    expect(img?.assetId).toBe('7')
    expect(text).not.toContain('<img')
    expect(new DOMParser().parseFromString(text, 'text/html').body.textContent).toBe('Con  đen')
    const back = joinChoiceHtml(text, img)
    expect(back.match(/<img/g)).toHaveLength(1)
  })

  test('nhiều ảnh: tách lần lượt không mất ảnh nào', () => {
    const two = '<img data-asset-id="1" alt="a"><img data-asset-id="2" alt="b"><p>x</p>'
    const { text, img } = splitChoiceHtml(two)
    expect(img?.assetId).toBe('1')
    expect(joinChoiceHtml(text, img).match(/data-asset-id/g)).toHaveLength(2)
  })

  test('ảnh không có data-asset-id không bị coi là ảnh lựa chọn', () => {
    expect(splitChoiceHtml('<img src="http://x/y.png" alt="z">').img).toBeNull()
  })

  test('mặc định cỡ Vừa, căn Giữa khi thiếu thuộc tính', () => {
    expect(splitChoiceHtml('<img data-asset-id="1" alt="a">').img).toMatchObject({ size: 'MD', pos: 'center' })
  })

  test('alt chứa dấu nháy và thẻ: ghép ra đúng một thẻ img, không sinh thuộc tính on*', () => {
    const alt = `x" onerror="alert(1)' <script>alert(2)</script>`
    const out = joinChoiceHtml('<p>t</p>', { assetId: '5', src: 'u', alt, size: 'SM', pos: 'top' })
    const body = new DOMParser().parseFromString(out, 'text/html').body
    const imgs = body.querySelectorAll('img')
    expect(imgs).toHaveLength(1)
    expect(imgs[0].getAttribute('alt')).toBe(alt)
    expect(imgs[0].getAttributeNames().some((n) => n.startsWith('on'))).toBe(false)
    expect(body.querySelector('script')).toBeNull()
    expect(splitChoiceHtml(out).img?.alt).toBe(alt)
  })

  test('tách HTML có handler không chạy handler (DOMParser trơ)', () => {
    const spy = vi.fn()
    ;(window as unknown as { __x: () => void }).__x = spy
    splitChoiceHtml('<img data-asset-id="1" alt="a" src="x" onerror="window.__x()"><svg onload="window.__x()"></svg>')
    expect(spy).not.toHaveBeenCalled()
  })
})

describe('ChoiceImage trong ChoiceEditor', () => {
  test('mô tả gõ trong lúc đang tải ảnh thay thế không bị mất', async () => {
    let resolve!: (v: upload.UploadedImage) => void
    vi.spyOn(upload, 'uploadImage').mockReturnValue(new Promise((r) => (resolve = r)))
    render(<Harness initial={IMG} />)
    await userEvent.upload(screen.getByLabelText('Tệp ảnh lựa chọn 1'), file)
    const alt = screen.getByLabelText('Mô tả ảnh lựa chọn 1')
    await userEvent.clear(alt)
    await userEvent.type(alt, 'con mèo đen')
    await act(async () => resolve({ id: 10, url: 'http://s/10', width: 4, height: 3 }))
    expect(html()).toContain('data-asset-id="10"')
    expect(html()).toContain('alt="con mèo đen"')
  })

  test('chữ của lựa chọn gõ trong lúc đang tải ảnh không bị mất', async () => {
    let resolve!: (v: upload.UploadedImage) => void
    vi.spyOn(upload, 'uploadImage').mockReturnValue(new Promise((r) => (resolve = r)))
    render(<Harness initial={IMG} />)
    await userEvent.upload(screen.getByLabelText('Tệp ảnh lựa chọn 1'), file)
    // giải thích là ô thường, sửa trong lúc chờ để xem lựa chọn có bị ghi đè bằng bản cũ không
    await userEvent.type(screen.getByLabelText('Giải thích lựa chọn 1'), 'vì là mèo')
    await act(async () => resolve({ id: 10, url: 'http://s/10', width: 4, height: 3 }))
    expect(html()).toContain('data-asset-id="10"')
    expect(screen.getByLabelText('Giải thích lựa chọn 1')).toHaveValue('vì là mèo')
  })

  test('tải ảnh lỗi: báo lỗi, ảnh cũ và thuộc tính giữ nguyên', async () => {
    vi.spyOn(upload, 'uploadImage').mockRejectedValue(new Error('Tệp vượt quá 10 MB.'))
    render(<Harness initial={IMG} />)
    await userEvent.upload(screen.getByLabelText('Tệp ảnh lựa chọn 1'), file)
    expect(await screen.findByRole('alert')).toHaveTextContent('Tệp vượt quá 10 MB.')
    expect(html()).toContain('data-asset-id="7"')
    expect(html()).toContain('alt="mèo"')
  })

  test('ô chọn tệp chỉ nhận JPEG, PNG, WebP, GIF', async () => {
    render(<Harness initial="" />)
    await userEvent.click(screen.getAllByRole('button', { name: '⋯ Thêm' })[0])
    expect(screen.getByLabelText('Tệp ảnh lựa chọn 1')).toHaveAttribute('accept', 'image/jpeg,image/png,image/webp,image/gif')
  })

  test('không hiện chữ "AI" trên khối ảnh và hộp thoại cắt', async () => {
    const { container } = render(<Harness initial={IMG} />)
    await userEvent.click(screen.getByRole('button', { name: 'Cắt ảnh' }))
    expect(container.textContent).not.toMatch(/\bAI\b/)
  })
})

describe('Hộp thoại cắt ảnh: a11y', () => {
  test('mở thì tiêu điểm vào trong hộp thoại', async () => {
    render(<Harness initial={IMG} />)
    await userEvent.click(screen.getByRole('button', { name: 'Cắt ảnh' }))
    const dialog = screen.getByRole('dialog', { name: 'Cắt ảnh' })
    expect(dialog).toContainElement(document.activeElement as HTMLElement)
  })

  test('Hủy thì tiêu điểm trở lại nút Cắt ảnh', async () => {
    render(<Harness initial={IMG} />)
    await userEvent.click(screen.getByRole('button', { name: 'Cắt ảnh' }))
    await userEvent.click(screen.getByRole('button', { name: 'Hủy' }))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Cắt ảnh' })).toHaveFocus()
  })

  test('chưa chọn vùng mà bấm Cắt thì báo lỗi, không tải lên', async () => {
    const up = vi.spyOn(upload, 'uploadImage')
    render(<Harness initial={IMG} />)
    await userEvent.click(screen.getByRole('button', { name: 'Cắt ảnh' }))
    await userEvent.click(screen.getByRole('button', { name: 'Cắt' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Kéo trên ảnh để chọn vùng cần giữ.')
    expect(up).not.toHaveBeenCalled()
  })
})
