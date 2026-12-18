import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { setAccessToken } from '../../lib/api'
import { settingsStore } from '../settings/settingsStore'
import { auth, json, mockApi, renderAt } from '../../testUtils'

// D-211: sidebar cha - con thay rail + tab con cho khu nhân sự.
beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

const base = (list: string[]) => ({
  '/api/auth/refresh': () => json(200, auth),
  '/api/me/permissions': () => json(200, { permissions: list }),
  '/api/admin/orders?limit=50': () => json(200, { data: [], nextCursor: null }),
  '/api/admin/audit-logs?limit=50': () => json(200, { data: [], nextCursor: null }),
})
const NAV = 'Điều hướng quản trị'
const sidebar = async () => within(await screen.findByRole('navigation', { name: NAV }))

describe('StaffSidebar', () => {
  test('nhóm chứa trang hiện tại tự mở, trang con có aria-current, nhóm khác đóng', async () => {
    mockApi(base(['order.view', 'ticket.manage', 'audit.view']))
    renderAt('/quan-tri/don-hang')
    const nav = await sidebar()
    const ops = await nav.findByRole('button', { name: 'Vận hành' })
    expect(ops).toHaveAttribute('aria-expanded', 'true')
    expect(nav.getByRole('button', { name: 'Thiết lập' })).toHaveAttribute('aria-expanded', 'false')
    expect(nav.getAllByRole('link').map((a) => a.textContent)).toEqual(['Đơn hàng', 'Ticket hỗ trợ', 'Cài đặt hỗ trợ'])
    expect(nav.getByRole('link', { name: 'Đơn hàng' })).toHaveAttribute('aria-current', 'page')
    expect(nav.getByRole('link', { name: 'Ticket hỗ trợ' })).not.toHaveAttribute('aria-current')
    expect(document.getElementById(ops.getAttribute('aria-controls')!)).toBeInTheDocument()
  })

  test('mở nhiều nhóm cùng lúc, bàn phím Enter/Space bật tắt, trạng thái nhớ trên máy', async () => {
    mockApi(base(['order.view', 'audit.view']))
    renderAt('/quan-tri/don-hang')
    const user = userEvent.setup()
    const nav = await sidebar()
    const staff = await nav.findByRole('button', { name: 'Thiết lập' })
    await user.click(staff)
    expect(staff).toHaveAttribute('aria-expanded', 'true')
    expect(nav.getByRole('button', { name: 'Vận hành' })).toHaveAttribute('aria-expanded', 'true')
    expect(nav.getByRole('link', { name: 'Nhật ký thao tác' })).toBeInTheDocument()
    expect(JSON.parse(localStorage.getItem('pps-staff-nav-open')!)).toEqual(['ops', 'staff'])

    staff.focus()
    await user.keyboard('{Enter}')
    expect(staff).toHaveAttribute('aria-expanded', 'false')
    expect(nav.queryByRole('link', { name: 'Nhật ký thao tác' })).toBeNull()
    await user.keyboard(' ')
    expect(staff).toHaveAttribute('aria-expanded', 'true')
  })

  test('lọc theo quyền: chỉ audit.view thì không có nhóm Vận hành, Kinh doanh', async () => {
    mockApi(base(['audit.view']))
    renderAt('/quan-tri/nhat-ky')
    const nav = await sidebar()
    expect((await nav.findAllByRole('button')).map((b) => b.textContent)).toEqual(['Thiết lập'])
    expect(nav.getAllByRole('link').map((a) => a.textContent)).toEqual(['Nhật ký thao tác'])
  })

  test('thu gọn thành thanh icon và nhớ lựa chọn; rê chuột vào nhóm hiện trang con', async () => {
    mockApi(base(['order.view', 'ticket.manage']))
    renderAt('/quan-tri/don-hang')
    const user = userEvent.setup()
    await sidebar()
    await user.click(screen.getByRole('button', { name: 'Thu gọn menu' }))
    expect(localStorage.getItem('pps-staff-nav-collapsed')).toBe('1')
    const nav = await sidebar()
    expect(nav.queryByRole('button', { name: 'Vận hành' })).toBeNull() // không còn cây
    const group = nav.getByRole('link', { name: 'Vận hành' })
    await user.hover(group)
    const menu = await screen.findByRole('menu', { name: 'Vận hành' })
    expect(within(menu).getAllByRole('menuitem').map((a) => a.querySelector('span')?.textContent)).toEqual(['Đơn hàng', 'Ticket hỗ trợ', 'Cài đặt hỗ trợ'])

    await user.click(screen.getByRole('button', { name: 'Mở rộng menu' }))
    expect(localStorage.getItem('pps-staff-nav-collapsed')).toBe('0')
    expect((await sidebar()).getByRole('button', { name: 'Vận hành' })).toBeInTheDocument()
  })

  test('đã lưu thu gọn thì mở lại vẫn thu gọn; focus bàn phím cũng hiện menu nổi', async () => {
    localStorage.setItem('pps-staff-nav-collapsed', '1')
    mockApi(base(['order.view']))
    renderAt('/quan-tri/don-hang')
    const nav = await sidebar()
    expect(nav.queryAllByRole('button')).toHaveLength(0)
    await userEvent.setup().tab()
    ;(await nav.findByRole('link', { name: 'Vận hành' })).focus()
    expect(await screen.findByRole('menu', { name: 'Vận hành' })).toBeInTheDocument()
  })
})

