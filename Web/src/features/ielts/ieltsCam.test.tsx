import { QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { makeQueryClient } from '../../lib/queryClient'
import { json, mockApi } from '../../testUtils'
import { CAM_DOCK_ID } from './ExamHeader'
import { SMALL } from './useMedia'
import { IeltsCam } from './IeltsCam'

// D-163, Figma 286:9608 (kéo thu gọn), 290:1613 (gợi ý dài trên màn ngang).
const hints = [{ questionId: 1, hints: [{ id: 1, content: 'Tìm từ khóa', detail: 'Chi tiết dài' }] }]
const mount = (openKey?: number) =>
  render(<QueryClientProvider client={makeQueryClient()}><span id={CAM_DOCK_ID} /><IeltsCam bankId={7} attemptId={9} questionId={1} hidden={false} openKey={openKey} /></QueryClientProvider>)
// jsdom không có PointerEvent: dùng MouseEvent mang tọa độ
const ptr = (el: Element, type: string, x = 0, y = 0) => fireEvent(el, new MouseEvent(type, { bubbles: true, clientX: x, clientY: y }))
const camBtn = () => screen.findByRole('button', { name: 'Hỏi Cam' })

beforeEach(() => { mockApi({ '/api/attempts/9/hints': () => json(200, hints) }) })
afterEach(() => { vi.restoreAllMocks(); vi.unstubAllGlobals() })

describe('IeltsCam', () => {
  test('vào bài không tự mở; bấm Cam mới mở', async () => {
    mount()
    const b = await camBtn()
    expect(b).toHaveAttribute('aria-expanded', 'false')
    expect(screen.queryByRole('region', { name: 'Gợi ý của Cam' })).not.toBeInTheDocument()
    await userEvent.click(b)
    expect(screen.getByRole('region', { name: 'Gợi ý của Cam' })).toHaveTextContent('Tìm từ khóa')
  })

  test('openKey đổi (sai đủ ngưỡng) thì Cam tự mở', async () => {
    mount(2)
    expect(await screen.findByRole('region', { name: 'Gợi ý của Cam' })).toBeInTheDocument()
  })

  test('kéo Cam vào vùng × thì thu lên đầu trang; chạm Cam ở đó đưa về góc và mở', async () => {
    mount()
    const b = await camBtn()
    ptr(b, 'pointerdown', 300, 300)
    ptr(b, 'pointermove', 100, 200)
    const zone = document.querySelector('[data-over]') as HTMLElement
    expect(zone).toHaveAttribute('data-over', 'false')
    vi.spyOn(zone, 'getBoundingClientRect').mockReturnValue({ left: 80, top: 180, width: 40, height: 40 } as DOMRect)
    ptr(b, 'pointermove', 100, 200)
    expect(zone).toHaveAttribute('data-over', 'true')
    ptr(b, 'pointerup')
    await userEvent.click(await screen.findByRole('button', { name: 'Đưa Cam về góc dưới' }))
    expect(screen.getByRole('region', { name: 'Gợi ý của Cam' })).toBeInTheDocument()
  })

  test('thả ngoài vùng × thì Cam về góc, không bật bong bóng', async () => {
    mount()
    const b = await camBtn()
    ptr(b, 'pointerdown', 300, 300)
    ptr(b, 'pointermove', 100, 200)
    ptr(b, 'pointerup')
    fireEvent.click(b)
    expect(b).toHaveAttribute('aria-expanded', 'false')
    expect(document.querySelector('[data-over]')).toBeNull()
  })

  test('bàn phím: nút "Thu Cam lên đầu trang" trong bong bóng', async () => {
    mount()
    await userEvent.click(await camBtn())
    await userEvent.click(screen.getByRole('button', { name: 'Thu Cam lên đầu trang' }))
    expect(screen.getByRole('button', { name: 'Đưa Cam về góc dưới' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Hỏi Cam' })).not.toBeInTheDocument()
  })

  test('điện thoại dọc: Cam thu gọn nằm trên thanh đầu, chạm thì mở bong bóng', async () => {
    vi.stubGlobal('matchMedia', (q: string) => ({ matches: q === SMALL, media: q, addEventListener() {}, removeEventListener() {} }))
    mount()
    const btn = await camBtn()
    expect(document.getElementById(CAM_DOCK_ID)).toContainElement(btn)
    await userEvent.click(btn)
    expect(screen.getByRole('region', { name: 'Gợi ý của Cam' })).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Thu gọn Cam' }))
    expect(document.getElementById(CAM_DOCK_ID)).toContainElement(await camBtn())
  })

  test('màn ngang: bong bóng cao hơn khoảng trống phía trên Cam thì mở popup có Quay lại bài', async () => {
    vi.stubGlobal('matchMedia', (q: string) => ({ matches: true, media: q, addEventListener() {}, removeEventListener() {} }))
    vi.spyOn(HTMLElement.prototype, 'scrollHeight', 'get').mockReturnValue(400)
    vi.spyOn(HTMLElement.prototype, 'getBoundingClientRect').mockReturnValue({ top: 150 } as DOMRect)
    mount()
    await userEvent.click(await camBtn())
    const dlg = await screen.findByRole('alertdialog')
    expect(dlg).toHaveTextContent('Gợi ý của Cam')
    expect(dlg).toHaveTextContent('Chi tiết dài')
    expect(screen.queryByRole('region', { name: 'Gợi ý của Cam' })).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Quay lại bài' }))
    expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Hỏi Cam' })).toHaveAttribute('aria-expanded', 'false')
  })
})
