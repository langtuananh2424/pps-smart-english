import { cleanup, fireEvent, screen } from '@testing-library/react'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'

// #193: đổi khu làm sidebar dựng lại nhưng vị trí cuộn của menu phải được giữ.
beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

test('sidebar nhớ vị trí cuộn qua lần dựng lại và đưa mục đang chọn vào tầm nhìn khi nằm ngoài', async () => {
  mockApi({
    '/api/auth/refresh': () => json(200, auth),
    '/api/me/permissions': () => json(200, { permissions: ['order.view', 'ticket.manage', 'audit.view'] }),
    '/api/admin/orders?limit=50': () => json(200, { data: [], nextCursor: null }),
  })
  renderAt('/quan-tri/don-hang')
  const nav = await screen.findByRole('navigation', { name: 'Điều hướng quản trị' })
  nav.scrollTop = 137
  fireEvent.scroll(nav)
  cleanup()

  const scrollIntoView = vi.fn()
  Element.prototype.scrollIntoView = scrollIntoView
  renderAt('/quan-tri/don-hang')
  const again = await screen.findByRole('navigation', { name: 'Điều hướng quản trị' })
  expect(again.scrollTop).toBe(137)
  expect(scrollIntoView).not.toHaveBeenCalled() // jsdom đo hình học bằng 0: mục đang chọn coi như đã thấy

  // Mục đang chọn nằm ngoài khung nhìn thì cuộn vào, không hoạt ảnh.
  cleanup()
  const spy = vi.spyOn(HTMLElement.prototype, 'getBoundingClientRect').mockImplementation(function (this: HTMLElement) {
    const outside = this.getAttribute('aria-current') === 'page'
    return { top: outside ? 900 : 0, bottom: outside ? 940 : 600, left: 0, right: 0, width: 0, height: 0, x: 0, y: 0, toJSON: () => ({}) }
  })
  renderAt('/quan-tri/don-hang')
  expect(await screen.findByRole('link', { name: 'Đơn hàng' })).toHaveAttribute('aria-current', 'page')
  expect(scrollIntoView).toHaveBeenCalledWith({ block: 'nearest', behavior: 'auto' })
  spy.mockRestore()
})
