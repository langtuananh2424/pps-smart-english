import { fireEvent, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'

// Tester #193: sidebar giữ vị trí cuộn khi bấm sang trang thuộc khu (shell) khác, không chỉ khi dựng lại cùng khu.
const PERMS = ['class.manage', 'report.teaching', 'class.teach', 'order.view', 'ticket.manage', 'audit.view', 'student.view']
const stub = () =>
  mockApi({
    '/api/auth/refresh': () => json(200, auth),
    '/api/me/permissions': () => json(200, { permissions: PERMS }),
  })
const navOf = (name: string) => screen.findByRole('navigation', { name })
const scrollTo = (el: HTMLElement, top: number) => {
  el.scrollTop = top
  fireEvent.scroll(el)
}

let scrollIntoView: ReturnType<typeof vi.fn>
beforeEach(() => {
  setAccessToken(null)
  localStorage.clear()
  scrollIntoView = vi.fn()
  Element.prototype.scrollIntoView = scrollIntoView as unknown as Element['scrollIntoView']
})
afterEach(() => vi.unstubAllGlobals())

test('bấm mục khu khác thật sự (giáo vụ → quản trị → giảng dạy): vị trí cuộn giữ nguyên qua từng shell', async () => {
  stub()
  const r = renderAt('/giao-vu/lop')
  const gv = await navOf('Điều hướng giáo vụ')
  await within(gv).findByRole('link', { name: 'Báo cáo buổi dạy' })
  scrollTo(gv, 240)

  await userEvent.click(within(gv).getByRole('link', { name: 'Báo cáo buổi dạy' }))
  const admin = await navOf('Điều hướng quản trị')
  expect(r.state.location.pathname).toBe('/quan-tri/buoi-day')
  expect(admin).not.toBe(gv) // đúng là shell khác dựng lại nav mới
  expect(admin.scrollTop).toBe(240)
  expect(within(admin).getByRole('link', { name: 'Báo cáo buổi dạy' })).toHaveAttribute('aria-current', 'page')

  scrollTo(admin, 310)
  // Nhóm Giảng dạy đóng sẵn: mở ra rồi bấm sang khu giảng dạy.
  await userEvent.click(within(admin).getByRole('button', { name: 'Giảng dạy' }))
  await userEvent.click(within(admin).getByRole('link', { name: 'Lớp của tôi' }))
  const teach = await navOf('Điều hướng giảng dạy')
  expect(r.state.location.pathname).toBe('/giang-day')
  expect(teach.scrollTop).toBe(310)
})

test('mở/đóng nhóm trong sidebar không làm nhảy vị trí cuộn, không gọi cuộn tới mục đang chọn', async () => {
  stub()
  renderAt('/giao-vu/lop')
  const gv = await navOf('Điều hướng giáo vụ')
  const ops = await within(gv).findByRole('button', { name: 'Vận hành' })
  scrollTo(gv, 180)
  scrollIntoView.mockClear()
  await userEvent.click(ops)
  expect(ops).toHaveAttribute('aria-expanded', 'true')
  expect(gv.scrollTop).toBe(180)
  await userEvent.click(ops)
  expect(ops).toHaveAttribute('aria-expanded', 'false')
  expect(gv.scrollTop).toBe(180)
  expect(scrollIntoView).not.toHaveBeenCalled()
})

test('thu gọn thành rail rồi đổi khu, mở rộng lại: vị trí cuộn cũ được khôi phục', async () => {
  stub()
  renderAt('/giao-vu/lop')
  const gv = await navOf('Điều hướng giáo vụ')
  await within(gv).findByRole('link', { name: 'Lớp học' })
  scrollTo(gv, 200)
  await userEvent.click(screen.getByRole('button', { name: 'Thu gọn menu' }))
  // Rail: biểu tượng nhóm là link, bấm Giảng dạy sang khu giảng dạy (shell khác) khi vẫn thu gọn.
  await userEvent.click(within(gv).getByRole('link', { name: 'Giảng dạy' }))
  await navOf('Điều hướng giảng dạy')
  await userEvent.click(screen.getByRole('button', { name: 'Mở rộng menu' }))
  const teach = await navOf('Điều hướng giảng dạy')
  expect(teach.scrollTop).toBe(200)
})

test('menu trượt điện thoại: mở ra thì mục đang chọn nằm ngoài khung được cuộn vào', async () => {
  stub()
  const spy = vi.spyOn(HTMLElement.prototype, 'getBoundingClientRect').mockImplementation(function (this: HTMLElement) {
    const below = this.getAttribute('aria-current') === 'page' && !!this.closest('#staff-drawer-giao-vu, [aria-label$="trên điện thoại"]')
    return { top: below ? 900 : 0, bottom: below ? 940 : 600, left: 0, right: 0, width: 0, height: 0, x: 0, y: 0, toJSON: () => ({}) }
  })
  try {
    renderAt('/giao-vu/cai-dat')
    await navOf('Điều hướng giáo vụ')
    scrollIntoView.mockClear()
    await userEvent.click(screen.getByRole('button', { name: 'Mở menu' }))
    const drawer = await navOf('Điều hướng giáo vụ trên điện thoại')
    expect(within(drawer).getByRole('link', { name: 'Cài đặt giáo vụ' })).toHaveAttribute('aria-current', 'page')
    expect(scrollIntoView).toHaveBeenCalledWith({ block: 'nearest', behavior: 'auto' })
  } finally {
    spy.mockRestore()
  }
})
