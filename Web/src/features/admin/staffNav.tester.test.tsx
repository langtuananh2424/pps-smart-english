import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'
import { canVisitNext, staffGroups } from './menu'

// Tester D-211 (#159): độ bền localStorage, bẫy Tab của menu trượt, vùng chạm 48px (SRS 3.1), quyền khớp route guard.
beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

const base = (list: string[]) => ({
  '/api/auth/refresh': () => json(200, auth),
  '/api/me/permissions': () => json(200, { permissions: list }),
  '/api/admin/orders?limit=50': () => json(200, { data: [], nextCursor: null }),
  '/api/admin/audit-logs?limit=50': () => json(200, { data: [], nextCursor: null }),
})
const NAV = 'Điều hướng quản trị'

describe('localStorage hỏng hoặc lạ', () => {
  test.each([
    ['JSON hỏng', '{bad'],
    ['không phải mảng', '{"a":1}'],
    ['null', 'null'],
    ['phần tử lạ và id không tồn tại', '["zzz", 5, null, {"x":1}, "staff"]'],
  ])('%s: vẫn dựng sidebar, nhóm của trang hiện tại mở', async (_, raw) => {
    localStorage.setItem('pps-staff-nav-open', raw)
    localStorage.setItem('pps-staff-nav-collapsed', 'rác')
    mockApi(base(['order.view', 'audit.view']))
    renderAt('/quan-tri/don-hang')
    const nav = within(await screen.findByRole('navigation', { name: NAV }))
    expect(await nav.findByRole('button', { name: 'Vận hành' })).toHaveAttribute('aria-expanded', 'true')
    expect(nav.getByRole('link', { name: 'Đơn hàng' })).toHaveAttribute('aria-current', 'page')
  })

  test('localStorage ném lỗi (chế độ riêng tư): không sập, bật tắt nhóm vẫn chạy', async () => {
    const get = vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
      throw new Error('denied')
    })
    const set = vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new Error('denied')
    })
    try {
      mockApi(base(['order.view', 'audit.view']))
      renderAt('/quan-tri/don-hang')
      const nav = within(await screen.findByRole('navigation', { name: NAV }))
      const staff = await nav.findByRole('button', { name: 'Thiết lập' })
      await userEvent.click(staff)
      expect(staff).toHaveAttribute('aria-expanded', 'true')
    } finally {
      get.mockRestore()
      set.mockRestore()
    }
  })
})

describe('menu trượt trên điện thoại', () => {
  test('Tab ở phần tử cuối quay về đầu, Shift+Tab ở đầu sang cuối (bẫy focus)', async () => {
    mockApi(base(['order.view', 'audit.view']))
    renderAt('/quan-tri/don-hang')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Mở menu' }))
    const dialog = screen.getByRole('dialog', { name: 'Menu điều hướng' })
    const close = within(dialog).getByRole('button', { name: 'Đóng menu' })
    await waitFor(() => expect(close).toHaveFocus())
    await user.tab({ shift: true })
    expect(within(dialog).getByRole('button', { name: 'Đăng xuất' })).toHaveFocus()
    await user.tab()
    expect(close).toHaveFocus()
  })

  // SRS 3.1: vùng chạm tối thiểu 48x48px trên di động. jsdom không đo được, nên kiểm lớp chiều cao tối thiểu (>= 12 = 48px).
  test('mọi nút và link trong menu trượt có vùng chạm >= 48px', async () => {
    mockApi(base(['order.view', 'audit.view']))
    renderAt('/quan-tri/don-hang')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Mở menu' }))
    const dialog = screen.getByRole('dialog', { name: 'Menu điều hướng' })
    const small = [...dialog.querySelectorAll<HTMLElement>('a[href],button')]
      .filter((el) => !el.closest('[hidden]'))
      .filter((el) => !/(^|\s)(min-h-12|h-12|min-h-\[48px\]|h-\[48px\]|size-12|min-h-14|h-14)(\s|$)/.test(el.className))
      .map((el) => `${el.textContent?.trim() || el.getAttribute('aria-label')}: ${el.className.match(/(min-)?h-\S+/)?.[0] ?? '?'}`)
    expect(small).toEqual([])
  })
})