describe('StaffSidebar: kiểu mới (D-211)', () => {
  test('mục đang mở có aria-current, nền brand đặc, chữ trắng; mục khác có icon và không tô', async () => {
    mockApi(base(['order.view', 'ticket.manage']))
    renderAt('/quan-tri/don-hang')
    const nav = await sidebar()
    const active = await nav.findByRole('link', { name: 'Đơn hàng' })
    expect(active).toHaveAttribute('aria-current', 'page')
    expect(active.className).toContain('bg-brand-strong')
    expect(active.className).toContain('staff-active')
    const other = nav.getByRole('link', { name: 'Ticket hỗ trợ' })
    expect(other.className).not.toContain('staff-active')
    expect(other.querySelector('span[aria-hidden="true"]')).not.toBeNull() // icon 18px
    expect(nav.getByRole('button', { name: 'Vận hành' }).className).toContain('uppercase')
  })

  test('nút thu gọn nằm ở đầu sidebar, trước cây menu; không còn hàng "Thu gọn" ở chân', async () => {
    mockApi(base(['order.view']))
    renderAt('/quan-tri/don-hang')
    const nav = await sidebar()
    const btn = screen.getByRole('button', { name: 'Thu gọn menu' })
    expect(btn.compareDocumentPosition(await nav.findByRole('button', { name: 'Vận hành' })) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
    expect(screen.queryByText('Thu gọn')).toBeNull()
  })

  test('thẻ người dùng: tên + vai trò, mở menu Bảo mật; Học viên chỉ khi có learn.access; Esc đóng và trả focus', async () => {
    mockApi(base(['order.view', 'learn.access']))
    renderAt('/quan-tri/don-hang')
    const user = userEvent.setup()
    await sidebar()
    const card = await screen.findByRole('button', { name: /Lan/ })
    expect(card).toHaveTextContent('STUDENT')
    expect(card).toHaveAttribute('aria-expanded', 'false')
    await user.click(card)
    const menu = screen.getByRole('menu', { name: 'Tài khoản' })
    expect(card).toHaveAttribute('aria-expanded', 'true')
    expect(within(menu).getByRole('menuitem', { name: 'Bảo mật' })).toHaveAttribute('href', '/quan-tri/bao-mat')
    expect(within(menu).getByRole('menuitem', { name: 'Đổi sang giao diện Học viên' })).toHaveAttribute('href', '/')
    await user.keyboard('{Escape}')
    expect(screen.queryByRole('menu', { name: 'Tài khoản' })).toBeNull()
    expect(card).toHaveFocus()
    await user.click(card)
    await user.click(document.body)
    expect(screen.queryByRole('menu', { name: 'Tài khoản' })).toBeNull()
  })

  test('không có learn.access: menu tài khoản không có mục Học viên; vẫn có nút Đăng xuất', async () => {
    mockApi(base(['order.view']))
    renderAt('/quan-tri/don-hang')
    const user = userEvent.setup()
    await sidebar()
    await user.click(await screen.findByRole('button', { name: /Lan/ }))
    const menu = screen.getByRole('menu', { name: 'Tài khoản' })
    expect(within(menu).getAllByRole('menuitem')).toHaveLength(1)
    expect(screen.getAllByRole('button', { name: 'Đăng xuất' }).length).toBeGreaterThan(0)
  })

  test('thu gọn: chân chỉ còn avatar (mở cùng menu) và nút đăng xuất icon', async () => {
    localStorage.setItem('pps-staff-nav-collapsed', '1')
    mockApi(base(['order.view']))
    renderAt('/quan-tri/don-hang')
    const user = userEvent.setup()
    await sidebar()
    expect(await screen.findByRole('button', { name: 'Mở rộng menu' })).toBeInTheDocument()
    const avatar = screen.getByRole('button', { name: 'Tài khoản Lan' })
    expect(screen.getByRole('button', { name: 'Đăng xuất' })).toHaveTextContent('')
    await user.click(avatar)
    expect(within(screen.getByRole('menu', { name: 'Tài khoản' })).getByRole('menuitem', { name: 'Bảo mật' })).toBeInTheDocument()
  })
})

describe('nền nội dung khu nhân sự', () => {
  test('main có data-shell=staff và không có đường kẻ lề của preset Sổ tay', async () => {
    settingsStore.applyBuiltinPreset('notebook')
    mockApi(base(['order.view']))
    const { container } = (renderAt('/quan-tri/don-hang'), { container: document.body })
    await sidebar()
    const main = container.querySelector('main')!
    expect(main).toHaveAttribute('data-shell', 'staff')
    expect(main.querySelector(':scope > span[aria-hidden="true"]')).toBeNull()
    settingsStore.applyBuiltinPreset('pps-default')
  })
})

describe('thẻ người dùng: tên vai trò', () => {
  test('hiện roleName khi có, không thì dùng mã role', async () => {
    const withName = { ...auth, user: { ...auth.user, role: 'ADMIN', roleName: 'Quản trị viên' } }
    mockApi({ ...base(['order.view']), '/api/auth/refresh': () => json(200, withName) })
    renderAt('/quan-tri/don-hang')
    const card = await screen.findByRole('button', { name: /Lan/ })
    expect(card).toHaveTextContent('Quản trị viên')
    expect(card).not.toHaveTextContent('ADMIN')
  })
})

describe('menu trượt trên điện thoại', () => {
  test('mở bằng ☰, có cây cha - con và hành động tài khoản; Esc đóng và trả focus về ☰', async () => {
    mockApi(base(['order.view', 'audit.view']))
    renderAt('/quan-tri/don-hang')
    const user = userEvent.setup()
    const trigger = await screen.findByRole('button', { name: 'Mở menu' })
    expect(screen.queryByRole('dialog')).toBeNull()
    await user.click(trigger)
    const dialog = screen.getByRole('dialog', { name: 'Menu điều hướng' })
    expect(dialog).toHaveAttribute('aria-modal', 'true')
    expect(document.body.style.overflow).toBe('hidden')
    await waitFor(() => expect(within(dialog).getByRole('button', { name: 'Đóng menu' })).toHaveFocus())
    expect(within(dialog).getByRole('button', { name: 'Vận hành' })).toHaveAttribute('aria-expanded', 'true')
    expect(within(dialog).getByRole('link', { name: 'Đơn hàng' })).toHaveAttribute('aria-current', 'page')
    expect(within(dialog).getByRole('link', { name: 'Bảo mật' })).toHaveAttribute('href', '/quan-tri/bao-mat')
    expect(within(dialog).getByText('Lan')).toBeInTheDocument()
    expect(within(dialog).getByRole('button', { name: 'Đăng xuất' })).toBeInTheDocument()

    await user.keyboard('{Escape}')
    expect(screen.queryByRole('dialog')).toBeNull()
    expect(document.body.style.overflow).toBe('')
    expect(trigger).toHaveFocus()
  })

  test('đóng bằng nền mờ, nút đóng và khi bấm link chuyển trang', async () => {
    mockApi(base(['order.view', 'audit.view']))
    const router = renderAt('/quan-tri/don-hang')
    const user = userEvent.setup()
    const open = async () => {
      await user.click(await screen.findByRole('button', { name: 'Mở menu' }))
      return screen.getByRole('dialog')
    }
    await open()
    await user.click(screen.getByTestId('staff-drawer-backdrop'))
    expect(screen.queryByRole('dialog')).toBeNull()

    await user.click((await open(), screen.getByRole('button', { name: 'Đóng menu' })))
    expect(screen.queryByRole('dialog')).toBeNull()

    const dialog = await open()
    await user.click(within(dialog).getByRole('button', { name: 'Thiết lập' }))
    await user.click(within(dialog).getByRole('link', { name: 'Nhật ký thao tác' }))
    await waitFor(() => expect(router.state.location.pathname).toBe('/quan-tri/nhat-ky'))
    expect(screen.queryByRole('dialog')).toBeNull()
  })
})
