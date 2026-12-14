import { screen, within } from '@testing-library/react'
import { setAccessToken } from '../../lib/api'
import { auth, json, mockApi, renderAt } from '../../testUtils'

beforeEach(() => setAccessToken(null))
afterEach(() => vi.unstubAllGlobals())

const base = (list: string[]) => ({ '/api/auth/refresh': () => json(200, auth), '/api/me/permissions': () => json(200, { permissions: list }) })

describe('StaffSubNav', () => {
  test('nhóm Vận hành: chỉ hiện tab có quyền, tab đang mở có aria-current', async () => {
    mockApi({ ...base(['order.view', 'ticket.manage']), '/api/admin/orders?limit=50': () => json(200, { data: [], nextCursor: null }) })
    renderAt('/quan-tri/don-hang')
    const nav = await screen.findByRole('navigation', { name: 'Vận hành' })
    expect(within(nav).getAllByRole('link').map((a) => a.textContent)).toEqual(['Đơn hàng', 'Ticket', 'Cài đặt hỗ trợ'])
    expect(within(nav).getByRole('link', { name: 'Đơn hàng' })).toHaveAttribute('aria-current', 'page')
  })

  test('chỉ còn một mục có quyền thì ẩn tab con', async () => {
    mockApi({ ...base(['audit.view']), '/api/admin/audit-logs?limit=50': () => json(200, { data: [], nextCursor: null }) })
    renderAt('/quan-tri/nhat-ky')
    await screen.findByRole('heading', { name: 'Nhật ký thao tác' })
    expect(screen.queryByRole('navigation', { name: 'Nhân sự' })).not.toBeInTheDocument()
  })
})