describe('quyền: mọi trang con hiện ra đều vào được theo route guard', () => {
  const PERMS = ['report.view', 'product.manage', 'activation.manage', 'order.view', 'ticket.manage', 'student.view', 'cms.content',
    'class.manage', 'report.teaching', 'class.teach', 'rbac.manage', 'user.lock', 'audit.view']
  test.each(PERMS)('chỉ có %s: không có trang con nào cần quyền khác, và khu vực của link cho phép vào', (perm) => {
    const perms = new Set([perm])
    for (const g of staffGroups(perms)) {
      for (const it of g.items) {
        expect([it.perm, ...(it.or ?? [])]).toContain(perm)
        expect(canVisitNext(it.to, perms, false)).toBe(true)
      }
    }
  })
})

// Lỗi có từ trước đợt này (không do D-211): route /giao-vu/nhap-hoc-vien cho student.provision (giao-vu/routes.tsx:43)
// nhưng canVisitNext chặn /giao-vu nếu thiếu class.manage, nên đăng nhập với ?next= tới trang nhập học viên bị đẩy về trang chủ.
// Lỗi có từ trước, ngoài phạm vi đợt này; chờ chủ dự án quyết định.
test.skip('chỉ có student.provision: canVisitNext cho vào trang Nhập học viên mà menu hiện ra', () => {
  const perms = new Set(['student.provision'])
  expect(staffGroups(perms).flatMap((g) => g.items.map((i) => i.to))).toEqual(['/giao-vu/nhap-hoc-vien'])
  expect(canVisitNext('/giao-vu/nhap-hoc-vien', perms, false)).toBe(true)
})

// Đợt sửa lần 2: thẻ người dùng (popover Bảo mật / Học viên) và độ tương phản mục đang chọn.
describe('thẻ người dùng ở chân sidebar', () => {
  const cardIn = async () => {
    const aside = (await screen.findByRole('navigation', { name: NAV })).closest('aside') as HTMLElement
    return { aside, card: await within(aside).findByRole('button', { name: /Lan/ }) }
  }

  test('mở bằng bấm: focus vào mục đầu, mũi tên xoay vòng, Esc đóng và trả focus về thẻ', async () => {
    mockApi(base(['order.view', 'learn.access']))
    renderAt('/quan-tri/don-hang')
    const user = userEvent.setup()
    const { aside, card } = await cardIn()
    expect(card).toHaveAttribute('aria-haspopup', 'menu')
    await user.click(card)
    expect(card).toHaveAttribute('aria-expanded', 'true')
    const menu = within(aside).getByRole('menu', { name: 'Tài khoản' })
    const items = within(menu).getAllByRole('menuitem')
    expect(items.map((i) => i.textContent?.trim())).toEqual(['Bảo mật', 'Đổi sang giao diện Học viên'])
    await waitFor(() => expect(items[0]).toHaveFocus())
    await user.keyboard('{ArrowDown}')
    expect(items[1]).toHaveFocus()
    await user.keyboard('{ArrowDown}')
    expect(items[0]).toHaveFocus()
    await user.keyboard('{ArrowUp}')
    expect(items[1]).toHaveFocus()
    await user.keyboard('{Escape}')
    expect(within(aside).queryByRole('menu')).toBeNull()
    expect(card).toHaveFocus()
    expect(card).toHaveAttribute('aria-expanded', 'false')
  })

  test('bấm ra ngoài thì đóng; Tab rời menu thì menu không còn mở lơ lửng', async () => {
    mockApi(base(['order.view', 'learn.access']))
    renderAt('/quan-tri/don-hang')
    const user = userEvent.setup()
    const { aside, card } = await cardIn()
    await user.click(card)
    expect(within(aside).getByRole('menu')).toBeInTheDocument()
    await user.click(document.body)
    expect(within(aside).queryByRole('menu')).toBeNull()

    await user.click(card)
    await waitFor(() => expect(within(aside).getAllByRole('menuitem')[0]).toHaveFocus())
    await user.tab()
    await user.tab()
    await user.tab()
    const menu = within(aside).queryByRole('menu')
    // Focus đã ra khỏi menu thì menu phải đóng (không để popover mở lơ lửng, WAI-ARIA menu button).
    expect(menu === null || menu.contains(document.activeElement)).toBe(true)
  })

  test('không có learn.access thì không có mục đổi sang Học viên', async () => {
    mockApi(base(['order.view']))
    renderAt('/quan-tri/don-hang')
    const user = userEvent.setup()
    const { aside, card } = await cardIn()
    await user.click(card)
    const menu = within(aside).getByRole('menu')
    expect(within(menu).getAllByRole('menuitem').map((i) => i.textContent?.trim())).toEqual(['Bảo mật'])
    expect(screen.queryByRole('link', { name: /Học viên/ })).toBeNull()
  })

  test('menu trượt: có learn.access mới hiện mục Học viên', async () => {
    mockApi(base(['order.view']))
    renderAt('/quan-tri/don-hang')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Mở menu' }))
    expect(within(screen.getByRole('dialog')).queryByRole('link', { name: /Đổi sang giao diện Học viên/ })).toBeNull()
  })
})

// NFR-USAB-02 (WCAG 2.1 AA): chữ thường (15px) cần tương phản >= 4.5:1 với nền.
describe('độ tương phản mục đang chọn', () => {
  const lum = (hex: string) => {
    const c = [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16) / 255).map((x) => (x <= 0.03928 ? x / 12.92 : ((x + 0.055) / 1.055) ** 2.4))
    return 0.2126 * c[0] + 0.7152 * c[1] + 0.0722 * c[2]
  }
  const ratio = (a: string, b: string) => {
    const [x, y] = [lum(a), lum(b)].sort((m, n) => n - m)
    return (x + 0.05) / (y + 0.05)
  }

  test('chữ trắng trên nền của mục đang chọn đạt 4.5:1 ở mọi preset dựng sẵn', async () => {
    const { BUILTIN_PRESETS } = await import('../settings/types')
    const { ACTIVE } = await import('./StaffTree')
    // ACTIVE dùng token nào thì lấy màu preset tương ứng (bg-brand-strong → brandStrong, bg-brand → brand).
    const key = /(^|\s)bg-brand-strong(\s|$)/.test(ACTIVE) ? 'brandStrong' : /(^|\s)bg-brand(\s|$)/.test(ACTIVE) ? 'brand' : null
    expect(key).not.toBeNull()
    const bad = BUILTIN_PRESETS.map((p) => ({ id: p.id, bg: p.colors[key as 'brand'], r: ratio('#ffffff', p.colors[key as 'brand']) }))
      .filter((x) => /text-white/.test(ACTIVE) && x.r < 4.5)
      .map((x) => `${x.id} ${x.bg} ${x.r.toFixed(2)}:1`)
    expect(bad).toEqual([])
  })
})

test.each([
  ['/giang-day', 'Lớp của tôi'],
  ['/giang-day/lop/3/bai-giao/5', 'Lớp của tôi'],
  ['/giang-day/bai-giao', 'Bài đã giao'],
  ['/giang-day/lich', 'Lịch dạy'],
])('khu giảng dạy: %s chỉ sáng mục %s', async (path, label) => {
  const { subActive } = await import('./StaffTree')
  const items = staffGroups(new Set(['class.teach'])).flatMap((g) => g.items)
  expect(items.filter((i) => subActive(i, path)).map((i) => i.label)).toEqual([label])
})
